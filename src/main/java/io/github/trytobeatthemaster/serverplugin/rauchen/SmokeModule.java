package io.github.trytobeatthemaster.serverplugin.rauchen;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.kreaturen.CreatureModule;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BellRingEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Raucherpausen der Dorfbewohner und Zigaretten für Spieler. */
public final class SmokeModule implements Listener {

    private static final int CHECK_TICKS = 5 * 20;
    private static final int AUDIENCE = 24;
    private static final int PARTNER_RANGE = 12;
    private static final int JOIN_RANGE = 9;
    private static final double PAIR_CHANCE = 0.6;
    private static final double JOIN_CHANCE = 0.2;
    /** So lange kommt nach einem Besuch niemand mehr dazu, der Spieler soll in Ruhe rauchen können */
    private static final int JOIN_PAUSE = 5 * 60 * 20;
    /** Danach würde die Schlafenszeit eine neue Pause abbrechen */
    private static final int LATEST_START = 11_000;

    private final JavaPlugin plugin;
    private final Director director;
    private final Predicate<Player> playing;
    private final NamespacedKey helperKey;
    private final NamespacedKey calmKey;
    private final Cigarettes cigarettes;
    private final Sayings sayings;
    private final Voice voice;
    private final Rhythm rhythm;
    private final boolean active;
    private final List<SmokeBreak> breaks = new ArrayList<>();
    private PlayerSmoking players;
    private VoicePack pack;
    private int joinAgain;

