package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Was am Wasser steht: Steg, Werft und Laternenturm. Hinten liegt das Wasser. */
final class Harbour {

    private static final int POST_EVERY = 5;

    private Harbour() {
    }

    /** Wächst mit jeder Stufe weiter hinaus, zuletzt steht am Land die Räucherhütte. */
    static void pier(Sheet sheet, int stage) {
        if (sheet.width() >= Quay.GRAND && sheet.length() >= 20) {
            Quay.pier(sheet, stage);
            return;
        }
        Palette look = sheet.look;
        int length = sheet.length();
        int reach = stage == 1 ? Math.max(Math.min(length, 9), length * 2 / 5) : length;
        sheet.part("Steg", Phase.ROHBAU);
        for (int i = 0; i < reach; i++) {
            int z = sheet.front - i;
            for (int x = sheet.left; x <= sheet.right; x++) {
                if (sheet.wet(x, z) || sheet.ground(x, z) < 0) {
                    sheet.put(x, 0, z, look.planks());
                } else if (sheet.ground(x, z) == 0) {
                    sheet.put(x, 0, z, "gravel");
                }
            }
            if (i % POST_EVERY == POST_EVERY - 1) {
                for (int x : new int[] {sheet.left, sheet.right}) {
                    if (sheet.wet(x, z)) {
                        sheet.put(x, 0, z, look.log("y"));
                        sheet.pile(x, -1, z, look.log("y"));
                        sheet.put(x, 1, z, look.log("y"));
                        if (i / POST_EVERY % 2 == (x == sheet.left ? 0 : 1)) {
                            sheet.part("Licht", Phase.SCHMUCK);
                            sheet.put(x, 2, z, "lantern");
                            sheet.part("Steg", Phase.ROHBAU);
                        }
                    }
                }
            }
        }
        sheet.part("Fischerei", Phase.EINRICHTUNG);
        barrel(sheet, sheet.right, sheet.front - Math.min(length, Math.max(9, length * 2 / 5)) + 1);
        if (stage >= 2) {
            barrel(sheet, sheet.left, sheet.back);
            sheet.putIfFree(sheet.right, 1, sheet.back, look.fence());
            sheet.put(sheet.right, 2, sheet.back, "lantern");
        }
        if (stage >= 3) {
            smokehouse(sheet);
        }
    }

    private static void barrel(Sheet sheet, int x, int z) {
        sheet.putIfFree(x, 1, z, "barrel[facing=up]");
        sheet.workplace(x, 1, z);
    }

    /** Ein Dach über dem Steg, in der Mitte bleibt der Weg frei. */
    private static void smokehouse(Sheet sheet) {
        Palette look = sheet.look;
        int z2 = sheet.front - 2;
        while (z2 > sheet.back + 4 && !(sheet.wet(sheet.left, z2) || sheet.ground(sheet.left, z2) <= 0)) {
            z2--;
        }
        int z1 = z2 - 3;
        sheet.part("Räucherhütte", Phase.ROHBAU);
        for (int x : new int[] {sheet.left, sheet.right}) {
            for (int z = z1; z <= z2; z++) {
                boolean post = z == z1 || z == z2;
                sheet.put(x, 0, z, look.planks());
                sheet.put(x, 1, z, post ? look.log("y") : look.planks());
                sheet.put(x, 2, z, post ? look.log("y") : look.fence());
                sheet.put(x, 3, z, post ? look.log("y") : look.beam("z"));
            }
        }
        sheet.put(sheet.left, 1, z1 + 1, "smoker[facing=east,lit=true]");
        sheet.put(sheet.right, 1, z1 + 1, "barrel[facing=west]");
        sheet.workplace(sheet.left, 1, z1 + 1);
        sheet.store(sheet.right, 1, z1 + 1);
        sheet.part("Dach", Phase.DACH);
        for (int z = z1; z <= z2; z++) {
            for (int x = sheet.left; x <= sheet.right; x++) {
                boolean edge = x == sheet.left || x == sheet.right;
                sheet.put(x, edge ? 4 : 5, z, edge ? look.roof(x == sheet.left ? "east" : "west") : look.roofSlab(false));
            }
        }
        sheet.part("Fischerei", Phase.EINRICHTUNG);
        sheet.put(sheet.middle(), 4, z1 + 1, "lantern[hanging=true]");
    }

