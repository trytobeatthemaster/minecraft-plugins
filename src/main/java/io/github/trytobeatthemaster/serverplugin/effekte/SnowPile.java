package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.random.RandomGenerator;

/** Wohin eine Schneeschicht rutscht, damit Haufen mit Hang entstehen statt Säulen. Ohne Bukkit, damit es testbar ist. */
final class SnowPile {

    /** Eine Schicht ist ein Achtel Block. */
    static final int LAYERS = 8;
    /** Höchstens dreieinhalb Blöcke hoch. */
    static final int MAX_DEPTH = 28;
    /** Ist ein Nachbar so viele Schichten tiefer, rutscht der Schnee dorthin. Bis hier kann man den Hang hochlaufen. */
    static final int SLOPE = 4;
    /** So viel haftet auch an einer Kante, damit Stufen im Gelände nicht kahl bleiben. */
    private static final int STICKS = 2;
    private static final int MAX_SLIDES = 16;
    private static final int[][] SIDES = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};

    record Spot(int x, int z) {
    }

    /** height: Oberkante samt Schnee, in Schichten. depth: davon Schnee. open: Hier darf Schnee liegen. */
    record Column(int height, int depth, boolean open) {
    }

    interface Ground {
        /** Null, wenn es hier nichts gibt, etwa weil der Chunk nicht geladen ist. */
        Column at(int x, int z);
    }

    private SnowPile() {
    }

    /** Wo die Schicht liegen bleibt, null wenn sie verloren geht. */
    static Spot settle(Ground ground, int x, int z, RandomGenerator random) {
        Column here = ground.at(x, z);
        for (int slide = 0; here != null && here.open() && here.depth() >= STICKS && slide < MAX_SLIDES; slide++) {
            int first = random.nextInt(SIDES.length);
            Column lowest = null;
            int[] way = null;
            for (int i = 0; i < SIDES.length; i++) {
                int[] side = SIDES[(first + i) % SIDES.length];
                Column beside = ground.at(x + side[0], z + side[1]);
                if (beside != null && beside.height() <= here.height() - SLOPE && (lowest == null || beside.height() < lowest.height())) {
                    lowest = beside;
                    way = side;
                }
            }
            if (lowest == null) {
                break;
            }
            x += way[0];
            z += way[1];
            here = lowest;
        }
        return here == null || !here.open() || here.depth() >= MAX_DEPTH ? null : new Spot(x, z);
    }
}
