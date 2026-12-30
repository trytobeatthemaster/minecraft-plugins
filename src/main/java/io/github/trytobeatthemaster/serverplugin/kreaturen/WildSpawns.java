package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Lässt eigene Mobs ab und zu dort auftauchen, wo sie hingehören, aber nur in der Nähe von Spielern. */
final class WildSpawns {

    static final int INTERVAL_SECONDS = 20;
    private static final int PLACE_RADIUS = 64;
    private static final int MIN_DISTANCE = 16;
    private static final int MAX_DISTANCE = 36;
    /** So viele freie eigene Mobs dürfen höchstens um einen Spieler herum sein. */
    private static final int MAX_NEAR = 4;
    private static final int RELOAD_ROUNDS = 15;

    /** Zuhause der Mobs unter den Strukturen. Krippe und Eisbahn fehlen absichtlich, dort ist Ruhe. */
    private static final Map<Kind, List<String>> HOMES = new EnumMap<>(Map.of(
        Kind.BITING_GIFT, List.of("geschenkeberg", "riesenbaum"),
        Kind.COOKIE_THIEF, List.of("lebkuchenhaus"),
        Kind.FROSTLING, List.of("eispalast")));

    private final Stage stage;
    private final Creatures creatures;
    private final Path file;
    private volatile List<Rumors.Place> places = List.of();
    private int round;

    WildSpawns(Stage stage, Creatures creatures) {
        this.stage = stage;
        this.creatures = creatures;
        file = stage.plugin.getDataFolder().toPath().resolve("weihnachten").resolve("fundorte.csv");
    }

    /** Alle 20 Sekunden. */
    void tick() {
        if (HOMES.keySet().stream().allMatch(kind -> stage.settings.frequency().get(kind) == 0)) {
            return;
        }
        if (round++ % RELOAD_ROUNDS == 0) {
            Bukkit.getScheduler().runTaskAsynchronously(stage.plugin, this::read);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (stage.present(player) && player.getWorld().getEnvironment() == World.Environment.NORMAL) {
                HOMES.keySet().forEach(kind -> attempt(kind, player));
            }
        }
    }

    private void read() {
        try {
            places = Files.exists(file) ? List.copyOf(Rumors.parse(Files.readAllLines(file))) : List.of();
        } catch (IOException e) {
            stage.plugin.getLogger().log(Level.WARNING, "Fundorte nicht lesbar: " + file, e);
        }
    }

    private void attempt(Kind kind, Player player) {
        if (Creatures.random(100) >= stage.settings.frequency().get(kind) || crowded(player)) {
            return;
        }
        Location here = player.getLocation();
        String world = here.getWorld().getName();
        List<Rumors.Place> homes = places.stream().filter(place -> place.world().equals(world)
            && HOMES.get(kind).contains(place.id()) && place.distance(here.getX(), here.getZ()) <= PLACE_RADIUS).toList();
        for (int i = 0; i < 6; i++) {
            Location spot;
            if (!homes.isEmpty()) {
                Rumors.Place home = homes.get(Creatures.random(homes.size()));
                spot = Stage.ground(here, home.x() + Creatures.random(25) - 11.5, home.z() + Creatures.random(25) - 11.5, 12);
            } else if (kind == Kind.COOKIE_THIEF) {
                double angle = Math.toRadians(Creatures.random(360));
                double distance = MIN_DISTANCE + Creatures.random(MAX_DISTANCE - MIN_DISTANCE);
                spot = Stage.ground(here, here.getX() + Math.cos(angle) * distance, here.getZ() + Math.sin(angle) * distance, 12);
                spot = spot != null && snowyForest(spot) ? spot : null;
            } else {
                return;
            }
            if (spot != null && spot.getBlock().getLightFromSky() > 7 && spot.distance(here) >= MIN_DISTANCE
                && spot.distance(here) <= PLACE_RADIUS && stage.playersNear(spot, MIN_DISTANCE).isEmpty()) {
                creatures.spawn(kind, spot, false);
                return;
            }
        }
    }

    private boolean crowded(Player player) {
        return creatures.all().stream().filter(creature -> !creature.event
            && creature.mob.getWorld() == player.getWorld()
            && creature.mob.getLocation().distance(player.getLocation()) < PLACE_RADIUS).count() >= MAX_NEAR;
    }

    private static boolean snowyForest(Location spot) {
        String biome = spot.getBlock().getBiome().getKey().getKey();
        return spot.getBlock().getTemperature() < 0.15
            && List.of("taiga", "grove", "forest", "wald").stream().anyMatch(biome::contains);
    }
}
