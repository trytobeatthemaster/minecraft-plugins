package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Was auf einem Platz oder am Ortsrand steht: Brunnen, Markt, Post, Badehaus und die Palisade. */
final class Square {

    private Square() {
    }

    /** Das Dach darüber ist nicht nur schön: Unter freiem Himmel friert das Wasser zu. */
    static void well(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = Math.floorDiv(sheet.back + sheet.front, 2);
        int y = sheet.settle(x - 2, z - 2, x + 2, z + 2);
        sheet.part("Pflaster", Phase.ROHBAU);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                sheet.put(x + dx, y, z + dz, sheet.dice("pflaster", dx, dz).chance(0.3) ? "gravel" : look.stone());
            }
        }
        sheet.part("Brunnen", Phase.ROHBAU);
        String ring = stage == 1 ? look.stone() : look.stone().equals("stone_bricks") ? "polished_andesite" : "stone_bricks";
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                sheet.put(x + dx, y - 1, z + dz, look.stone());
                if (dx != 0 || dz != 0) {
                    sheet.put(x + dx, y + 1, z + dz, ring);
                }
            }
        }
        for (int dx : new int[] {-1, 1}) {
            sheet.put(x + dx, y + 2, z, look.fence());
            sheet.put(x + dx, y + 3, z, look.fence());
        }
        sheet.part("Dach", Phase.DACH);
        for (int dx = -2; dx <= 2; dx++) {
            sheet.put(x + dx, y + 4, z + 1, look.roof("north"));
            sheet.put(x + dx, y + 4, z - 1, look.roof("south"));
            sheet.put(x + dx, y + 4, z, look.accent() + "_planks");
            sheet.put(x + dx, y + 5, z, look.roofSlab(false));
        }
        sheet.part("Wasser", Phase.AUSBAU);
        sheet.put(x, y, z, "water");
        sheet.put(x, y + 1, z, "water");
        sheet.part("Licht", Phase.SCHMUCK);
        sheet.put(x, y + 3, z, "lantern[hanging=true]");
        if (stage >= 2) {
            // Für den Fall, dass es brennt: volle Kessel und Eimerfässer griffbereit
            sheet.part("Löschplatz", Phase.EINRICHTUNG);
            for (int dx : new int[] {-2, 2}) {
                sheet.put(x + dx, y + 1, z - 1, "water_cauldron[level=3]");
                sheet.put(x + dx, y + 1, z, "water_cauldron[level=3]");
                sheet.put(x + dx, y + 1, z + 1, "barrel[facing=up]");
                sheet.put(x + dx, y + 2, z + 1, "lantern");
            }
            for (int dx = -1; dx <= 1; dx++) {
                sheet.put(x + dx, y + 1, z - 2, look.cut() + "_stairs[facing=south,half=bottom]");
            }
        }
    }

    /** Zuerst drei Buden, dann der Karrenstall, zuletzt das Waaghaus. */
    static void market(Sheet sheet, int stage) {
        if (sheet.width() >= Plaza.WIDTH && sheet.length() >= Plaza.DEPTH) {
            Plaza.market(sheet, stage);
            return;
        }
        Palette look = sheet.look;
        int y = sheet.settle(sheet.left, sheet.back, sheet.right, sheet.front);
        int x = sheet.middle();
        sheet.part("Pflaster", Phase.ROHBAU);
        for (int px = sheet.left; px <= sheet.right; px++) {
            for (int z = sheet.back; z <= sheet.front; z++) {
                double tone = sheet.dice("pflaster").patch(px, z, 3) * 0.6 + sheet.dice("stein", px, z).next() * 0.4;
                sheet.put(px, y, z, tone > 0.62 ? "andesite" : tone > 0.36 ? look.stone() : "gravel");
            }
        }
        Carpentry.stall(sheet, sheet.left + 2, sheet.front - 3, y, look.wool(), "hay_block[axis=y]", "pumpkin");
        Carpentry.stall(sheet, sheet.right - 2, sheet.front - 3, y, "green_wool", "white_wool", look.wool());
        if (sheet.length() >= 11) {
            Carpentry.stall(sheet, x, sheet.front - 7, y, look.wool(), "barrel[facing=up]", look.log("y"));
        }
        for (int lx : new int[] {sheet.left, sheet.right}) {
            Carpentry.lamp(sheet, lx, y, sheet.front);
        }
        if (stage >= 2) {
            cartShed(sheet, y);
        }
        if (stage >= 3) {
            Carpentry.cottage(sheet, sheet.right - 4, sheet.back + 1, sheet.right, sheet.back + 4, y, 2, 3, true);
            sheet.part("Waage", Phase.EINRICHTUNG);
            sheet.put(sheet.right - 1, y + 1, sheet.back + 2, "barrel[facing=up]");
            sheet.put(sheet.right - 3, y + 1, sheet.back + 2, "cartography_table");
            sheet.put(sheet.right - 2, y + 3, sheet.back + 2, "lantern[hanging=true]");
            sheet.put(sheet.right - 2, y + 4, sheet.back + 2, look.beam("x"));
            sheet.workplace(sheet.right - 3, y + 1, sheet.back + 2);
        }
    }

    private static void cartShed(Sheet sheet, int y) {
        Palette look = sheet.look;
        int x = sheet.left;
        int z = sheet.back + 1;
        Carpentry.shed(sheet, x, z, x + 4, z + 3, y, 3);
        sheet.part("Karren", Phase.EINRICHTUNG);
        sheet.put(x + 1, y + 1, z + 1, "hay_block[axis=x]");
        sheet.put(x + 1, y + 2, z + 1, "hay_block[axis=x]");
        // Ein Karren: Ladefläche auf zwei Rädern, davor die Deichsel
        sheet.put(x + 2, y + 1, z + 2, look.slab(true));
        sheet.put(x + 3, y + 1, z + 2, look.slab(true));
        sheet.put(x + 2, y + 1, z + 1, look.wood() + "_trapdoor[facing=north,half=bottom,open=true]");
        sheet.put(x + 3, y + 1, z + 1, look.wood() + "_trapdoor[facing=north,half=bottom,open=true]");
        sheet.put(x + 2, y + 2, z + 2, "barrel[facing=up]");
        sheet.store(x + 2, y + 2, z + 2);
    }

    /** Eine schmale Hütte mit Schalter zur Straße. */
    static void post(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x1 = sheet.left + 1;
        int x2 = Math.min(sheet.right - 1, x1 + 6);
        int z2 = sheet.front - 1;
        int z1 = Math.max(sheet.back + 1, z2 - 5);
        int y = sheet.settle(sheet.left, sheet.back, sheet.right, sheet.front);
        sheet.part("Weg", Phase.ROHBAU);
        for (int x = x1; x <= x2; x++) {
            sheet.put(x, y, sheet.front, "gravel");
        }
        Carpentry.cottage(sheet, x1, z1, x2, z2, y, 1, 3, false);
        sheet.part("Post", Phase.EINRICHTUNG);
        // Unter dem Schalter liegt, was noch zugestellt werden muss
        sheet.put(x2 - 1, y + 2, z2, look.accent() + "_trapdoor[facing=south,half=bottom,open=false]");
        sheet.put(x2 - 1, y + 1, z1 + 1, "barrel[facing=south]");
        sheet.put(x2 - 1, y + 2, z1 + 1, "barrel[facing=south]");
        sheet.put(x2 - 2, y + 1, z1 + 1, "lectern[facing=south]");
        sheet.put(x1 + 1, y + 1, z1 + 1, "bookshelf");
        sheet.put((x1 + x2) / 2, y + 3, (z1 + z2) / 2, "lantern[hanging=true]");
        sheet.put((x1 + x2) / 2, y + 4, (z1 + z2) / 2, look.beam("x"));
        sheet.workplace(x2 - 2, y + 1, z1 + 1);
        sheet.store(x2 - 1, y + 1, z1 + 1);
        sheet.part("Briefkasten", Phase.SCHMUCK);
        sheet.put(sheet.right, y + 1, sheet.front, look.fence());
        sheet.put(sheet.right, y + 2, sheet.front, "red_glazed_terracotta[facing=south]");
        sheet.put(sheet.right, y + 3, sheet.front, "snow[layers=2]");
        sheet.put(x1 + 2, y + 2, sheet.front, "lantern[hanging=true]");
    }

    /** Ein warmes Becken unter Dach, später kommt der Dampfraum dazu. */
    static void bathhouse(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int y = sheet.settle(sheet.left, sheet.back, sheet.right, sheet.front);
        int x1 = sheet.left + 1;
        int x2 = sheet.right - 1;
        int z2 = sheet.front - 1;
        int z1 = Math.max(sheet.back + 4, z2 - 5);
        Carpentry.cottage(sheet, x1, z1, x2, z2, y, 2, 3, true);
        sheet.part("Becken", Phase.AUSBAU);
        int px2 = x2 - 2;
        int px1 = Math.max(x1 + 4, px2 - 3);
        for (int x = px1 - 1; x <= px2 + 1; x++) {
            for (int z = z1 + 1; z <= z2 - 1; z++) {
                boolean edge = x == px1 - 1 || x == px2 + 1 || z == z1 + 1 || z == z2 - 1;
                sheet.put(x, y, z, edge ? "smooth_sandstone" : "water");
                sheet.put(x, y - 1, z, look.stone());
                if (!edge) {
                    // Magma unter dem Wasser macht Blasen, unter einem Block Wasser zieht es niemanden hinunter
                    sheet.put(x, y - 1, z, (x + z) % 3 == 0 ? "glowstone" : look.stone());
                }
            }
        }
        sheet.part("Einrichtung", Phase.EINRICHTUNG);
        sheet.put(x1 + 1, y + 1, z1 + 1, look.wood() + "_stairs[facing=west,half=bottom]");
        sheet.put(x1 + 1, y + 1, z1 + 2, look.wood() + "_stairs[facing=west,half=bottom]");
        sheet.put(x1 + 3, y + 1, z1 + 1, "white_wool");
        sheet.put((x1 + x2) / 2, y + 3, (z1 + z2) / 2, "lantern[hanging=true]");
        sheet.put((x1 + x2) / 2, y + 4, (z1 + z2) / 2, look.beam("x"));
        if (stage >= 2) {
            Carpentry.cottage(sheet, x1, sheet.back + 1, Math.min(x2, x1 + 5), z1 - 1, y, 0, 3, true);
            sheet.part("Dampfraum", Phase.EINRICHTUNG);
            sheet.put(x1 + 2, y + 1, z1, look.accent() + "_door[facing=south,half=lower,hinge=left]");
            sheet.put(x1 + 2, y + 2, z1, look.accent() + "_door[facing=south,half=upper,hinge=left]");
            sheet.clear(x1 + 2, y + 1, z1 - 1);
            sheet.clear(x1 + 2, y + 2, z1 - 1);
            sheet.put(x1 + 4, y + 1, sheet.back + 2, "campfire[facing=north,lit=true,signal_fire=true]");
            sheet.put(x1 + 1, y + 1, sheet.back + 2, look.wood() + "_stairs[facing=west,half=bottom]");
        }
    }

    /**
     * Tor über die Straße, danach der Pfahlzaun zu beiden Seiten, zuletzt ein Seitentor mit Wachstand. In der Mitte bleiben fünf Blöcke frei.
     */
    static void palisade(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = Math.floorDiv(sheet.back + sheet.front, 2);
        int top = Math.max(base(sheet, x - 3, z), base(sheet, x + 3, z)) + 5;
        sheet.part("Tor", Phase.ROHBAU);
        for (int px : new int[] {x - 3, x + 3}) {
            sheet.pile(px, top, z, look.log("y"));
            sheet.put(px, top + 1, z, "lantern");
        }
        for (int px = x - 2; px <= x + 2; px++) {
            sheet.put(px, top, z, look.beam("x"));
            sheet.put(px, top + 1, z, look.roofSlab(false));
        }
        sheet.part("Kranz", Phase.SCHMUCK);
        sheet.put(x, top - 1, z, "lantern[hanging=true]");
        for (int px : new int[] {x - 2, x - 1, x + 1, x + 2}) {
            sheet.put(px, top - 1, z, look.wood().equals("spruce") ? "spruce_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
        }
        if (stage < 2) {
            return;
        }
        sheet.part("Palisade", Phase.AUSBAU);
        for (int side : new int[] {-1, 1}) {
            for (int px = x + 4 * side; sheet.owns(px, z); px += side) {
                boolean gate = stage >= 3 && side == 1 && px == x + 7;
                int ground = base(sheet, px, z);
                if (gate) {
                    sheet.put(px, ground + 1, z, look.wood() + "_fence_gate[facing=south]");
                    sheet.put(px, ground + 3, z, look.beam("x"));
                    continue;
                }
                sheet.pile(px, ground + (Math.floorMod(px, 2) == 0 ? 4 : 3), z, look.log("y"));
            }
        }
        if (stage >= 3 && sheet.owns(x - 6, z - 2)) {
            sheet.part("Wachstand", Phase.AUSBAU);
            int floor = base(sheet, x - 6, z) + 3;
            for (int px = x - 7; px <= x - 5; px++) {
                for (int pz = z - 3; pz <= z - 1; pz++) {
                    sheet.put(px, floor, pz, look.planks());
                    if (px != x - 6 && pz != z - 2 || px == x - 5) {
                        sheet.pile(px, floor - 1, pz, look.log("y"));
                    }
                }
                sheet.put(px, floor + 1, z - 3, look.fence());
            }
            for (int h = base(sheet, x - 4, z - 2) + 1; h <= floor; h++) {
                sheet.put(x - 4, h, z - 2, "ladder[facing=east]");
            }
            sheet.put(x - 7, floor + 1, z - 2, look.fence());
            sheet.put(x - 7, floor + 2, z - 2, "lantern");
        }
    }

    private static int base(Sheet sheet, int x, int z) {
        return sheet.wet(x, z) ? -1 : sheet.ground(x, z);
    }
}
