package io.github.trytobeatthemaster.serverplugin.schneeball;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Schwebende Schneeinsel in einer eigenen, sonst leeren Welt. Die Hauptwelt bleibt unberührt. */
final class Arena {

    private static final String WORLD_NAME = "schneeball_arena";
    /** Erhöhen, wenn sich der Aufbau ändert. Dann wird die Insel neu gebaut. */
    private static final int BUILD_VERSION = 1;

    private static final int FLOOR = 100;
    private static final int RADIUS = 24;
    private static final int FORT_RADIUS = 16;
    private static final int SPAWN_RADIUS = 19;
    static final int FALL_HEIGHT = FLOOR - 12;

    private final World world;

    private Arena(World world) {
        this.world = world;
    }

    static Arena load(Plugin plugin) {
        World world = new WorldCreator(WORLD_NAME)
            .generator(new EmptyGenerator())
            .biomeProvider(new SnowBiome())
            .generateStructures(false)
            .createWorld();
        if (world == null) {
            throw new IllegalStateException("Arena-Welt konnte nicht erstellt werden");
        }
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.PVP, true);
        world.setGameRule(GameRules.LOCATOR_BAR, false);
        world.setTime(13_000);
        world.setStorm(true);

        Arena arena = new Arena(world);
        NamespacedKey key = new NamespacedKey(plugin, "arena_version");
        var data = world.getPersistentDataContainer();
        if (data.getOrDefault(key, PersistentDataType.INTEGER, 0) != BUILD_VERSION) {
            arena.build();
            data.set(key, PersistentDataType.INTEGER, BUILD_VERSION);
        }
        return arena;
    }

    World world() {
        return world;
    }

    boolean contains(Entity entity) {
        return entity.getWorld().equals(world);
    }

    /** Verteilt die Spieler gleichmäßig. Zu dritt startet jeder hinter seiner eigenen Schneeburg. */
    Location spawn(int index, int count) {
        Location spot = polar(360.0 * index / count, SPAWN_RADIUS);
        return isFree(spot) ? spot : randomSpot();
    }

    Location randomSpot() {
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < 40; i++) {
            Location spot = polar(random.nextDouble(360), random.nextDouble(9, 21));
            if (isFree(spot)) {
                return spot;
            }
        }
        return polar(0, SPAWN_RADIUS);
    }

    void clearEntities() {
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof Player)) {
                entity.remove();
            }
        }
    }

    private boolean isFree(Location spot) {
        Block feet = spot.getBlock();
        // Auch nach oben frei, damit Geschenke nicht in Baumkronen hängen bleiben
        for (int up = 0; up <= 5; up++) {
            if (!feet.getRelative(0, up, 0).isPassable()) {
                return false;
            }
        }
        return feet.getRelative(0, -1, 0).isSolid();
    }

    /** Punkt auf dem Boden mit Blick zur Mitte. */
    private Location polar(double degrees, double radius) {
        double angle = Math.toRadians(degrees);
        Location spot = new Location(world,
            Math.floor(Math.cos(angle) * radius) + 0.5, FLOOR + 1, Math.floor(Math.sin(angle) * radius) + 0.5);
        spot.setDirection(new Location(world, 0.5, FLOOR + 1, 0.5).toVector().subtract(spot.toVector()));
        return spot;
    }

    // ---------------------------------------------------------------- Aufbau

    private void build() {
        for (int x = -RADIUS - 3; x <= RADIUS + 3; x++) {
            for (int z = -RADIUS - 3; z <= RADIUS + 3; z++) {
                for (int y = FLOOR - 9; y <= FLOOR + 16; y++) {
                    set(x, y, z, Material.AIR);
                }
                double distance = Math.hypot(x, z);
                if (distance > RADIUS) {
                    continue;
                }
                boolean iceRing = distance >= 5 && distance <= 8;
                set(x, FLOOR, z, iceRing ? Material.PACKED_ICE : Material.SNOW_BLOCK);
                int depth = (int) ((RADIUS - distance) / 3);
                for (int d = 1; d <= depth; d++) {
                    set(x, FLOOR - d, z, d <= 2 ? Material.SNOW_BLOCK : Material.BLUE_ICE);
                }
            }
        }
        bigTree();
        for (int i = 0; i < 3; i++) {
            fort(i * 120);
            snowman(i * 120 + 60);
            smallTree(i * 120 + 40);
            smallTree(i * 120 + 80);
        }
        for (int degrees = 0; degrees < 360; degrees += 30) {
            Location edge = polar(degrees, RADIUS - 1);
            set(edge.getBlockX(), FLOOR + 1, edge.getBlockZ(), Material.SNOW_BLOCK);
            set(edge.getBlockX(), FLOOR + 2, edge.getBlockZ(), Material.LANTERN);
        }
    }

    private void bigTree() {
        int[] radii = {4, 4, 3, 4, 3, 2, 3, 2, 1};
        for (int i = 0; i < radii.length; i++) {
            int y = FLOOR + 3 + i;
            for (int x = -radii[i]; x <= radii[i]; x++) {
                for (int z = -radii[i]; z <= radii[i]; z++) {
                    double distance = Math.hypot(x, z);
                    if (distance > radii[i] + 0.3) {
                        continue;
                    }
                    int pattern = Math.floorMod(x * 7 + z * 13 + y * 5, 9);
                    if (distance > radii[i] - 0.8 && pattern == 0) {
                        set(x, y, z, Material.SHROOMLIGHT);
                    } else if (distance > radii[i] - 0.8 && pattern == 4) {
                        set(x, y, z, Material.RED_CONCRETE);
                    } else {
                        leaves(x, y, z);
                    }
                }
            }
        }
        for (int y = FLOOR + 1; y < FLOOR + 11; y++) {
            set(0, y, 0, Material.SPRUCE_LOG);
        }
        set(0, FLOOR + 12, 0, Material.GOLD_BLOCK);
        set(0, FLOOR + 13, 0, Material.SEA_LANTERN);
    }

    /** Schneewall quer zur Mitte, an beiden Enden eine Zuckerstange. */
    private void fort(double degrees) {
        for (int side = -3; side <= 3; side++) {
            for (int height = 1; height <= 2; height++) {
                setBeside(degrees, FORT_RADIUS, side, FLOOR + height, Material.SNOW_BLOCK);
            }
        }
        for (int side : new int[] {-4, 4}) {
            for (int height = 1; height <= 5; height++) {
                setBeside(degrees, FORT_RADIUS, side, FLOOR + height,
                    height % 2 == 0 ? Material.WHITE_CONCRETE : Material.RED_CONCRETE);
            }
            setBeside(degrees, FORT_RADIUS, side - Integer.signum(side), FLOOR + 5, Material.WHITE_CONCRETE);
        }
    }

    /** Deckung zwischen den Burgen. */
    private void snowman(double degrees) {
        for (int side = -1; side <= 1; side++) {
            setBeside(degrees, 12, side, FLOOR + 1, Material.SNOW_BLOCK);
        }
        setBeside(degrees, 12, 0, FLOOR + 2, Material.SNOW_BLOCK);
        setBeside(degrees, 12, 0, FLOOR + 3, Material.JACK_O_LANTERN);
    }

    private void smallTree(double degrees) {
        Location base = polar(degrees, 20);
        int bx = base.getBlockX();
        int bz = base.getBlockZ();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                leaves(bx + x, FLOOR + 3, bz + z);
                if (x == 0 || z == 0) {
                    leaves(bx + x, FLOOR + 4, bz + z);
                }
            }
        }
        for (int y = 1; y <= 4; y++) {
            set(bx, FLOOR + y, bz, Material.SPRUCE_LOG);
        }
        leaves(bx, FLOOR + 5, bz);
    }

    private void setBeside(double degrees, double radius, double side, int y, Material material) {
        double angle = Math.toRadians(degrees);
        int x = (int) Math.floor(Math.cos(angle) * radius - Math.sin(angle) * side);
        int z = (int) Math.floor(Math.sin(angle) * radius + Math.cos(angle) * side);
        set(x, y, z, material);
    }

    private void leaves(int x, int y, int z) {
        Leaves data = (Leaves) Material.SPRUCE_LEAVES.createBlockData();
        data.setPersistent(true);
        world.getBlockAt(x, y, z).setBlockData(data, false);
    }

    private void set(int x, int y, int z, Material material) {
        world.getBlockAt(x, y, z).setType(material, false);
    }

    private static final class EmptyGenerator extends ChunkGenerator {
        @Override
        public Location getFixedSpawnLocation(World world, java.util.Random random) {
            return new Location(world, 0.5, FLOOR + 1, SPAWN_RADIUS + 0.5);
        }
    }

    /** Verschneites Biom, damit es wirklich schneit statt regnet. */
    private static final class SnowBiome extends BiomeProvider {
        @Override
        public Biome getBiome(WorldInfo info, int x, int y, int z) {
            return Biome.SNOWY_PLAINS;
        }

        @Override
        public List<Biome> getBiomes(WorldInfo info) {
            return List.of(Biome.SNOWY_PLAINS);
        }
    }
}
