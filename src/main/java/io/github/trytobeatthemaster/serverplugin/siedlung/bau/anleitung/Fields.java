package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Was am Rand des Orts liegt: Holzplatz, Feldhof und Schäferei. */
final class Fields {

    private Fields() {
    }

    /** Stapel und Hackklotz, dann die Sägegrube, zuletzt der Schuppen zum Trocknen. */
    static void timberyard(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int y = sheet.settle(sheet.left, sheet.back, sheet.right, sheet.front);
        sheet.part("Boden", Phase.ROHBAU);
        for (int x = sheet.left; x <= sheet.right; x++) {
            for (int z = sheet.back; z <= sheet.front; z++) {
                sheet.put(x, y, z, sheet.dice("boden").patch(x, z, 3) > 0.55 ? "podzol" : "coarse_dirt");
            }
        }
        sheet.part("Stapel", Phase.AUSBAU);
        Carpentry.logs(sheet, sheet.left + 1, sheet.left + 4, sheet.front - 4, y, 3);
        sheet.part("Hackklotz", Phase.EINRICHTUNG);
        sheet.put(sheet.right - 2, y + 1, sheet.front - 2, look.log("y"));
        sheet.put(sheet.right - 1, y + 1, sheet.front - 3, look.slab(false));
        sheet.put(sheet.right - 3, y + 1, sheet.front - 3, "crafting_table");
        sheet.put(sheet.right - 1, y + 1, sheet.front - 1, "barrel[facing=up]");
        sheet.workplace(sheet.right - 3, y + 1, sheet.front - 3);
        sheet.store(sheet.right - 1, y + 1, sheet.front - 1);
        Carpentry.lamp(sheet, sheet.right, y, sheet.front);
        if (stage >= 2) {
            sawpit(sheet, y);
        }
        if (stage >= 3) {
            int x2 = Math.min(sheet.right - 1, sheet.left + 7);
            Carpentry.shed(sheet, sheet.left + 1, sheet.back + 1, x2, sheet.back + 4, y, 3);
            sheet.part("Bretter", Phase.EINRICHTUNG);
            for (int x = sheet.left + 2; x < x2; x++) {
                sheet.put(x, y + 1, sheet.back + 2, look.planks());
                sheet.put(x, y + 2, sheet.back + 2, look.slab(false));
                sheet.put(x, y + 1, sheet.back + 3, look.slab(false));
            }
            sheet.put(x2 - 1, y + 1, sheet.back + 3, "stonecutter[facing=south]");
            sheet.workplace(x2 - 1, y + 1, sheet.back + 3);
        }
    }

    /** Ein Stamm auf zwei Böcken über einer Grube, einer sägt oben, einer unten. */
    private static void sawpit(Sheet sheet, int y) {
        Palette look = sheet.look;
        int z = Math.max(sheet.back + 6, sheet.front - 7);
        int x1 = sheet.right - 5;
        int x2 = sheet.right - 1;
        sheet.part("Sägegrube", Phase.AUSBAU);
        for (int x = x1; x <= x2; x++) {
            for (int dz = -1; dz <= 1; dz++) {
                sheet.put(x, y, z + dz, look.planks());
            }
        }
        for (int x : new int[] {x1, x2}) {
            sheet.put(x, y + 1, z - 1, look.fence());
            sheet.put(x, y + 1, z + 1, look.fence());
            sheet.put(x, y + 1, z, look.log("z"));
        }
        for (int x = x1; x <= x2; x++) {
            sheet.put(x, y + 2, z, x < x1 + 3 ? look.log("x") : look.beam("x"));
        }
        sheet.put(x1 + 2, y + 1, z, look.accent() + "_trapdoor[facing=east,half=bottom,open=true]");
        sheet.workplace(x1 + 2, y, z + 1);
    }

    /** Ein Acker vorn, ein zweiter daneben oder dahinter, zuletzt die Scheune. */
    static void farm(Sheet sheet, int stage) {
        Palette look = sheet.look;
        // Hinten bleibt Platz für die Scheune
        int half = sheet.back + 6;
        int y = sheet.settle(sheet.left, sheet.back, sheet.right, sheet.front);
        int x = sheet.middle();
        field(sheet, sheet.left, half + 1, x - 1, sheet.front, y, "wheat[age=7]");
        sheet.part("Gerät", Phase.EINRICHTUNG);
        sheet.put(sheet.left, y + 1, half, "composter");
        sheet.put(sheet.left + 1, y + 1, half, "barrel[facing=up]");
        sheet.workplace(sheet.left, y + 1, half);
        sheet.store(sheet.left + 1, y + 1, half);
        scarecrow(sheet, x, y, sheet.front - 1);
        if (stage >= 2) {
            field(sheet, x + 1, half + 1, sheet.right, sheet.front, y, "carrots[age=7]");
            sheet.workplace(sheet.right, y + 1, half);
            sheet.put(sheet.right, y + 1, half, "composter");
        }
        if (stage >= 3) {
            int x2 = sheet.right - 1;
            Carpentry.shed(sheet, sheet.left + 1, sheet.back + 1, x2, half - 2, y, 4);
            sheet.part("Scheune", Phase.ROHBAU);
            for (int h = 1; h <= 3; h++) {
                for (int px = sheet.left + 2; px < x2; px++) {
                    sheet.put(px, y + h, sheet.back + 1, look.planks());
                }
                for (int z = sheet.back + 2; z < half - 2; z++) {
                    sheet.put(sheet.left + 1, y + h, z, look.planks());
                    sheet.put(x2, y + h, z, look.planks());
                }
            }
            sheet.part("Vorrat", Phase.EINRICHTUNG);
            for (int px = sheet.left + 2; px <= sheet.left + 4; px++) {
                sheet.put(px, y + 1, sheet.back + 2, "hay_block[axis=y]");
                sheet.put(px, y + 2, sheet.back + 2, px < sheet.left + 4 ? "hay_block[axis=x]" : "lantern");
            }
            sheet.put(x2 - 1, y + 1, sheet.back + 2, "barrel[facing=up]");
            sheet.store(x2 - 1, y + 1, sheet.back + 2);
            sheet.workplace(x2 - 2, y + 1, sheet.back + 2);
            sheet.put(x2 - 2, y + 1, sheet.back + 2, "crafting_table");
        }
    }

