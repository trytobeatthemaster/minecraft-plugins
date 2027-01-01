package io.github.trytobeatthemaster.serverplugin.koennen;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.bewohner.BewohnerModule;
import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.wald.Foresters;
import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class SkillsModule implements Listener, Skills {
    final JavaPlugin plugin;
    final RegionModule regions;
    final BewohnerModule village;
    final Foresters forest;
    final Progress.Thresholds thresholds;
    final Changes changes;
    final boolean enabled;
    private final Predicate<Player> busy;
    private final PlayerBook book;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final List<Ability> abilities;
    private final Activity activity;
    private boolean closed;
    private long nextSecond;

    public SkillsModule(JavaPlugin plugin, Predicate<Player> busy, RegionModule regions, BewohnerModule village,
                        Foresters forest, PlacedLogs logs) {
        this.plugin = plugin;
        this.busy = busy;
        this.regions = regions;
        this.village = village;
        this.forest = forest;
        enabled = plugin.getConfig().getBoolean("koennen.aktiv", true);
        thresholds = thresholds(plugin);
        book = new PlayerBook(plugin.getDataFolder().toPath().resolve("koennen"), plugin.getLogger());
        changes = new Changes(this, logs);
        activity = new Activity(this);
        abilities = List.of(new Stone(this), new Landing(this), new Saplings(this), new Swing(this),
            new Sowing(this), new Calm(this), new Water(this), new Letters(this), new Reach(this), new Row(this),
            new Steps(this), new North(this), new Warning(this), new Balance(this), new Repair(this), new Soup(this),
            new Faces(this), new Requests(this));
        var command = plugin.getCommand("koennen");
        SkillCommand handler = new SkillCommand(this);
        command.setExecutor(handler);
        command.setTabCompleter(handler);
        if (enabled) {
            for (Listener listener : List.of(this, changes, activity)) {
                Bukkit.getPluginManager().registerEvents(listener, plugin);
            }
            abilities.forEach(a -> Bukkit.getPluginManager().registerEvents(a, plugin));
            village.setSkills(this, activity::conversation);
            Bukkit.getOnlinePlayers().forEach(this::join);
            Bukkit.getScheduler().runTaskTimer(plugin, this::second, 1, 20);
        }
    }

    private static Progress.Thresholds thresholds(JavaPlugin plugin) {
        try {
            return new Progress.Thresholds(plugin.getConfig().getDouble("koennen.erste", 5),
                plugin.getConfig().getDouble("koennen.zweite", 15));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Ungültige Stunden für Können, es gelten 5 und 15 Stunden.");
            return new Progress.Thresholds(5, 15);
        }
    }

    @Override
    public Set<Talent> of(UUID id) {
        Player player = Bukkit.getPlayer(id);
        Session session = player == null ? null : playing(player);
        return session == null ? Set.of() : Set.copyOf(session.progress.learned);
    }

    Session playing(Player player) {
        return closed || !player.isOnline() || !SurvivalWorld.isSurvival(player) || Maps.isResting(player.getWorld())
            || busy.test(player) ? null : sessions.get(player.getUniqueId());
    }

    void read(UUID id, Consumer<Progress> use) {
        Session session = sessions.get(id);
        if (session != null) {
            use.accept(session.progress);
        } else {
            book.load(id, use);
        }
    }

    void save(UUID id, Progress progress) {
        book.save(id, progress);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
    }

    private void join(Player player) {
        UUID id = player.getUniqueId();
        read(id, progress -> {
            if (progress != null && player.isOnline()) {
                sessions.put(id, new Session(progress));
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        leave(event.getPlayer());
    }

    private void leave(Player player) {
        pause(player);
        sessions.remove(player.getUniqueId());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        pause(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMode(PlayerGameModeChangeEvent event) {
        pause(event.getPlayer());
    }

    private void pause(Player player) {
        abilities.forEach(a -> a.clear(player));
        Session session = sessions.get(player.getUniqueId());
        if (session != null) {
            session.last = null;
            session.placed = null;
            session.turned = 0;
            settle(player, session);
        }
    }

    private void settle(Player player, Session session) {
        if (session.practice.finish(session.progress)) {
            save(player.getUniqueId(), session.progress);
        }
    }

    private void second() {
        if (closed) {
            return;
        }
        book.collect();
        long now = System.nanoTime();
        // Auch mit schnellerer Serverzeit höchstens eine Sekunde je echter Sekunde.
        if (now < nextSecond) {
            return;
        }
        nextSecond = Math.max(nextSecond + 1_000_000_000L, now + 500_000_000L);
        for (Player player : Bukkit.getOnlinePlayers()) {
            Session session = playing(player);
            if (session == null) {
                Session before = sessions.get(player.getUniqueId());
                if (before != null && before.last != null) {
                    pause(player);
                }
                continue;
            }
            if (activity.sample(player, session)) {
                settle(player, session);
            }
            if (player.isDead()) {
                continue;
            }
            if (!session.fighting() && !player.getCombatTracker().isInCombat()
                && player.isOnGround() && !player.isInWater() && player.getFallDistance() == 0) {
                Talent learned = session.progress.learn(thresholds, Instant.now());
                if (learned != null) {
                    save(player.getUniqueId(), session.progress);
                    player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .22f, 1.2f);
                    player.sendMessage(Component.text(Texts.get(learned.id + ".neu"), NamedTextColor.GOLD));
                }
            }
            for (Ability ability : abilities) {
                if (session.progress.learned.contains(ability.talent)) {
                    ability.second(player, session);
                }
            }
        }
    }

    public void disable() {
        if (closed) {
            return;
        }
        closed = true;
        if (enabled) {
            Bukkit.getOnlinePlayers().forEach(this::leave);
        }
        book.close();
    }
}
