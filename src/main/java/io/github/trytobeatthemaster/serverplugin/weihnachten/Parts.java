package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Random;

/** Wiederverwendbare Bauteile für die Baupläne. y ist jeweils die unterste Schicht des Teils. */
public final class Parts {

    public static final String LEAVES = "spruce_leaves[persistent=true]";
    private static final String[] BAUBLES = {
        "red_concrete", "gold_block", "light_blue_concrete", "red_concrete", "magenta_concrete", "white_concrete"};
    private static final String[] BULBS = {
        "red_stained_glass", "shroomlight", "lime_stained_glass", "sea_lantern", "blue_stained_glass", "shroomlight"};
    private static final String[][] WRAPPINGS = {
        {"red_wool", "white_wool"}, {"green_wool", "red_wool"}, {"light_blue_wool", "white_wool"},
        {"purple_wool", "yellow_wool"}, {"white_wool", "red_wool"}, {"yellow_wool", "blue_wool"},
        {"lime_wool", "magenta_wool"}};

    private Parts() {
    }

    /**
     * Geschmückter Weihnachtsbaum mit Stern. height zählt vom Boden bis zur Spitze ohne Stern,
     * radius ist die Breite der untersten Zweige.
     */
    public static void tree(Plan plan, int cx, int y, int cz, int height, double radius, Random random) {
        int trunk = Math.max(1, height / 9);
        int crown = height - trunk;
        int tier = Math.max(3, height / 6);
        double spin = random.nextDouble() * Math.PI * 2;
        for (int level = 0; level < crown; level++) {
            double fall = 1 - (double) level / crown;
            // Stufen: innerhalb einer Etage laufen die Zweige spitz zu
            double r = radius * fall * (1 - 0.32 * (level % tier) / (tier - 1.0)) + 0.4;
            int reach = (int) Math.ceil(r);
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) {
                    double distance = Math.hypot(x, z);
                    if (distance > r) {
                        continue;
                    }
                    plan.put(cx + x, y + trunk + level, cz + z,
                        distance > r - 1.1 && radius >= 2 ? decoration(x, level, z, radius, spin, random) : LEAVES);
                }
            }
        }
        plan.box(cx, y, cz, cx, y + Math.max(2, height - 4), cz, "spruce_log");
        if (radius >= 6) {
            for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                plan.box(cx + side[0], y, cz + side[1], cx + side[0], y + height / 2, cz + side[1], "spruce_log");
            }
        }
        star(plan, cx, y + height, cz, radius >= 6 ? 2 : radius >= 3 ? 1 : 0);
    }

    private static String decoration(int x, int level, int z, double radius, double spin, Random random) {
        // Goldene Girlande, die sich um den Baum nach oben windet
        double turn = (Math.atan2(z, x) + spin) / (Math.PI * 2) + level / Math.max(4, radius * 0.9);
        if (radius >= 3 && turn - Math.floor(turn) < 0.09) {
            return level % 2 == 0 ? "shroomlight" : "yellow_stained_glass";
        }
        int roll = random.nextInt(100);
        return roll < 11 ? BAUBLES[random.nextInt(BAUBLES.length)] : roll < 15 ? "sea_lantern" : LEAVES;
    }

    /** Stern aus Gold, size 0 ist nur ein leuchtender Block. */
    public static void star(Plan plan, int x, int y, int z, int size) {
        if (size == 0) {
            plan.put(x, y, z, "shroomlight");
            return;
        }
        plan.box(x, y, z, x, y + size * 2, z, "gold_block");
        plan.box(x - size, y + size, z, x + size, y + size, z, "gold_block");
        plan.box(x, y + size, z - size, x, y + size, z + size, "gold_block");
        plan.put(x, y + size, z, "sea_lantern");
    }

    /** Verschneite kleine Tanne ohne Schmuck. */
    public static void fir(Plan plan, int x, int y, int z, int height) {
        for (int level = 0; level < height - 1; level++) {
            int r = level >= height - 3 ? 1 : level % 2 == 0 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= r + (r == 2 ? 1 : 0)) {
                        plan.put(x + dx, y + 1 + level, z + dz, LEAVES);
                        if (Math.abs(dx) + Math.abs(dz) >= r) {
                            plan.putIfFree(x + dx, y + 2 + level, z + dz, "snow[layers=1]");
                        }
                    }
                }
            }
        }
        plan.box(x, y, z, x, y + height - 2, z, "spruce_log");
        plan.put(x, y + height, z, LEAVES).put(x, y + height + 1, z, "snow[layers=2]");
    }

    /** Geschenk mit Schleife, size ist die Kantenlänge (1 bis 5). */
    public static void gift(Plan plan, int x, int y, int z, int size, Random random) {
        String[] colors = WRAPPINGS[random.nextInt(WRAPPINGS.length)];
        if (size == 1) {
            plan.put(x, y, z, colors[0]).put(x, y + 1, z, colors[1].replace("wool", "carpet"));
            return;
        }
        int middle = size / 2;
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                boolean ribbon = size % 2 == 1 ? dx == middle || dz == middle : dx == 0 && dz > 0 || dz == 0 && dx > 0;
                plan.box(x + dx, y, z + dz, x + dx, y + size - 1, z + dz, ribbon ? colors[1] : colors[0]);
            }
        }
        if (size % 2 == 1) {
            plan.put(x + middle, y + size, z + middle, colors[1]);
            if (size >= 3) {
                String bow = colors[1].replace("wool", "carpet");
                plan.put(x + middle - 1, y + size, z + middle, bow).put(x + middle + 1, y + size, z + middle, bow);
                plan.put(x + middle, y + size, z + middle - 1, bow).put(x + middle, y + size, z + middle + 1, bow);
            }
        } else {
            plan.put(x, y + size, z, colors[1].replace("wool", "carpet"));
        }
    }

    /** Verteilt Geschenke im Ring um die Mitte, wo noch frei ist. */
    public static void scatterGifts(Plan plan, int y, double from, double to, int count, int maxSize, Random random) {
        for (int i = 0, tries = 0; i < count && tries < 200; tries++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = from + random.nextDouble() * (to - from);
            int size = 1 + random.nextInt(maxSize);
            int x = (int) Math.round(Math.cos(angle) * distance);
            int z = (int) Math.round(Math.sin(angle) * distance);
            boolean free = true;
            for (int dx = -1; dx <= size; dx++) {
                for (int dz = -1; dz <= size; dz++) {
                    for (int dy = 0; dy <= size; dy++) {
                        free &= plan.get(x + dx, y + dy, z + dz).equals(Plan.AIR);
                    }
                }
            }
            if (free) {
                gift(plan, x, y, z, size, random);
                i++;
            }
        }
    }

    /** Zuckerstange, der Haken zeigt in Richtung dx, dz. */
    public static void candyCane(Plan plan, int x, int y, int z, int height, int dx, int dz) {
        for (int i = 0; i < height; i++) {
            plan.put(x, y + i, z, i % 2 == 0 ? "red_concrete" : "white_concrete");
        }
        int top = y + height;
        plan.put(x + dx, top, z + dz, height % 2 == 0 ? "red_concrete" : "white_concrete");
        plan.put(x, top, z, height % 2 == 0 ? "red_concrete" : "white_concrete");
        plan.put(x + 2 * dx, top, z + 2 * dz, "white_concrete");
        plan.put(x + 2 * dx, top - 1, z + 2 * dz, "red_concrete");
    }

    public static void lamp(Plan plan, int x, int y, int z) {
        plan.put(x, y, z, "polished_andesite").box(x, y + 1, z, x, y + 2, z, "spruce_fence");
        plan.put(x, y + 3, z, "lantern");
    }

    /** Durchhängende bunte Lichterkette zwischen zwei Punkten. */
    public static void lights(Plan plan, int x1, int y1, int z1, int x2, int y2, int z2, double sag) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : (double) i / steps;
            int y = (int) Math.round(y1 + (y2 - y1) * t - Math.sin(Math.PI * t) * sag);
            plan.putIfFree((int) Math.round(x1 + (x2 - x1) * t), y, (int) Math.round(z1 + (z2 - z1) * t),
                BULBS[i % BULBS.length]);
        }
    }

    /** Kleiner Schneemann, Blick nach facing. */
    public static void snowman(Plan plan, int x, int y, int z, String facing) {
        plan.box(x, y, z, x, y + 1, z, "snow_block").put(x, y + 2, z, "carved_pumpkin[facing=" + facing + "]");
        plan.put(x, y + 3, z, "black_carpet");
    }

    /**
     * Satteldach über dem Rechteck, First entlang der x-Achse. Mit Überstand vorn und hinten,
     * die Giebel links und rechts werden mit gable gefüllt.
     */
    public static void roof(Plan plan, int x1, int x2, int y, int z1, int z2, String stairs, String ridge, String gable) {
        int depth = z2 - z1;
        for (int i = 0; i <= depth / 2 + 1; i++) {
            int north = z1 - 1 + i;
            int south = z2 + 1 - i;
            if (north > south) {
                break;
            }
            if (north == south) {
                plan.box(x1 - 1, y + i, north, x2 + 1, y + i, north, ridge);
            } else {
                plan.box(x1 - 1, y + i, north, x2 + 1, y + i, north, stairs + "[facing=south]");
                plan.box(x1 - 1, y + i, south, x2 + 1, y + i, south, stairs + "[facing=north]");
            }
            if (south - north > 1) {
                plan.box(x1, y + i, north + 1, x1, y + i, south - 1, gable);
                plan.box(x2, y + i, north + 1, x2, y + i, south - 1, gable);
            }
        }
    }
}
