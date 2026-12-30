package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Random;

/**
 * Verteilt mögliche Bauplätze: In jedem Feld aus spacing x spacing Chunks liegt genau einer.
 * Hängt nur vom Seed ab, damit jeder Chunk für sich weiß, ob er an der Reihe ist.
 */
record Grid(long seed, int spacing) {

    static final int MIN_SPACING = 6;
    /** Freie Chunks am Feldrand, damit benachbarte Bauwerke sich nie berühren. */
    private static final int MARGIN = 3;
    private static final long SALT = 0x5EED_2412L;

    record Spot(int chunkX, int chunkZ, long seed) {
    }

    Grid {
        spacing = Math.max(MIN_SPACING, spacing);
    }

    Spot spotFor(int chunkX, int chunkZ) {
        return spotIn(Math.floorDiv(chunkX, spacing), Math.floorDiv(chunkZ, spacing));
    }

    Spot spotIn(int cellX, int cellZ) {
        Random random = new Random(seed ^ SALT ^ cellX * 341_873_128_712L ^ cellZ * 132_897_987_541L);
        random.nextInt();
        int range = spacing - MARGIN;
        return new Spot(cellX * spacing + random.nextInt(range), cellZ * spacing + random.nextInt(range), random.nextLong());
    }
}