    static void shipyard(Sheet sheet, int stage) {
        if (sheet.width() >= Shipyard.SIZE && sheet.length() >= Shipyard.SIZE) {
            Shipyard.draw(sheet, stage);
            return;
        }
        Palette look = sheet.look;
        int split = sheet.left + Math.min(10, sheet.width() * 3 / 5);
        // Halle links an der Straße
        int hallBack = sheet.front - Math.min(8, sheet.length() - 5);
        int y = sheet.settle(sheet.left, hallBack, split, sheet.front);
        sheet.part("Boden", Phase.ROHBAU);
        sheet.pave(sheet.left, hallBack, split, sheet.front, y, "coarse_dirt");
        Carpentry.shed(sheet, sheet.left + 1, hallBack + 1, split - 1, sheet.front - 1, y, 4);
        sheet.part("Rückwand", Phase.ROHBAU);
        for (int h = 1; h <= 3; h++) {
            for (int z = hallBack + 2; z <= sheet.front - 2; z++) {
                sheet.put(sheet.left + 1, y + h, z, look.planks());
            }
        }
        hull(sheet, sheet.left + 4, split - 3, (hallBack + sheet.front) / 2, y + 1);
        sheet.part("Werkzeug", Phase.EINRICHTUNG);
        sheet.put(sheet.left + 2, y + 1, hallBack + 2, "crafting_table");
        sheet.put(sheet.left + 2, y + 1, hallBack + 3, "barrel[facing=up]");
        sheet.put(sheet.left + 2, y + 1, sheet.front - 2, "fletching_table");
        sheet.put((sheet.left + split) / 2, y + 4, (hallBack + sheet.front) / 2, "lantern[hanging=true]");
        sheet.put((sheet.left + split) / 2, y + 5, (hallBack + sheet.front) / 2, look.beam("x"));
        sheet.workplace(sheet.left + 2, y + 1, hallBack + 2);
        sheet.store(sheet.left + 2, y + 1, hallBack + 3);
        if (stage >= 2) {
            slipway(sheet, split + 2, Math.min(sheet.right - 1, split + 6), y);
        }
        if (stage >= 3) {
            dock(sheet, hallBack);
        }
        if (stage >= 4) {
            beacon(sheet, sheet.right - 1, sheet.back + 1);
        }
    }

    /** Ein Rumpf in Arbeit: Kiel, Spanten, unten beplankt. */
    private static void hull(Sheet sheet, int x1, int x2, int z, int y) {
        Palette look = sheet.look;
        sheet.part("Rumpf", Phase.AUSBAU);
        for (int x = x1; x <= x2; x++) {
            boolean end = x == x1 || x == x2;
            sheet.put(x, y, z, end ? look.stairs(x == x1 ? "east" : "west") : look.beam("x"));
            if (!end) {
                sheet.put(x, y, z - 1, look.wood() + "_stairs[facing=south,half=top]");
                sheet.put(x, y, z + 1, look.wood() + "_stairs[facing=north,half=top]");
                if ((x - x1) % 2 == 1) {
                    sheet.put(x, y + 1, z - 1, look.fence());
                    sheet.put(x, y + 1, z + 1, look.fence());
                }
            }
        }
    }

