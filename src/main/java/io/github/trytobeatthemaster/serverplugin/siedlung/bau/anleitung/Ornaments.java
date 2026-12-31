package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Schmuck. Alles hat auf fünf mal fünf Blöcken Platz und steht in der Mitte des Bauplatzes. */
final class Ornaments {

    private static final String LEAVES = "spruce_leaves[persistent=true]";
    private static final String[] BAUBLES = {"red_concrete", "gold_block", "light_blue_concrete", "white_concrete"};

    private Ornaments() {
    }

    private static int centerZ(Sheet sheet) {
        return Math.floorDiv(sheet.back + sheet.front, 2);
    }

    /** Eine Fichte voller Lichter, neun Blöcke hoch. */
    static void lightTree(Sheet sheet, int stage) {
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x - 1, z - 1, x + 1, z + 1);
        sheet.part("Stamm", Phase.ROHBAU);
        for (int h = 1; h <= 8; h++) {
            sheet.put(x, y + h, z, "spruce_log[axis=y]");
        }
        sheet.part("Zweige", Phase.DACH);
        double[] reach = {0, 0, 2.3, 1.5, 2.3, 1.2, 1.6, 1, 1};
        for (int h = 2; h <= 8; h++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.hypot(dx, dz) <= reach[h]) {
                        sheet.putIfFree(x + dx, y + h, z + dz, LEAVES);
                    }
                }
            }
        }
        sheet.put(x, y + 9, z, LEAVES);
        sheet.part("Lichter", Phase.SCHMUCK);
        for (int h = 2; h <= 6; h += 2) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    double away = Math.hypot(dx, dz);
                    if (away > reach[h] - 0.75 && away <= reach[h] && Math.floorMod(dx * 2 + dz + h, 3) == 0) {
                        sheet.put(x + dx, y + h, z + dz, h == 4 ? "ochre_froglight[axis=y]"
                            : BAUBLES[sheet.dice("kugel", dx, h, dz).next(BAUBLES.length)]);
                    }
                }
            }
        }
        for (int[] spot : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            sheet.putIfFree(x + spot[0], y + 1, z + spot[1], "lantern[hanging=true]");
        }
        sheet.put(x, y + 10, z, "glowstone");
    }

    static void bench(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x - 2, z - 1, x + 2, z + 1);
        sheet.part("Bäumchen", Phase.ROHBAU);
        for (int h = 1; h <= 3; h++) {
            sheet.put(x, y + h, z - 1, look.log("y"));
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -2; dz <= 0; dz++) {
                sheet.putIfFree(x + dx, y + 4, z + dz, LEAVES);
            }
        }
        sheet.put(x, y + 5, z - 1, LEAVES);
        sheet.part("Bank", Phase.EINRICHTUNG);
        for (int dx = -1; dx <= 1; dx++) {
            sheet.put(x + dx, y, z + 1, "gravel");
            sheet.put(x + dx, y + 1, z, look.stairs("north"));
        }
        sheet.put(x - 2, y + 1, z, look.log("y"));
        sheet.put(x - 2, y + 2, z, "lantern");
    }

    static void snowman(Sheet sheet, int stage) {
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x - 1, z - 1, x + 1, z + 1);
        sheet.part("Schneemann", Phase.ROHBAU);
        for (int h = 1; h <= 2; h++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (h == 1 || dx == 0 || dz == 0) {
                        sheet.put(x + dx, y + h, z + dz, "snow_block");
                    }
                }
            }
        }
        sheet.put(x, y + 3, z, "snow_block");
        sheet.put(x, y + 4, z, "carved_pumpkin[facing=south]");
        sheet.part("Zylinder", Phase.SCHMUCK);
        sheet.put(x, y + 5, z, "black_wool");
        sheet.put(x, y + 3, z + 1, "stone_button[face=wall,facing=south]");
        for (int dx : new int[] {-1, 1}) {
            sheet.put(x + dx, y + 3, z, sheet.look.fence());
        }
    }

    static void birdhouse(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x, z, x, z);
        sheet.part("Pfahl", Phase.ROHBAU);
        for (int h = 1; h <= 3; h++) {
            sheet.put(x, y + h, z, look.fence());
        }
        sheet.part("Häuschen", Phase.AUSBAU);
        sheet.put(x, y + 4, z, "beehive[facing=south,honey_level=0]");
        for (int[] side : new int[][] {{1, 0}, {-1, 0}}) {
            sheet.put(x + side[0], y + 4, z, look.slab(true));
        }
        sheet.put(x, y + 4, z + 1, look.slab(false));
        sheet.part("Dach", Phase.DACH);
        sheet.put(x, y + 5, z, look.accent() + "_planks");
        sheet.put(x - 1, y + 5, z, look.roof("east"));
        sheet.put(x + 1, y + 5, z, look.roof("west"));
        sheet.put(x, y + 6, z, look.roofSlab(false));
    }

    static void sundial(Sheet sheet, int stage) {
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x - 2, z - 2, x + 2, z + 2);
        sheet.part("Zifferblatt", Phase.ROHBAU);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                double away = Math.hypot(dx, dz);
                if (away < 2.5) {
                    sheet.put(x + dx, y, z + dz, away > 1.7 ? (dx + dz) % 2 == 0 ? "gold_block" : "polished_andesite" : "smooth_quartz");
                }
            }
        }
        sheet.part("Zeiger", Phase.AUSBAU);
        sheet.put(x, y + 1, z, "polished_andesite");
        sheet.put(x, y + 2, z, "polished_andesite_stairs[facing=north,half=bottom]");
        sheet.put(x, y + 1, z + 1, "polished_andesite_stairs[facing=north,half=bottom]");
        sheet.put(x, y + 2, z - 1, "polished_andesite");
        sheet.put(x, y + 1, z - 1, "polished_andesite");
        sheet.put(x, y + 3, z - 1, "lightning_rod[facing=up]");
    }

    static void clothesline(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x1 = Math.max(sheet.left, sheet.middle() - 3);
        int x2 = Math.min(sheet.right, sheet.middle() + 3);
        int z = centerZ(sheet);
        int y = sheet.settle(x1, z, x2, z);
        sheet.part("Pfosten", Phase.ROHBAU);
        for (int x : new int[] {x1, x2}) {
            for (int h = 1; h <= 3; h++) {
                sheet.put(x, y + h, z, look.log("y"));
            }
        }
        for (int x = x1 + 1; x < x2; x++) {
            sheet.put(x, y + 3, z, look.fence());
        }
        sheet.part("Teppiche", Phase.SCHMUCK);
        String[] colours = {look.cloth(), "white", "green", "orange", look.cloth()};
        for (int x = x1 + 1; x < x2; x++) {
            sheet.put(x, y + 2, z, colours[(x - x1 - 1) % colours.length] + "_wool");
        }
    }

    static void herbs(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x - 2, z - 2, x + 2, z + 2);
        String[] plants = {"fern", "potted_allium", "sweet_berry_bush[age=3]", "azalea", "potted_cornflower", "short_grass"};
        sheet.part("Beete", Phase.ROHBAU);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean path = dx == 0 || dz == 0;
                sheet.put(x + dx, y, z + dz, path ? "gravel" : "podzol");
            }
        }
        sheet.part("Kräuter", Phase.SCHMUCK);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx != 0 && dz != 0) {
                    sheet.put(x + dx, y + 1, z + dz, plants[sheet.dice("kraut", dx, dz).next(plants.length)]);
                }
            }
        }
        sheet.part("Bank", Phase.EINRICHTUNG);
        sheet.put(x, y + 1, z - 2, look.stairs("north"));
        sheet.put(x, y + 1, z, look.stone());
        sheet.put(x, y + 2, z, "lantern");
    }

    /** Ein Bogen mit Tannengrün über dem Weg, drei Blöcke bleiben frei. */
    static void arch(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = Math.max(sheet.ground(x - 2, z), sheet.ground(x + 2, z));
        sheet.part("Bogen", Phase.ROHBAU);
        for (int px : new int[] {x - 2, x + 2}) {
            sheet.pile(px, y + 4, z, look.log("y"));
        }
        for (int px = x - 2; px <= x + 2; px++) {
            sheet.put(px, y + 5, z, look.beam("x"));
        }
        sheet.part("Tannenkranz", Phase.SCHMUCK);
        for (int px = x - 1; px <= x + 1; px++) {
            sheet.put(px, y + 4, z, px == x ? "lantern[hanging=true]" : LEAVES);
            sheet.put(px, y + 6, z, px == x ? "red_wool" : LEAVES);
        }
    }
}
