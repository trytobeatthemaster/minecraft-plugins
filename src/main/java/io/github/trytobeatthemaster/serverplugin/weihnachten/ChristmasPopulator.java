package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.welten.ClimatePack;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

/** Gestaltet Landschaft und setzt Strukturen in Chunks, die gerade neu entstehen. Läuft in den Threads der Weltgenerierung. */
final class ChristmasPopulator extends BlockPopulator {

    /** Halbe Breite eines Bauplatzes, seinen Boden gestaltet nur der Chunk in der Mitte. */
    private static final int SITE = Plan.EXTENT + Site.APRON;
    private static final int FAVORITE = 5;
    /** Ungefähre Höhe der Oberfläche für die Vorhersage der Biome. */
    private static final int SURFACE = 72;

    private final int spacing;
    /** Abstand der Landschaften in Chunks, 0 schaltet sie ab. */
    private final int zoneSpacing;
    private final boolean structures;
    private final Map<UUID, ZoneMap> zones = new ConcurrentHashMap<>();
    private final Set<String> excludedBiomes;
    private final Supplier<List<Building>> buildings;
    private final FindLog finds;
    private final Logger logger;
    /** Gilt auf der Insel und ihrer Kreativkopie. */
    private volatile Layout layout = Layout.EMPTY;
    private final ReadWriteLock running = new ReentrantReadWriteLock();

    ChristmasPopulator(int spacing, boolean structures, int zoneSpacing, Set<String> excludedBiomes, Supplier<List<Building>> buildings, FindLog finds,
                       Logger logger) {
        this.spacing = spacing;
        this.structures = structures;
        this.zoneSpacing = zoneSpacing;
        this.excludedBiomes = excludedBiomes;
        this.buildings = buildings;
        this.finds = finds;
        this.logger = logger;
    }

    void setLayout(Layout layout) {
        this.layout = layout;
        zones.clear();
    }

