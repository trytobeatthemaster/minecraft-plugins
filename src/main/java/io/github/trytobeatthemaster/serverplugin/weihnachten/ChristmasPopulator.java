package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

/** Setzt Strukturen in Chunks, die gerade neu entstehen. Läuft in den Threads der Weltgenerierung. */
final class ChristmasPopulator extends BlockPopulator {

    private final int spacing;
    private final Set<String> excludedBiomes;
    private final Supplier<List<Building>> buildings;
    private final FindLog finds;
    private final Logger logger;
    private final ReadWriteLock running = new ReentrantReadWriteLock();

    ChristmasPopulator(int spacing, Set<String> excludedBiomes, Supplier<List<Building>> buildings, FindLog finds,
                       Logger logger) {
        this.spacing = spacing;
        this.excludedBiomes = excludedBiomes;
        this.buildings = buildings;
        this.finds = finds;
        this.logger = logger;
    }

    void attach(World world) {
        world.getPopulators().add(this);
    }

    /** Wartet auf laufende Chunks und lässt danach keine mehr zu. Die Sperre bleibt für immer zu. */
    void stop() {
        running.writeLock().lock();
    }

    void detach(World world) {
        world.getPopulators().remove(this);
    }

    @Override
    public void populate(WorldInfo info, Random unused, int chunkX, int chunkZ, LimitedRegion region) {
        // Zuerst die Sperre: Nach dem Entladen darf hier keine Klasse mehr nachgeladen werden
        if (!running.readLock().tryLock()) {
            return;
        }
        try {
            Grid.Spot spot = new Grid(info.getSeed(), spacing).spotFor(chunkX, chunkZ);
            if (spot.chunkX() == chunkX && spot.chunkZ() == chunkZ) {
                populate(info, spot, new Area(region));
            }
        } catch (RuntimeException | LinkageError e) {
            // Ein Fehler hier darf nie die Weltgenerierung anhalten
            logger.log(Level.WARNING, "Weihnachtsstruktur in Chunk " + chunkX + ", " + chunkZ + " fehlgeschlagen", e);
        } finally {
            running.readLock().unlock();
        }
    }

    private void populate(WorldInfo info, Grid.Spot spot, Area area) {
        int x = spot.chunkX() * 16 + 8;
        int z = spot.chunkZ() * 16 + 8;
        int ground = area.ground(x, z);
        if (ground == Area.NO_GROUND
            || excludedBiomes.contains(area.region().getBiome(x, ground, z).getKey().getKey())) {
            return;
        }
        Random random = new Random(spot.seed());
        for (Building building : WeightedOrder.shuffle(buildings.get(), Building::weight, random)) {
            Building.Shape shape = building.shape(random, random.nextInt(4));
            Site site = new Site(area, shape, x, z, false);
            int floor = site.findFloor();
            if (floor != Area.NO_GROUND) {
                site.build(floor);
                finds.add(new FindLog.Find(building.id(), info.getName(), x, floor, z));
                return;
            }
        }
    }
}