    /** Beet mit Rand. Das Wasser steckt unter einer Stufe, sonst friert es zu. */
    private static void field(Sheet sheet, int x1, int z1, int x2, int z2, int y, String crop) {
        Palette look = sheet.look;
        sheet.part("Acker", Phase.AUSBAU);
        int waterX = (x1 + x2) / 2;
        int waterZ = (z1 + z2) / 2;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (x == waterX && z == waterZ) {
                    sheet.put(x, y, z, look.wood() + "_slab[type=top,waterlogged=true]");
                } else if (x == x1 || x == x2 || z == z1 || z == z2) {
                    sheet.put(x, y, z, look.log(z == z1 || z == z2 ? "x" : "z"));
                } else {
                    sheet.put(x, y, z, "farmland[moisture=7]");
                }
            }
        }
        sheet.part("Saat", Phase.EINRICHTUNG);
        for (int x = x1 + 1; x < x2; x++) {
            for (int z = z1 + 1; z < z2; z++) {
                if (x != waterX || z != waterZ) {
                    sheet.put(x, y + 1, z, crop);
                }
            }
        }
        sheet.put(waterX, y + 1, waterZ, "lantern");
    }

    private static void scarecrow(Sheet sheet, int x, int y, int z) {
        sheet.part("Vogelscheuche", Phase.SCHMUCK);
        sheet.put(x, y + 1, z, sheet.look.fence());
        sheet.put(x, y + 2, z, "hay_block[axis=y]");
        sheet.put(x, y + 3, z, "carved_pumpkin[facing=south]");
    }

    /** Weide mit Unterstand, später ein geschlossener Stall mit Heu für den Winter. */
    static void sheepfold(Sheet sheet, int stage) {
        Palette look = sheet.look;
        sheet.part("Zaun", Phase.ROHBAU);
        Carpentry.pen(sheet, sheet.left, sheet.back, sheet.right, sheet.front, sheet.middle());
        int x1 = sheet.left + 1;
        int x2 = Math.min(sheet.right - 2, x1 + 5);
        int z1 = sheet.back + 1;
        int z2 = z1 + 3;
        int y = sheet.settle(x1, z1, x2, z2);
        sheet.part("Boden", Phase.ROHBAU);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                sheet.put(x, y, z, "coarse_dirt");
            }
        }
        Carpentry.shed(sheet, x1, z1, x2, z2, y, 3);
        sheet.part("Rückwand", Phase.ROHBAU);
        for (int x = x1 + 1; x < x2; x++) {
            sheet.put(x, y + 1, z1, look.planks());
            sheet.put(x, y + 2, z1, look.planks());
        }
        sheet.part("Futter", Phase.EINRICHTUNG);
        sheet.put(x1 + 1, y + 1, z1 + 1, "hay_block[axis=x]");
        sheet.put(x2 - 1, y + 1, z1 + 1, "loom[facing=south]");
        sheet.workplace(x2 - 1, y + 1, z1 + 1);
        sheet.put((x1 + x2) / 2, y + 3, z1 + 1, "lantern[hanging=true]");
        sheet.put((x1 + x2) / 2, y + 4, z1 + 1, look.beam("x"));
        int trough = sheet.front - 2;
        if (!sheet.wet(sheet.right - 2, trough)) {
            sheet.put(sheet.right - 2, sheet.ground(sheet.right - 2, trough) + 1, trough, "water_cauldron[level=3]");
        }
        if (stage >= 2) {
            sheet.part("Stallwände", Phase.ROHBAU);
            for (int z = z1 + 1; z < z2; z++) {
                for (int h = 1; h <= 2; h++) {
                    sheet.put(x1, y + h, z, look.planks());
                    sheet.put(x2, y + h, z, look.planks());
                }
            }
            for (int x : new int[] {x1 + 1, x2 - 1}) {
                sheet.put(x, y + 1, z2, look.planks());
                sheet.put(x, y + 2, z2, look.planks());
            }
            sheet.part("Winterfutter", Phase.EINRICHTUNG);
            for (int z = z1; z <= z1 + 2; z++) {
                int ground = sheet.wet(x2 + 1, z) ? 0 : sheet.ground(x2 + 1, z);
                sheet.putIfFree(x2 + 1, ground + 1, z, "hay_block[axis=z]");
            }
            sheet.put(x1 + 1, y + 2, z1 + 1, "hay_block[axis=x]");
            sheet.put(x2 - 2, y + 1, z1 + 1, "white_wool");
            sheet.workplace(x2 - 2, y + 1, z1 + 1);
        }
    }
}
