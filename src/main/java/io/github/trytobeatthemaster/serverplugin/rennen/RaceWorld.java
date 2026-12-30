package io.github.trytobeatthemaster.serverplugin.rennen;

import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Eigene, sonst leere Welt für alle Rennstrecken. Gebaut wird einmalig und in kleinen
 * Portionen, damit der Server dabei nicht ruckelt.
 */
final class RaceWorld {

    private static final String NAME = SnapshotStore.GAME_WORLD;
    /** Erhöhen, wenn sich Strecken oder Landschaft ändern. Dann wird neu gebaut. */
    private static final int BUILD_VERSION = 1;
    private static final int UNFINISHED = -1;
    private static final long BUILD_NANOS_PER_TICK = 10_000_000;

    /** Eine Strecke, die gerade geleert und gebaut wird. */
    private static final class Site {
        final Track track;
        final Scenery scenery;
        final Iterator<Map.Entry<Scenery.Pos, String>> blocks;
        int clearX;

        Site(Track track, Scenery scenery, boolean clear) {
            this.track = track;
            this.scenery = scenery;
            this.clearX = clear ? scenery.minX : scenery.maxX + 1;
            // Chunk für Chunk, sonst springt der Bau quer durch die Welt
            this.blocks = scenery.blocks().entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<Scenery.Pos, String> entry) -> entry.getKey().x() >> 4)
                    .thenComparingInt(entry -> entry.getKey().z() >> 4))
                .toList().iterator();
        }
    }

    private final Plugin plugin;
    private final World world;
    private final Set<Track> ready = new HashSet<>();
    private final Deque<Site> sites = new ArrayDeque<>();
    private final Map<String, BlockData> blockData = new HashMap<>();
    private final BukkitTask builder;

    RaceWorld(Plugin plugin) {
        this.plugin = plugin;
        world = new WorldCreator(NAME)
            .generator(new EmptyGenerator())
            .biomeProvider(new SnowBiome())
            .generateStructures(false)
            .createWorld();
        if (world == null) {
            throw new IllegalStateException("Rennwelt konnte nicht erstellt werden");
        }
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT, 0);
        world.setGameRule(GameRules.LOCATOR_BAR, false);
        world.setTime(13_000);
        world.setStorm(true);

        Tracks.SLED.forEach(track -> prepare(track, false));
        Tracks.REINDEER.forEach(track -> prepare(track, true));
        builder = Bukkit.getScheduler().runTaskTimer(plugin, this::build, 1, 1);
    }

    World world() {
        return world;
    }

    boolean isReady(Track track) {
        return ready.contains(track);
    }

    Location at(Track.Point point, float yaw) {
        return new Location(world, point.x(), point.y(), point.z(), yaw, 0);
    }

    void close() {
        builder.cancel();
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof Player)) {
                entity.remove();
            }
        }
    }

    // ------------------------------------------------------------ Streckenbau

    private void prepare(Track track, boolean trail) {
        int built = world.getPersistentDataContainer().getOrDefault(key(track), PersistentDataType.INTEGER, 0);
        if (built == BUILD_VERSION) {
            ready.add(track);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Site site = new Site(track, new Scenery(track, trail), built != 0);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    mark(track, UNFINISHED);
                    sites.add(site);
                });
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Strecke " + track.title + " konnte nicht geplant werden", e);
            }
        });
    }

    private void build() {
        Site site = sites.peek();
        if (site == null) {
            return;
        }
        long stop = System.nanoTime() + BUILD_NANOS_PER_TICK;
        while (site.clearX <= site.scenery.maxX) {
            clearSlice(site);
            if (System.nanoTime() > stop) {
                return;
            }
        }
        for (int i = 1; site.blocks.hasNext(); i++) {
            var entry = site.blocks.next();
            Scenery.Pos pos = entry.getKey();
            world.setBlockData(pos.x(), pos.y(), pos.z(),
                blockData.computeIfAbsent(entry.getValue(), Bukkit::createBlockData));
            if (i % 64 == 0 && System.nanoTime() > stop) {
                return;
            }
        }
        sites.remove();
        mark(site.track, BUILD_VERSION);
        world.save();
        ready.add(site.track);
        plugin.getLogger().info("Rennstrecke " + site.track.title + " ist fertig gebaut");
    }

    private void clearSlice(Site site) {
        int x = site.clearX++;
        for (int z = site.scenery.minZ; z <= site.scenery.maxZ; z++) {
            for (int y = Scenery.BOTTOM; y <= Scenery.TOP; y++) {
                if (!world.getType(x, y, z).isAir()) {
                    world.setType(x, y, z, Material.AIR);
                }
            }
        }
    }

    private void mark(Track track, int version) {
        world.getPersistentDataContainer().set(key(track), PersistentDataType.INTEGER, version);
    }

    private NamespacedKey key(Track track) {
        return new NamespacedKey(plugin, "strecke_" + track.id);
    }

    // ------------------------------------------------------ Chunks im Rennen

    /** Hält die Strecke geladen, damit Schlitten auch weit weg von Spielern fahren. */
    void keepLoaded(Track track, boolean keep) {
        Set<Long> chunks = new HashSet<>();
        for (int i = 0; i < track.length; i += 4) {
            for (int side = -1; side <= 1; side++) {
                Track.Point point = track.point(i, side * 12);
                int x = (int) Math.floor(point.x()) >> 4;
                int z = (int) Math.floor(point.z()) >> 4;
                if (!chunks.add((long) x << 32 | z & 0xffffffffL)) {
                    continue;
                }
                if (keep) {
                    world.getChunkAtAsync(x, z).thenRun(() -> { });
                    world.addPluginChunkTicket(x, z, plugin);
                } else {
                    world.removePluginChunkTicket(x, z, plugin);
                }
            }
        }
    }

    private static final class EmptyGenerator extends ChunkGenerator {
        @Override
        public Location getFixedSpawnLocation(World world, java.util.Random random) {
            return new Location(world, 0.5, 101, 0.5);
        }
    }

    private static final class SnowBiome extends BiomeProvider {
        @Override
        public Biome getBiome(WorldInfo world, int x, int y, int z) {
            return Biome.SNOWY_PLAINS;
        }

        @Override
        public List<Biome> getBiomes(WorldInfo world) {
            return List.of(Biome.SNOWY_PLAINS);
        }
    }
}