    /** playing: ist gerade in einem Minispiel */
    public SmokeModule(JavaPlugin plugin, CreatureModule creatures, Predicate<Player> playing) {
        this.plugin = plugin;
        this.playing = playing;
        director = creatures.director();
        helperKey = new NamespacedKey(plugin, "rauchen_hilfe");
        calmKey = new NamespacedKey(plugin, "raucht");
        cigarettes = new Cigarettes(plugin);
        sayings = loadSayings();
        voice = new VillagerVoice(creatures.bubbles());
        FileConfiguration config = plugin.getConfig();
        rhythm = new Rhythm(config.getInt("rauchen.pause-minuten"), ThreadLocalRandom.current());
        active = config.getBoolean("rauchen.aktiv");
        // Falls der Server mitten in einer Pause abgestürzt ist
        Bukkit.getWorlds().forEach(world -> {
            world.getEntitiesByClass(Villager.class).forEach(this::repair);
            world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(display -> display.getPersistentDataContainer().has(helperKey)).forEach(Entity::remove);
        });
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        PluginCommand command = plugin.getCommand("rauchen");
        if (!active) {
            command.setExecutor((sender, cmd, label, args) -> {
                sender.sendMessage(Component.text("Das Rauchen ist in der config.yml abgeschaltet.", NamedTextColor.AQUA));
                return true;
            });
            return;
        }
        SmokeCommand executor = new SmokeCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        cigarettes.addRecipes();
        pack = new VoicePack(plugin, voice);
        players = new PlayerSmoking(plugin, this, cigarettes, playing);
        plugin.getServer().getPluginManager().registerEvents(players, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            List.copyOf(breaks).forEach(SmokeBreak::tick);
            players.tick();
        }, 1, 1);
        if (config.getBoolean("rauchen.dorfbewohner")) {
            Bukkit.getScheduler().runTaskTimer(plugin, this::check, CHECK_TICKS, CHECK_TICKS);
        }
    }

    /** Ohne Sprüche wird eben schweigend geraucht, das darf den Rest nicht mitreißen. */
    private Sayings loadSayings() {
        try {
            return Sayings.load();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Sprüche fürs Rauchen nicht lesbar: " + e.getMessage());
            return new Sayings(List.of());
        }
    }

    // ----------------------------------------- Für Bewohner und Spielleitung

    /** Gegenstände, etwa für Händler und Automaten. */
    public Cigarettes cigarettes() {
        return cigarettes;
    }

    public Voice voice() {
        return voice;
    }

    void toggleVoices(Player player) {
        pack.toggle(player);
    }

    /**
     * Schickt einen oder zwei Dorfbewohner in die Raucherpause. Wer sie vorher selbst führt, muss sie in der Regie
     * erst freigeben. Während der Pause gehören sie uns, danach machen sie weiter wie immer.
     *
     * @param villagers einer oder zwei, der erste gibt Feuer
     * @param occasion  worum es geht, wenn einer allein ist: ALLEIN, SPIELER oder BAU
     * @param done      bekommt genau einmal das Ende, auch beim Neuladen, aber nur, wenn die Pause begonnen hat
     * @return die Pause zum Abbrechen, leer wenn es gerade nicht geht
     */
    public Optional<SmokeBreak> start(List<Villager> villagers, Occasion occasion, Consumer<End> done) {
        if (villagers.isEmpty() || villagers.size() > 2 || villagers.size() != villagers.stream().distinct().count()
            || !villagers.stream().allMatch(this::ready)) {
            return Optional.empty();
        }
        Villager first = villagers.getFirst();
        List<Location> spots = new ArrayList<>(List.of(Spots.alone(first)));
        if (villagers.size() == 2) {
            Location second = first.getWorld() != villagers.getLast().getWorld()
                || first.getLocation().distance(villagers.getLast().getLocation()) > 2 * PARTNER_RANGE
                ? null : Spots.beside(spots.getFirst(), villagers.getLast());
            if (second == null) {
                return Optional.empty();
            }
            spots.add(second);
        }
        return begin(villagers, spots, villagers.size() == 2 ? pair(villagers) : solo(first, occasion), null, done);
    }

    // ------------------------------------------------------------------ Beginn

    private Optional<SmokeBreak> begin(List<Villager> villagers, List<Location> spots, List<Beat> script, Player company,
                                       Consumer<End> done) {
        Location spot = spots.getFirst();
        // Je Dorf höchstens eine Runde
        if (!active || breaks.stream().anyMatch(other -> other.spot().getWorld() == spot.getWorld()
            && other.spot().distance(spot) < Rhythm.VILLAGE)) {
            return Optional.empty();
        }
        SmokeBreak smokeBreak = new SmokeBreak(this, director, villagers, spots, script, company, done);
        breaks.add(smokeBreak);
        rhythm.rest(spot.getX(), spot.getZ(), Bukkit.getCurrentTick());
        smokeBreak.begin();
        return smokeBreak.running() ? Optional.of(smokeBreak) : Optional.empty();
    }

    private List<Beat> solo(Villager villager, Occasion occasion) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int figure = Sayings.figure(villager.getUniqueId());
        List<Saying> lines = new ArrayList<>();
        sayings.single(figure, occasion, random).ifPresent(lines::add);
        // Meist reicht einer, lange Pausen sind lustiger
        if (lines.isEmpty() || random.nextInt(3) == 0) {
            sayings.single(figure, Occasion.ALLEIN, random).filter(saying -> !lines.contains(saying)).ifPresent(lines::add);
        }
        return Script.solo(lines, random);
    }

    private List<Beat> pair(List<Villager> villagers) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int first = Sayings.figure(villagers.getFirst().getUniqueId());
        int second = Sayings.figure(villagers.getLast().getUniqueId());
        boolean swapped = random.nextBoolean();
        List<Saying> dialogue = swapped ? sayings.dialogue(second, first, random) : sayings.dialogue(first, second, random);
        if (dialogue.isEmpty()) {
            swapped = !swapped;
            dialogue = swapped ? sayings.dialogue(second, first, random) : sayings.dialogue(first, second, random);
        }
        return Script.pair(dialogue, swapped ? 1 : 0, random);
    }

    /** Könnte jetzt rauchen: erwachsen, wach, gesund, trocken und in Sicherheit. */
    boolean ready(Villager villager) {
        Location spot = villager.getLocation();
        return villager.isValid() && villager.isAdult() && villager.hasAI() && villager.isAware()
            && SurvivalWorld.is(villager.getWorld()) && !villager.isSleeping() && !villager.isTrading()
            && !villager.isInsideVehicle() && !villager.isInRain() && !villager.isInWater() && villager.getFireTicks() <= 0
            && !SmokeBreak.bedtime(villager.getWorld().getTime()) && breaks.stream().noneMatch(one -> one.includes(villager))
            && !director.claimed(this, villager) && !SmokeBreak.danger(spot);
    }

    List<Villager> candidates(Location spot, double radius) {
        return spot.getWorld().getNearbyEntitiesByType(Villager.class, spot, radius, 5, this::ready).stream()
            .sorted(Comparator.comparingDouble(villager -> villager.getLocation().distanceSquared(spot))).toList();
    }

    /** Partner in der Nähe, am liebsten einer mit anderem Mundwerk. */
    Optional<Villager> partner(Villager villager) {
        int figure = Sayings.figure(villager.getUniqueId());
        List<Villager> others = candidates(villager.getLocation(), PARTNER_RANGE).stream()
            .filter(other -> !other.equals(villager)).toList();
        return others.stream().filter(other -> Sayings.figure(other.getUniqueId()) != figure).findFirst()
            .or(() -> others.stream().findFirst());
    }

    /** Alle paar Sekunden: Ist es in einem Dorf mit Zuschauern wieder Zeit für eine Pause? */
    private void check() {
        if (!SurvivalWorld.isOpen()) {
            return;
        }
        int now = Bukkit.getCurrentTick();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!SurvivalWorld.isRealPlay(player) || playing.test(player) || !early(player.getWorld())) {
                continue;
            }
            List<Villager> around = candidates(player.getLocation(), AUDIENCE);
            if (around.isEmpty()) {
                continue;
            }
            Location village = around.getFirst().getLocation();
            if (!rhythm.due(village.getX(), village.getZ(), now)) {
                continue;
            }
            Villager first = around.get(random.nextInt(around.size()));
            Villager second = random.nextDouble() < PAIR_CHANCE ? partner(first).orElse(null) : null;
            Occasion occasion = first.getLocation().distance(player.getLocation()) < 6 && random.nextBoolean()
                ? Occasion.SPIELER : Occasion.ALLEIN;
            if (second == null || start(List.of(first, second), occasion, end -> { }).isEmpty()) {
                start(List.of(first), occasion, end -> { });
            }
        }
    }

    private static boolean early(World world) {
        return world.getTime() < LATEST_START;
    }

    // ----------------------------------------------------------------- Spieler

    /** Ein Spieler hat geraucht. Manchmal gesellt sich jemand dazu. */
    void smelled(Player player) {
        int now = Bukkit.getCurrentTick();
        if (now < joinAgain || !plugin.getConfig().getBoolean("rauchen.dorfbewohner") || !SurvivalWorld.isOpen()
            || !SurvivalWorld.isRealPlay(player) || !early(player.getWorld())
            || ThreadLocalRandom.current().nextDouble() >= JOIN_CHANCE) {
            return;
        }
        if (join(player, end -> { }).isPresent()) {
            joinAgain = now + JOIN_PAUSE;
        }
    }

    /** Der nächste freie Dorfbewohner stellt sich mit einer Zigarette zum Spieler. */
    Optional<SmokeBreak> join(Player player, Consumer<End> done) {
        for (Villager villager : candidates(player.getLocation(), JOIN_RANGE)) {
            Location spot = Spots.facing(player, villager);
            if (spot != null) {
                return begin(List.of(villager), List.of(spot), solo(villager, Occasion.SPIELER), player, done);
            }
        }
        return Optional.empty();
    }

    boolean smokerNear(Location here, double radius) {
        return breaks.stream().filter(SmokeBreak::lit).flatMap(one -> one.villagers().stream())
            .anyMatch(villager -> villager.getWorld() == here.getWorld()
                && villager.getLocation().distanceSquared(here) < radius * radius);
    }

    // ------------------------------------------------------------------ Regeln

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        stop(event.getEntity(), End.HURT);
    }

    /** Als Erste, damit der Handel ganz normal aufgeht. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(PlayerInteractEntityEvent event) {
        stop(event.getRightClicked(), End.CLICKED);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBell(BellRingEvent event) {
        Location bell = event.getBlock().getLocation();
        List.copyOf(breaks).stream().filter(one -> one.spot().getWorld() == bell.getWorld()
            && one.spot().distance(bell) < 48).forEach(one -> one.end(End.DANGER));
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Villager villager) {
                repair(villager);
            }
        }
    }

    private void stop(Entity entity, End reason) {
        List.copyOf(breaks).stream().filter(one -> one.includes(entity)).forEach(one -> one.end(reason));
    }

    int stopAll() {
        int count = breaks.size();
        List.copyOf(breaks).forEach(SmokeBreak::cancel);
        return count;
    }

    void ended(SmokeBreak one, End reason) {
        breaks.remove(one);
        Occasion occasion = reason == End.RAIN ? Occasion.REGEN : reason == End.NIGHT ? Occasion.NACHT : null;
        if (occasion != null) {
            // Einer schimpft, das reicht
            for (Villager villager : one.villagers()) {
                Optional<Saying> saying = villager.isValid() && !villager.isSleeping()
                    ? sayings.single(Sayings.figure(villager.getUniqueId()), occasion, ThreadLocalRandom.current())
                    : Optional.empty();
                if (saying.isPresent()) {
                    voice.say(villager, saying.get());
                    break;
                }
            }
        }
    }

    /**
     * Lässt das Gehirn ruhen. Diese Einstellung speichert Minecraft mit, deshalb trägt der Dorfbewohner so lange ein
     * Kennzeichen, an dem ihn {@link #repair} nach einem Absturz oder in der Kopie der Karte wiederfindet.
     */
    void calm(Villager villager, boolean on) {
        if (on) {
            villager.getPersistentDataContainer().set(calmKey, PersistentDataType.BOOLEAN, true);
            villager.setAware(false);
        } else {
            repair(villager);
        }
    }

    private void repair(Villager villager) {
        if (villager.getPersistentDataContainer().has(calmKey)) {
            villager.setAware(true);
            villager.getPersistentDataContainer().remove(calmKey);
        }
    }

    NamespacedKey helperKey() {
        return helperKey;
    }

    void log(SmokeBreak one, String text) {
        plugin.getLogger().fine(() -> "Rauchen: " + text);
    }

    public void disable() {
        stopAll();
        if (players != null) {
            players.disable();
            pack.disable();
            cigarettes.removeRecipes();
        }
    }
}
