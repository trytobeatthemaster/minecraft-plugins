package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.Random;

/** Zufällige Grundstücke: eckig, schief, am Hang, auf Terrassen, am Fels, am Wasser, im Moor, an der Ecke und in der Zeile. */
final class Lots {

    private Lots() {
    }

    static Site random(Random random) {
        Side street = Side.values()[random.nextInt(4)];
        int extent = 8 + random.nextInt(8);
        double tilt = random.nextInt(3) == 0 ? (random.nextDouble() - 0.5) * 0.9 : 0;
        double slopeX = random.nextInt(2) == 0 ? (random.nextDouble() - 0.5) * 0.5 : 0;
        double slopeZ = random.nextInt(2) == 0 ? (random.nextDouble() - 0.5) * 0.5 : 0;
        int width = extent - random.nextInt(3);
        int depth = extent - random.nextInt(3);
        boolean shore = random.nextInt(6) == 0;
        boolean row = random.nextInt(5) == 0;
        boolean moor = !shore && random.nextInt(8) == 0;
        // Stufe im Gelände: hinten geht es steil hinunter oder hinauf
        int step = random.nextInt(4) == 0 ? random.nextInt(14) - 8 : 0;
        int edge = 1 + random.nextInt(4);
        boolean corner = random.nextInt(5) == 0;
        int across = random.nextBoolean() ? 1 : -1;
        return new Site(extent, street, new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return Math.abs(x + tilt * z) <= width && Math.abs(z - tilt * x) <= depth;
            }

            @Override
            public int height(int x, int z) {
                boolean behind = x * street.dx + z * street.dz < -edge;
                return water(x, z) ? moor ? -3 : -4 : (int) Math.round(slopeX * x + slopeZ * z) + (behind ? step : 0);
            }

            @Override
            public boolean water(int x, int z) {
                // Hinter dem Haus, von der Straße weg
                return moor && Math.floorMod(x * 7 + z * 3, 40) > 2 || shore && x * street.dx + z * street.dz < -2;
            }

            @Override
            public boolean street(int x, int z) {
                return corner && !owns(x, z) && (x * street.dz - z * street.dx) * across > 0;
            }

            @Override
            public boolean neighbour(int x, int z) {
                return !street(x, z) && row && street.dx == 0 && !owns(x, z) && Math.abs(z) <= depth || !street(x, z) && row && street.dz == 0 && !owns(x, z) && Math.abs(x) <= width;
            }
        });
    }
}
