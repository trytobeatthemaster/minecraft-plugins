package io.github.trytobeatthemaster.serverplugin.welten;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Befehle /survival und /creativ. Survival ist die bisherige Welt, die Kreativwelt startet als Kopie davon.
 * Das Inventar hängt an der Welt: Egal wie jemand hinüberkommt, es wird beim Weltwechsel getauscht.
 */
public final class WorldModule implements TabExecutor, Listener {

    private final JavaPlugin plugin;
    private final SnapshotStore snapshots;
    private final Predicate<Player> busy;
    private final ProfileStore profiles;
    private final NamespacedKey modeKey;
    /** Auf welcher Karte ein Spieler zuletzt war, siehe {@link Maps}. */
    private final NamespacedKey mapKey;
    private final Map<UUID, Location> departures = new HashMap<>();
    private World creative;
    private Consumer<World> onCreated = world -> { };
    private boolean autoSave;
    /** Jemand bekommt gerade alte Fortschritte zurück, das ist keine Neuigkeit. */
    private boolean returning;
    private volatile boolean copying;
    private volatile boolean closed;

    public WorldModule(JavaPlugin plugin, SnapshotStore snapshots, Predicate<Player> busy) {
        this.plugin = plugin;
        this.snapshots = snapshots;
        this.busy = busy;
        profiles = new ProfileStore(plugin.getDataFolder().toPath());
        mapKey = new NamespacedKey(plugin, "karte");
        modeKey = new NamespacedKey(plugin, "modus");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (String name : List.of("survival", "creativ")) {
            var command = plugin.getCommand(name);
            command.setExecutor(this);
            command.setTabCompleter(this);
        }
        if (Files.isDirectory(Maps.creative())) {
            open(false);
        } else {
            copy();
        }
        Bukkit.getOnlinePlayers().forEach(this::settle);
    }

    /** Wird aufgerufen, wenn die Kreativwelt erst nach dem Start fertig wird. */
    public void setOnCreated(Consumer<World> onCreated) {
        this.onCreated = onCreated;
    }

    public void disable() {
        closed = true;
        if (copying) {
            survival().setAutoSave(autoSave);
        }
    }

    // ------------------------------------------------------------- Kreativwelt

    private static World survival() {
        return Maps.survival();
    }

    boolean isCopying() {
        return copying;
    }

    /** Ordner mit den Kartendateien. Alle Welten liegen darin nebeneinander. */
    static Path folder(World world) {
        Path folder = world.getWorldFolder().toPath();
        Path dimension = folder.resolve("dimensions").resolve(world.getKey().getNamespace()).resolve(world.getKey().getKey());
        return Files.isDirectory(dimension) ? dimension : folder;
    }

