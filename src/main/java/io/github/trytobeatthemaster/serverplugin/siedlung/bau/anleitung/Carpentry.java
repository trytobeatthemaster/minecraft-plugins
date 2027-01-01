package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Was mehrere Anleitungen brauchen: Hütten, Dächer, offene Schuppen, Buden, Lampen. y ist immer die Höhe des Bodens. */
final class Carpentry {

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private Carpentry() {
    }

    /**
     * Hütte mit Fachwerk, Satteldach und Tür nach Süden. Der First läuft von Westen nach Osten.
     *
     * @param doorX   so weit rechts von x1, 0 ohne Tür
     * @param storeys Höhe der Wand in Blöcken
     */
    static void cottage(Sheet sheet, int x1, int z1, int x2, int z2, int y, int doorX, int storeys, boolean stone) {
        Palette look = sheet.look;
        sheet.part("Hütte", Phase.ROHBAU);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                sheet.put(x, y, z, edge ? look.stone() : look.planks());
                sheet.pile(x, y - 1, z, look.stone());
            }
        }
        for (int h = 1; h <= storeys; h++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean endX = x == x1 || x == x2;
                    boolean endZ = z == z1 || z == z2;
                    if (endX && endZ) {
                        sheet.put(x, y + h, z, look.beam("y"));
                    } else if (endX || endZ) {
                        sheet.put(x, y + h, z, h == 1 || stone ? look.stone() : h == storeys ? look.beam(endZ ? "x" : "z") : look.fill());
                    }
                }
            }
        }
        for (int x = x1 + 2; x <= x2 - 2; x += 2) {
            if (doorX == 0 || Math.abs(x - x1 - doorX) > 1) {
                sheet.put(x, y + 2, z2, "glass_pane");
            }
            sheet.put(x, y + 2, z1, "glass_pane");
        }
        for (int z = z1 + 2; z <= z2 - 2; z += 2) {
            sheet.put(x1, y + 2, z, "glass_pane");
            sheet.put(x2, y + 2, z, "glass_pane");
        }
        if (doorX > 0) {
            sheet.put(x1 + doorX, y + 1, z2, look.accent() + "_door[facing=north,half=lower,hinge=left]");
            sheet.put(x1 + doorX, y + 2, z2, look.accent() + "_door[facing=north,half=upper,hinge=left]");
            sheet.door(x1 + doorX, y + 1, z2);
        }
        roof(sheet, x1, z1, x2, z2, y + storeys + 1, true);
    }

    /** Satteldach mit einem Block Überstand, First von Westen nach Osten. y ist die unterste Reihe. gable schließt die Giebel. */
    static void roof(Sheet sheet, int x1, int z1, int x2, int z2, int y, boolean gable) {
        Palette look = sheet.look;
        int depth = z2 - z1 + 1;
        int rows = (depth + 2) / 2;
        for (int row = 0; row < rows; row++) {
            int front = z2 + 1 - row;
            int rear = z1 - 1 + row;
            for (int x = x1 - 1; x <= x2 + 1; x++) {
                sheet.part("Dach", Phase.DACH);
                sheet.put(x, y - 1 + row, front, look.roof("north"));
                sheet.put(x, y - 1 + row, rear, look.roof("south"));
                if (row > 0 && gable && (x == x1 || x == x2)) {
                    sheet.part("Giebel", Phase.ROHBAU);
                    for (int z = rear + 1; z < front; z++) {
                        sheet.put(x, y - 1 + row, z, look.fill());
                    }
                }
            }
        }
        sheet.part("Dach", Phase.DACH);
        if (depth % 2 == 1) {
            for (int x = x1 - 1; x <= x2 + 1; x++) {
                sheet.put(x, y - 1 + rows, z1 + depth / 2, look.roofSlab(false));
            }
        }
    }

    /** Hellere Ortgänge für ein {@link #roof}, damit ein großes Dach nicht nur eine dunkle Fläche ist. */
    static void verge(Sheet sheet, int x1, int x2, int z1, int z2, int y) {
        sheet.part("Ortgang", Phase.DACH);
        for (int row = 0; row < (z2 - z1 + 3) / 2; row++) {
            for (int x : new int[] {x1 - 1, x2 + 1}) {
                sheet.put(x, y - 1 + row, z2 + 1 - row, sheet.look.stairs("north"));
                sheet.put(x, y - 1 + row, z1 - 1 + row, sheet.look.stairs("south"));
            }
        }
    }

    /** Pfosten mit Dach darüber, an allen Seiten offen. */
    static void shed(Sheet sheet, int x1, int z1, int x2, int z2, int y, int height) {
        sheet.part("Schuppen", Phase.ROHBAU);
        for (int x : new int[] {x1, x2}) {
            for (int z : new int[] {z1, z2}) {
                for (int h = 1; h <= height; h++) {
                    sheet.put(x, y + h, z, sheet.look.log("y"));
                }
                sheet.pile(x, y, z, sheet.look.log("y"));
            }
        }
        for (int x = x1 + 1; x < x2; x++) {
            sheet.put(x, y + height, z1, sheet.look.beam("x"));
            sheet.put(x, y + height, z2, sheet.look.beam("x"));
        }
        for (int z = z1 + 1; z < z2; z++) {
            sheet.put(x1, y + height, z, sheet.look.beam("z"));
            sheet.put(x2, y + height, z, sheet.look.beam("z"));
        }
        roof(sheet, x1, z1, x2, z2, y + height + 1, true);
    }

    /** Bude, drei breit und drei tief, Tresen nach Süden. x und z sind die Mitte. */
    static void stall(Sheet sheet, int x, int z, int y, String cloth, String... goods) {
        Palette look = sheet.look;
        sheet.part("Bude", Phase.ROHBAU);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                sheet.put(x + dx, y, z + dz, look.planks());
            }
        }
        for (int dx : new int[] {-1, 1}) {
            for (int h = 1; h <= 3; h++) {
                sheet.put(x + dx, y + h, z - 1, look.beam("y"));
            }
            sheet.put(x + dx, y + 1, z + 1, look.planks());
            sheet.put(x + dx, y + 2, z + 1, look.fence());
            sheet.put(x + dx, y + 3, z + 1, look.fence());
            sheet.put(x + dx, y + 1, z, look.planks());
        }
        sheet.put(x, y + 1, z + 1, "barrel[facing=up]");
        for (int h = 1; h <= 3; h++) {
            sheet.put(x, y + h, z - 1, look.planks());
        }
        sheet.part("Tuchdach", Phase.DACH);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                sheet.put(x + dx, y + 4, z + dz, Math.floorMod(dx, 2) == 0 ? "white_wool" : cloth);
            }
        }
        sheet.part("Auslage", Phase.EINRICHTUNG);
        for (int i = 0; i < goods.length; i++) {
            sheet.put(x - 1 + 2 * i, y + 2, z, goods[i]);
        }
        sheet.put(x, y + 3, z, "lantern[hanging=true]");
        sheet.workplace(x, y + 1, z + 1);
    }

    /** Zaunpfosten mit Laterne. */
    static void lamp(Sheet sheet, int x, int y, int z) {
        sheet.part("Licht", Phase.SCHMUCK);
        sheet.pile(x, y, z, sheet.look.stone());
        sheet.put(x, y + 1, z, sheet.look.fence());
        sheet.put(x, y + 2, z, sheet.look.fence());
        sheet.put(x, y + 3, z, "lantern");
    }

    /** Stapel aus liegenden Stämmen, unten breit. */
    static void logs(Sheet sheet, int x1, int x2, int z, int y, int high) {
        for (int row = 0; row < high; row++) {
            for (int dz = 0; dz < high - row; dz++) {
                for (int x = x1; x <= x2; x++) {
                    sheet.put(x, y + 1 + row, z + dz, sheet.look.log("x"));
                }
            }
        }
    }

    /** Zaun rundherum, lückenlos auch am Hang. Bei gateX bleibt vorn ein Tor. */
    static void pen(Sheet sheet, int x1, int z1, int x2, int z2, int gateX) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (x != x1 && x != x2 && z != z1 && z != z2 || sheet.wet(x, z)) {
                    continue;
                }
                int ground = sheet.ground(x, z);
                boolean gate = x == gateX && z == z2;
                sheet.putIfFree(x, ground + 1, z, gate ? sheet.look.wood() + "_fence_gate[facing=south]" : sheet.look.fence());
                // Steht der Nachbar höher, wächst der Zaun mit, sonst springt das Vieh hinaus
                for (int[] side : SIDES) {
                    if (!gate && sheet.owns(x + side[0], z + side[1]) && sheet.ground(x + side[0], z + side[1]) > ground) {
                        sheet.putIfFree(x, ground + 2, z, sheet.look.fence());
                    }
                }
            }
        }
    }
}