    /** Null, wenn die Welt nichts vorgibt und alles am Seed hängt. */
    private Layout layout(String world) {
        return Maps.isIsland(world) ? layout : null;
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
            Layout design = layout(info.getName());
            Layout.Place place = design == null ? null : design.placeIn(chunkX, chunkZ);
            Grid.Spot spot = design != null ? new Grid.Spot(chunkX, chunkZ, info.getSeed() ^ chunkX * 341_873_128_712L ^ chunkZ)
                : new Grid(info.getSeed(), spacing).spotFor(chunkX, chunkZ);
            Area area = new Area(region);
            boolean here = design != null ? place != null : structures && spot.chunkX() == chunkX && spot.chunkZ() == chunkZ;
            if (zoneSpacing > 0) {
                landscape(zones(info), area, chunkX * 16, chunkZ * 16, here, info.getSeed(), design);
            }
            if (here) {
                populate(info, spot, area, place);
            }
        } catch (RuntimeException | LinkageError e) {
            // Ein Fehler hier darf nie die Weltgenerierung anhalten
            logger.log(Level.WARNING, "Weihnachten in Chunk " + chunkX + ", " + chunkZ + " fehlgeschlagen", e);
        } finally {
            running.readLock().unlock();
        }
    }

    /** Dieselbe Verteilung für Weltgenerierung und Befehl, null wenn die Landschaften aus sind. */
    ZoneMap zones(WorldInfo info) {
        if (zoneSpacing == 0) {
            return null;
        }
        return zones.computeIfAbsent(info.getUID(), id -> {
            Layout design = layout(info.getName());
            if (design != null) {
                return new ZoneMap(design.zones());
            }
            // Der Zustand der Biome vor unseren Änderungen, ohne dass dafür Chunks entstehen
            BiomeProvider biomes = info.vanillaBiomeProvider();
            return new ZoneMap(info.getSeed(), zoneSpacing,
                (x, z) -> isLand(ClimatePack.familiar(biomes.getBiome(info, x, SURFACE, z).getKey().toString())));
        });
    }

    private boolean isLand(String biome) {
        return !excludedBiomes.contains(biome) && !biome.endsWith("ocean") && !biome.endsWith("river") && !biome.endsWith("beach");
    }

    private void landscape(ZoneMap zones, Area area, int x, int z, boolean here, long seed, Layout design) {
        // Schneller Ausstieg für Chunks ohne Landschaft
        boolean any = false;
        for (int dx = -7; dx <= 22 && !any; dx += 7) {
            for (int dz = -7; dz <= 22 && !any; dz += 7) {
                any = zones.at(x + dx, z + dz) != null;
            }
        }
        if (!any && !here) {
            return;
        }
        Landscape.Spared spared = spared(seed, design);
        Landscape landscape = new Landscape(area, zones, excludedBiomes);
        // Erst das Laub und den Boden, weil beide das ursprüngliche Biom prüfen
        landscape.crowns(x, z, x + 15, z + 15, spared);
        landscape.ground(x, z, x + 15, z + 15, spared);
        if (here) {
            landscape.ground(x + 8 - SITE, z + 8 - SITE, x + 8 + SITE, z + 8 + SITE, (blockX, blockZ) -> false);
        }
        landscape.decorate(x, z, seed, spared);
        landscape.biomes(x, z);
    }

    private Landscape.Spared spared(long seed, Layout design) {
        if (design != null) {
            return (blockX, blockZ) -> design.isSite(blockX, blockZ, SITE);
        }
        Grid grid = new Grid(seed, spacing);
        return (blockX, blockZ) -> structures && isSite(grid, blockX, blockZ);
    }

    /** Für die fertige Welt, damit Landschaft dort nicht als gebaut gilt. */
    Area area(World world) {
        Area area = new Area(world);
        ZoneMap map = zones(world);
        if (map != null) {
            long seed = world.getSeed();
            area.setWilderness(new Wilderness(area, map, new Landscape(area, map, excludedBiomes), spared(seed, layout(world.getName())), seed));
        }
        return area;
    }

    private static boolean isSite(Grid grid, int x, int z) {
        for (int dx = -SITE; dx <= SITE; dx += 2 * SITE) {
            for (int dz = -SITE; dz <= SITE; dz += 2 * SITE) {
                Grid.Spot spot = grid.spotFor(x + dx >> 4, z + dz >> 4);
                if (Math.abs(spot.chunkX() * 16 + 8 - x) <= SITE && Math.abs(spot.chunkZ() * 16 + 8 - z) <= SITE) {
                    return true;
                }
            }
        }
        return false;
    }

    /** place: das vorgesehene Bauwerk, bei null entscheidet das Los. */
    private void populate(WorldInfo info, Grid.Spot spot, Area area, Layout.Place place) {
        int x = spot.chunkX() * 16 + 8;
        int z = spot.chunkZ() * 16 + 8;
        int ground = area.ground(x, z);
        if (ground == Area.NO_GROUND || place == null
            && excludedBiomes.contains(ClimatePack.familiar(area.region().getBiome(x, ground, z).getKey().toString()))) {
            return;
        }
        Random random = new Random(spot.seed());
        Zone zone = zoneSpacing > 0 ? zones(info).at(x, z) : null;
        List<Building> choice = place == null ? WeightedOrder.shuffle(buildings.get(), building -> weight(building, zone), random)
            : buildings.get().stream().filter(building -> building.id().equals(place.id())).toList();
        for (Building building : choice) {
            Building.Shape shape = building.shape(random, place == null ? random.nextInt(4) : place.turn());
            Site site = new Site(area, shape, x, z, false);
            int floor = site.findFloor();
            if (floor != Area.NO_GROUND) {
                site.build(floor);
                finds.add(new FindLog.Find(building.id(), info.getName(), x, floor, z));
                return;
            }
        }
        if (place != null) {
            logger.warning(place.id() + " passt nicht auf das Gelände bei " + x + " " + z);
        }
    }

    private static int weight(Building building, Zone zone) {
        return building.weight() * (zone != null && zone.favorites().contains(building.id()) ? FAVORITE : 1);
    }
}