    private void copy() {
        World world = survival();
        Path source = folder(world);
        Path target = source.resolveSibling(Mode.CREATIVE_WORLD);
        Path temp = Bukkit.getWorldContainer().toPath().resolve("kreativ-kopie.tmp");
        plugin.getLogger().info("Die Karte wird für die Kreativwelt kopiert");
        copying = true;
        autoSave = world.isAutoSave();
        world.setAutoSave(false);
        world.save(true);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Exception problem = null;
            try {
                WorldCopy.copy(source, temp, target, () -> closed);
            } catch (CancellationException e) {
                return; // Der nächste Start fängt von vorn an
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException e) {
                problem = e;
            }
            if (closed) {
                return;
            }
            Exception failure = problem;
            Bukkit.getScheduler().runTask(plugin, () -> {
                copying = false;
                world.setAutoSave(autoSave);
                if (failure != null) {
                    plugin.getLogger().log(Level.SEVERE, "Kreativwelt konnte nicht kopiert werden", failure);
                    Bukkit.broadcast(info("Die Kreativwelt konnte nicht kopiert werden. " + failure.getMessage()
                        + " Der nächste Neustart versucht es wieder."), "insel.verwalten");
                    return;
                }
                open(true);
            });
        });
    }

    private void open(boolean fresh) {
        World original = survival();
        // Gleicher Seed, damit auch neue Gebiete zur Karte passen
        creative = new WorldCreator(Mode.CREATIVE_WORLD).copy(original)
            .generateStructures(original.canGenerateStructures()).createWorld();
        if (creative == null) {
            plugin.getLogger().severe("Kreativwelt konnte nicht geladen werden");
            return;
        }
        if (fresh) {
            creative.setSpawnLocation(original.getSpawnLocation());
            creative.setDifficulty(original.getDifficulty());
            onCreated.accept(creative);
            plugin.getLogger().info("Kreativwelt ist fertig");
        }
    }

    /** Vor dem Umzug, denn ihr Ordner kommt dabei beiseite. Es darf niemand mehr dort sein. */
    static void unloadCreative() throws IOException {
        World world = Bukkit.getWorld(Mode.CREATIVE_WORLD);
        if (world != null && !Bukkit.unloadWorld(world, true)) {
            throw new IOException("Die Kreativwelt ließ sich nicht entladen");
        }
    }

    /** Beim ersten Umzug entsteht die Kreativwelt neu. Warum das nicht ginge, oder null. */
    static String creativeObstacle(String next, World target) throws IOException {
        Path creative = Maps.creative();
        return Files.isDirectory(creative.resolveSibling(Mode.CREATIVE_WORLD + "-" + next)) ? null
            : WorldCopy.shortage(WorldCopy.size(WorldCopy.files(folder(target))), creative.getParent());
    }

    // ------------------------------------------------------------ Karte wechseln

    private String map(Player player) {
        String name = player.getPersistentDataContainer().get(mapKey, PersistentDataType.STRING);
        return name != null ? name : player.hasPlayedBefore() ? Maps.OLD : Maps.current();
    }

    /** Sichert jemanden für seine bisherige Karte und gibt ihm den Stand der neuen, beim ersten Mal ist der leer. */
    boolean moveTo(Player player, String next, World world) {
        String previous = map(player);
        Mode mode = current(player) == null ? Mode.SURVIVAL : current(player);
        Location target;
        try {
            YamlConfiguration fresh = store(next).load(player, Mode.SURVIVAL);
            player.closeInventory();
            player.leaveVehicle();
            player.eject();
            store(previous).save(player, mode, Mode.of(player.getWorld()) == mode && belongs(player.getWorld(), previous) ? player.getLocation() : null);
            returning = true;
            ProfileStore.apply(player, fresh);
            ProfileStore.applyProgress(player, fresh);
            Location saved = ProfileStore.position(fresh);
            target = saved != null && belongs(saved.getWorld(), next) ? saved : null;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Umzug von " + player.getName() + " fehlgeschlagen", e);
            return false;
        } finally {
            returning = false;
        }
        remember(player, Mode.SURVIVAL);
        player.getPersistentDataContainer().set(mapKey, PersistentDataType.STRING, next);
        player.setGameMode(Mode.SURVIVAL.gameMode);
        player.teleport(target != null ? target : world.getSpawnLocation().add(0.5, 0, 0.5));
        player.saveData();
        return true;
    }

    /** Wer erst nach dem Umzug aufwacht, steht schon auf der neuen Karte. Dieser Ort gehört nicht in den alten Stand. */
    private static boolean belongs(World world, String map) {
        return world.getEnvironment() != World.Environment.NORMAL || Mode.of(world) != Mode.SURVIVAL
            || world.getName().equals(Maps.ISLAND) == map.equals(Maps.ISLAND);
    }

    private ProfileStore store(String map) {
        return map.equals(Maps.current()) ? profiles : new ProfileStore(Maps.store(plugin, map));
    }

    // ----------------------------------------------------------------- Wechsel

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        travel(player, command.getName().equals("creativ") ? Mode.KREATIV : Mode.SURVIVAL);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }

    private void travel(Player player, Mode mode) {
        if (busy.test(player) || snapshots.exists(player)) {
            tell(player, "Das geht erst nach dem Spiel.");
            return;
        }
        if (player.isDead()) {
            return;
        }
        if (mode == Mode.KREATIV && creative == null) {
            tell(player, copying ? "Die Kreativwelt wird gerade noch kopiert. Versuch es gleich noch einmal."
                : "Die Kreativwelt konnte nicht geladen werden. Der Grund steht im Server-Log.");
            return;
        }
        if (Mode.of(player.getWorld()) == mode) {
            player.setGameMode(mode.gameMode);
            tell(player, "Du bist schon in der " + mode.title + "-Welt.");
            return;
        }
        Location target;
        try {
            target = ProfileStore.position(profiles.load(player, mode));
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Inventar von " + player.getName() + " nicht lesbar", e);
            tell(player, "Dein " + mode.title + "-Inventar ist nicht lesbar. Bitte sag einem Admin Bescheid.");
            return;
        }
        World world = mode == Mode.KREATIV ? creative : survival();
        if (target == null) {
            // Beim ersten Mal an dieselbe Stelle der Karte, sonst zum Startpunkt
            target = player.getWorld().equals(mode == Mode.KREATIV ? survival() : creative)
                ? player.getLocation() : world.getSpawnLocation();
            target.setWorld(world);
        }
        player.leaveVehicle();
        player.eject();
        player.teleportAsync(target).thenAccept(done -> {
            if (!done) {
                tell(player, "Der Wechsel wurde verhindert.");
            }
        });
    }

    private Mode current(Player player) {
        String name = player.getPersistentDataContainer().get(modeKey, PersistentDataType.STRING);
        return name == null ? null : Mode.valueOf(name);
    }

    private void remember(Player player, Mode mode) {
        player.getPersistentDataContainer().set(modeKey, PersistentDataType.STRING, mode.name());
    }

    /** Tauscht das Inventar. Bei false ist nichts verändert. */
    private boolean swap(Player player, Mode from, Mode to, Location left) {
        try {
            YamlConfiguration next = profiles.load(player, to);
            player.closeInventory(); // Gegenstände am Mauszeiger kommen zurück ins alte Inventar
            profiles.save(player, from, left != null && Mode.of(left.getWorld()) == from ? left : null);
            ProfileStore.apply(player, next);
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Moduswechsel von " + player.getName() + " fehlgeschlagen", e);
            return false;
        }
        remember(player, to);
        player.setGameMode(to.gameMode);
        player.saveData();
        tell(player, to == Mode.KREATIV ? "Kreativ: Hier kannst du dich austoben. Zurück mit /survival"
            : "Survival: Willkommen zurück. In die Kreativwelt geht es mit /creativ");
        player.getWorld().spawnParticle(Particle.SNOWFLAKE, player.getLocation().add(0, 1, 0), 60, 0.5, 0.9, 0.5, 0.05);
        player.playSound(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.4f);
        return true;
    }

    /** Beitritt oder Neuladen: Modus merken, und nachholen, falls jemand in der falschen Welt gelandet ist. */
    private void settle(Player player) {
        Mode here = Mode.of(player.getWorld());
        if (here == null || snapshots.exists(player)) {
            return;
        }
        if (!map(player).equals(Maps.current())) {
            if (!player.isDead()) {
                moveTo(player, Maps.current(), survival());
            }
            return;
        }
        player.getPersistentDataContainer().set(mapKey, PersistentDataType.STRING, Maps.current());
        Mode mode = current(player);
        if (mode == null) {
            remember(player, here);
            if (!player.hasPlayedBefore()) {
                player.setGameMode(here.gameMode);
            }
        } else if (mode != here && !player.isDead()) {
            swap(player, mode, here, null);
        }
    }

    public boolean isCreative(Player player) {
        return Mode.of(player.getWorld()) == Mode.KREATIV;
    }

    /** Hinweis für alle, die in Survival ein Spiel starten oder mitmachen wollen. */
    public static Component creativeOnly() {
        return info("Die Spiele gibt es nur in der Kreativwelt. ")
            .append(Component.text("[HINGEHEN]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/creativ")));
    }

    /** Startpunkt des Modus, in dem der Spieler gerade ist. */
    public Location spawn(Player player) {
        return (current(player) == Mode.KREATIV && creative != null ? creative : survival()).getSpawnLocation();
    }

    // -------------------------------------------------------------- Ereignisse

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        settle(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        departures.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            departures.put(event.getPlayer().getUniqueId(), event.getFrom().clone());
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        Location left = departures.remove(player.getUniqueId());
        Mode from = current(player);
        Mode to = Mode.of(player.getWorld());
        // Während eines Spiels liegt das Inventar in der Sicherung und kommt von dort zurück
        if (to == null || from == to || snapshots.exists(player)) {
            return;
        }
        if (from == null) {
            from = Mode.of(event.getFrom());
            if (from == null || from == to) {
                remember(player, to);
                return;
            }
        }
        if (!swap(player, from, to, left)) {
            Location back = left != null ? left : (from == Mode.KREATIV ? creative : survival()).getSpawnLocation();
            tell(player, "Der Wechsel hat nicht geklappt, du behältst dein Inventar und kommst zurück.");
            Bukkit.getScheduler().runTask(plugin, () -> player.teleport(back));
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Mode mode = current(event.getPlayer());
        if (mode != null && !snapshots.exists(event.getPlayer())
            && (Mode.of(event.getRespawnLocation().getWorld()) != mode || Maps.isResting(event.getRespawnLocation().getWorld()))) {
            event.setRespawnLocation(spawn(event.getPlayer()));
        }
    }

    /** Wer beim Umzug tot oder tot abgemeldet war, zieht jetzt nach. */
    @EventHandler
    public void onRespawned(PlayerPostRespawnEvent event) {
        if (!map(event.getPlayer()).equals(Maps.current())) {
            settle(event.getPlayer());
        }
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        if (returning) {
            event.message(null);
        }
    }

    /** Nether und Ende gibt es nur einmal, sie gehören zu Survival. */
    @EventHandler
    public void onPortal(PlayerPortalEvent event) {
        if (Mode.of(event.getFrom().getWorld()) == Mode.KREATIV) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(info("Portale gehen nur in Survival"));
        }
    }

    @EventHandler
    public void onEntityPortal(EntityPortalEvent event) {
        if (Mode.of(event.getFrom().getWorld()) == Mode.KREATIV) {
            event.setCancelled(true);
        }
    }

    private static void tell(Player player, String text) {
        player.sendMessage(info(text));
    }

    private static Component info(String text) {
        return Component.text("⌂ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