    /** Schräge aus Bohlen vom Land ins Wasser. */
    private static void slipway(Sheet sheet, int x1, int x2, int y) {
        Palette look = sheet.look;
        int top = sheet.front - 2;
        int bottom = sheet.back + 2;
        sheet.part("Helling", Phase.ROHBAU);
        for (int z = bottom; z <= top; z++) {
            int height = Math.min(y, -1 + (z - bottom) * (y + 1) / Math.max(1, top - bottom));
            for (int x = x1; x <= x2; x++) {
                if (sheet.wet(x, z)) {
                    sheet.put(x, height, z, look.planks());
                    if (x == x1 || x == x2) {
                        sheet.pile(x, height - 1, z, look.log("y"));
                    }
                } else {
                    sheet.level(x, z, x, z, Math.max(height, Math.min(sheet.ground(x, z), y)));
                    sheet.put(x, sheet.ground(x, z), z, look.planks());
                }
            }
            for (int x : new int[] {x1, x2}) {
                int ground = sheet.wet(x, z) ? height : sheet.ground(x, z);
                sheet.put(x, ground + 1, z, look.roofSlab(false));
            }
        }
        int middle = (x1 + x2) / 2;
        sheet.part("Winde", Phase.AUSBAU);
        for (int x : new int[] {middle - 1, middle + 1}) {
            sheet.put(x, sheet.ground(x, top) + 1, top, look.log("y"));
            sheet.put(x, sheet.ground(x, top) + 2, top, look.log("y"));
        }
        sheet.put(middle, sheet.ground(middle, top) + 2, top, look.beam("x"));
        sheet.put(middle, sheet.ground(middle, top) + 1, top, look.beam("x"));
    }

    private static void dock(Sheet sheet, int hallBack) {
        Palette look = sheet.look;
        sheet.part("Dock", Phase.ROHBAU);
        int z2 = Math.min(sheet.back + 1, hallBack - 1);
        for (int z = sheet.back; z <= z2; z++) {
            for (int x = sheet.left; x <= sheet.right; x++) {
                if (sheet.wet(x, z) || sheet.ground(x, z) <= 0) {
                    boolean pole = (x - sheet.left) % 4 == 0 && z == sheet.back;
                    if (sheet.at(x, 0, z) == null) {
                        sheet.put(x, 0, z, pole ? look.log("y") : look.planks());
                    }
                    if (pole) {
                        sheet.pile(x, -1, z, look.log("y"));
                        sheet.putIfFree(x, 1, z, look.log("y"));
                    }
                }
            }
        }
        int x = sheet.left + 3;
        int foot = Math.max(0, sheet.wet(x, z2) ? 0 : sheet.ground(x, z2));
        sheet.part("Kran", Phase.AUSBAU);
        for (int h = 1; h <= 5; h++) {
            sheet.put(x, foot + h, z2, look.log("y"));
        }
        for (int i = 1; i <= 3; i++) {
            sheet.put(x + i, foot + 5, z2, look.beam("x"));
        }
        sheet.put(x + 3, foot + 4, z2, look.fence());
        sheet.put(x + 3, foot + 3, z2, "hay_block[axis=y]");
        sheet.part("Dock", Phase.EINRICHTUNG);
        sheet.putIfFree(sheet.left + 1, foot + 1, sheet.back, "barrel[facing=up]");
        sheet.putIfFree(sheet.left + 2, foot + 1, sheet.back, "barrel[facing=up]");
    }

