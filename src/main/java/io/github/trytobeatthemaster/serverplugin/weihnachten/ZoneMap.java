package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Verteilt die Landschaften: je Feld aus spacing x spacing Chunks höchstens eine, mit unregelmäßigem Rand.
 * Hängt nur vom Seed und den vorgesehenen Biomen ab, damit jeder Chunk für sich rechnen kann.
 * Darf aus mehreren Threads benutzt werden.
 */
final class ZoneMap {

    static final int MIN_SPACING = 24;
    private static final long SALT = 0x20_1224L;
    /** Über so viel vom Radius löst sich der Rand auf. */
    private static final double FRINGE = 0.08;

    /** So viele Plätze je Feld kommen in Frage, der mit dem meisten Land gewinnt. */
    private static final int CANDIDATES = 24;
    private static final int SAMPLES = 16;
    /** Mit weniger Land lohnt sich keine Landschaft. */
    private static final int MIN_LAND = 12;

    /** Ob an dieser Stelle Land für eine Landschaft vorgesehen ist. */
    interface Land {
        boolean at(int x, int z);
    }

    private record Cell(int x, int z) {
    }

    record Center(Zone zone, int x, int z, double radius, double phase) {

        /** 0 in der Mitte, 1 am Rand, darüber außerhalb. */
        double distance(int blockX, int blockZ) {
            double dx = blockX - x;
            double dz = blockZ - z;
            double angle = Math.atan2(dz, dx);
            double wobble = 1 + 0.13 * Math.sin(3 * angle + phase) + 0.08 * Math.sin(5 * angle - 2 * phase)
                + 0.04 * Math.sin(11 * angle + 3 * phase);
            return Math.hypot(dx, dz) / (radius * wobble);
        }
    }

    private final long seed;
    private final int size;
    private final Land land;
    private final Map<Cell, Optional<Center>> centers = new ConcurrentHashMap<>();
    /** Feste Landschaften einer gestalteten Karte, sonst null. */
    private final List<Center> fixed;

    ZoneMap(long seed, int spacing, Land land) {
        this.seed = seed;
        this.land = land;
        this.size = Math.max(MIN_SPACING, spacing) * 16;
        fixed = null;
    }

    /** Statt der Verteilung nach dem Seed genau diese, bei Überschneidungen gilt die erste. */
    ZoneMap(List<Center> fixed) {
        this.fixed = fixed;
        seed = 0;
        land = null;
        size = MIN_SPACING * 16;
    }

    int size() {
        return size;
    }

    /** Landschaft an dieser Stelle oder null. */
    Zone at(int x, int z) {
        Center center = near(x, z);
        if (center == null) {
            return null;
        }
        double distance = center.distance(x, z);
        double fringe = 1 - FRINGE * hash(x, z);
        return distance <= fringe ? center.zone() : null;
    }

    /** Mittelpunkt, dessen Landschaft hier liegen könnte. */
    private Center near(int x, int z) {
        if (fixed != null) {
            return fixed.stream().filter(center -> center.distance(x, z) <= 1).findFirst().orElse(null);
        }
        int cellX = Math.floorDiv(x, size);
        int cellZ = Math.floorDiv(z, size);
        Center center = centerIn(cellX, cellZ);
        return center != null && center.distance(x, z) <= 1 ? center : null;
    }

    /** Landschaft in diesem Feld oder null, wenn es dort zu wenig Land gibt. */
    Center centerIn(int cellX, int cellZ) {
        if (fixed != null) {
            return null;
        }
        return centers.computeIfAbsent(new Cell(cellX, cellZ), cell -> choose(cellX, cellZ)).orElse(null);
    }

    private Optional<Center> choose(int cellX, int cellZ) {
        Random random = new Random(seed ^ SALT ^ cellX * 341_873_128_712L ^ cellZ * 132_897_987_541L);
        random.nextInt();
        Zone zone = Zone.values()[random.nextInt(Zone.values().length)];
        // Mit Ausbuchtungen (höchstens das 1,25-Fache) bleibt alles im eigenen Feld
        double radius = size * (0.26 + random.nextDouble() * 0.12);
        int margin = (int) Math.ceil(radius * 1.25);
        int range = size - 2 * margin;
        double phase = random.nextDouble() * Math.PI * 2;
        Center best = null;
        int most = MIN_LAND - 1;
        for (int i = 0; i < CANDIDATES && most < SAMPLES; i++) {
            Center center = new Center(zone, cellX * size + margin + random.nextInt(Math.max(1, range)),
                cellZ * size + margin + random.nextInt(Math.max(1, range)), radius, phase);
            int amount = countLand(center);
            if (amount > most) {
                most = amount;
                best = center;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Stichproben auf einer Spirale, damit sie die Fläche gleichmäßig abdecken. */
    private int countLand(Center center) {
        int count = 0;
        for (int i = 0; i < SAMPLES; i++) {
            double distance = center.radius() * Math.sqrt((i + 0.5) / SAMPLES);
            double angle = i * 2.399963;
            if (land.at(center.x() + (int) (Math.cos(angle) * distance), center.z() + (int) (Math.sin(angle) * distance))) {
                count++;
            }
        }
        return count;
    }

    /** Gleichmäßiger Zufallswert von 0 bis 1 je Spalte. */
    static double hash(int x, int z) {
        long value = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        value = (value ^ value >>> 31) * 0xBF58476D1CE4E5B9L;
        value ^= value >>> 29;
        return (value >>> 11) * 0x1.0p-53;
    }

    /** Weiches Rauschen von 0 bis 1 für Flecken und Bänder im Boden. */
    static double noise(double x, double z) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double tx = smooth(x - x0);
        double tz = smooth(z - z0);
        double north = hash(x0, z0) + (hash(x0 + 1, z0) - hash(x0, z0)) * tx;
        double south = hash(x0, z0 + 1) + (hash(x0 + 1, z0 + 1) - hash(x0, z0 + 1)) * tx;
        return north + (south - north) * tz;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }
}