    /** Kleiner Turm mit Feuerschale, drei breit. x und z sind die Mitte. */
    static void beacon(Sheet sheet, int x, int z) {
        Palette look = sheet.look;
        int y = sheet.wet(x, z) ? 0 : Math.max(0, sheet.ground(x, z));
        sheet.part("Leuchtfeuer", Phase.ROHBAU);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int h = 0; h <= 6; h++) {
                    boolean corner = dx != 0 && dz != 0;
                    if (h < 2 || !corner) {
                        sheet.put(x + dx, y + h, z + dz, look.stone());
                    }
                }
                sheet.pile(x + dx, y - 1, z + dz, look.stone());
                sheet.put(x + dx, y + 7, z + dz, look.cut() + "_slab[type=bottom]");
            }
        }
        sheet.put(x, y + 7, z, look.stone());
        sheet.part("Leuchtfeuer", Phase.SCHMUCK);
        sheet.put(x, y + 8, z, "campfire[facing=north,lit=true,signal_fire=false]");
    }

    /** Mitten im Wasser steht der Turm auf einer Aufschüttung, vorn führt das Pflaster bis an den Rand. */
    private static void islet(Sheet sheet, int x, int z) {
        Palette look = sheet.look;
        double reach = Math.min(sheet.width(), sheet.length()) / 2.0 + 0.3;
        for (int px = sheet.left; px <= sheet.right; px++) {
            for (int pz = sheet.back; pz <= sheet.front; pz++) {
                double away = Math.hypot(px - x, pz - z);
                boolean path = Math.abs(px - x) <= 1 && pz > z;
                if (away > reach && !path) {
                    continue;
                }
                boolean rim = away > reach - 1.2 && !path;
                double tone = sheet.dice("brocken", px, pz).next();
                sheet.put(px, 0, pz, rim ? tone > 0.5 ? "andesite" : look.paving() : tone > 0.6 ? look.paving() : look.ashlar());
                sheet.pile(px, -1, pz, look.stone());
                if (rim && tone > 0.35 && pz <= z + 3) {
                    sheet.put(px, 1, pz, tone > 0.7 ? look.stone() : look.stoneSlab(false));
                }
            }
        }
    }

    /** Erst ein niedriges Leuchtfeuer, dann wird daraus ein Turm mit Laternenstube. */
    static void lighthouse(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = Math.floorDiv(sheet.back + sheet.front, 2);
        int y = sheet.settle(x - 3, z - 3, x + 3, z + 3);
        sheet.part("Sockel", Phase.ROHBAU);
        if (sheet.wet(x, z)) {
            islet(sheet, x, z);
        } else {
            sheet.pave(x - 3, z - 3, x + 3, z + 3, y, look.stone());
        }
        int high = stage == 1 ? 5 : 13;
        for (int h = 1; h <= high; h++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    if (wall && !corner) {
                        boolean slit = h % 4 == 3 && (dx == 0 || dz == 0);
                        sheet.put(x + dx, y + h, z + dz, slit ? "glass_pane" : h > 4 && h % 4 == 1 ? look.wool().replace("_wool", "_terracotta")
                            : h > 4 ? look.fill() : look.stone());
                    }
                }
            }
        }
        sheet.part("Leiter", Phase.AUSBAU);
        for (int h = 1; h <= high; h++) {
            sheet.put(x, y + h, z - 1, "ladder[facing=south]");
        }
        sheet.put(x, y + 1, z + 2, look.accent() + "_door[facing=north,half=lower,hinge=left]");
        sheet.put(x, y + 2, z + 2, look.accent() + "_door[facing=north,half=upper,hinge=left]");
        sheet.door(x, y + 1, z + 2);
        sheet.part("Plattform", Phase.DACH);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx != 0 || dz != -1) {
                    sheet.put(x + dx, y + high + 1, z + dz, look.planks());
                }
                if ((Math.abs(dx) == 2 || Math.abs(dz) == 2) && stage == 1) {
                    sheet.put(x + dx, y + high + 2, z + dz, look.fence());
                }
            }
        }
        sheet.put(x, y + high + 1, z - 1, look.accent() + "_trapdoor[facing=south,half=top,open=false]");
        if (stage == 1) {
            sheet.part("Feuer", Phase.SCHMUCK);
            sheet.put(x, y + high + 2, z, look.stone());
            sheet.put(x, y + high + 3, z, "campfire[facing=north,lit=true,signal_fire=false]");
            return;
        }
        sheet.part("Laternenstube", Phase.DACH);
        for (int h = 2; h <= 4; h++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    if (corner) {
                        sheet.put(x + dx, y + high + h, z + dz, look.log("y"));
                    } else if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                        sheet.put(x + dx, y + high + h, z + dz, "glass");
                    }
                }
            }
        }
        for (int ring = 0; ring <= 2; ring++) {
            for (int dx = ring - 2; dx <= 2 - ring; dx++) {
                for (int dz = ring - 2; dz <= 2 - ring; dz++) {
                    sheet.put(x + dx, y + high + 5 + ring, z + dz, ring == 2 ? look.stone() : look.accent() + "_planks");
                }
            }
        }
        sheet.part("Laterne", Phase.SCHMUCK);
        sheet.put(x, y + high + 2, z, look.stone());
        sheet.put(x, y + high + 3, z, "glowstone");
        sheet.put(x, y + high + 4, z, "glowstone");
    }
}
