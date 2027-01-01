package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Der Marktplatz als ganzer Platz und der Hof hinter den Häusern. */
final class Plaza {

    /** Kleinere Märkte bleiben drei Buden auf einem Pflaster */
    static final int WIDTH = 21;
    static final int DEPTH = 15;
    private static final int TREE = 4;
    /** So breit sind Karrenstall und Waaghaus mit ihrem Platz */
    private static final int CORNER = 7;
    private static final int LAMP_HEIGHT = 5;

    private final Sheet sheet;
    private final Palette look;
    private final int x;
    private final int z;
    private final int y;

    private Plaza(Sheet sheet) {
        this.sheet = sheet;
        look = sheet.look;
        x = sheet.middle();
        z = Math.floorDiv(sheet.back + sheet.front, 2);
        y = sheet.settle(sheet.left, sheet.back, sheet.right, sheet.front);
    }

    // -------------------------------------------------------------------------- Markt

    /** In der Mitte die große Tanne, Buden an drei Seiten, nach vorn offen. Mit den Stufen kommen Karrenstall und Waaghaus in die Ecken. */
    static void market(Sheet sheet, int stage) {
        new Plaza(sheet).market(stage);
    }

    private void market(int stage) {
        pavement();
        rim();
        tree();
        int back = sheet.back + 2;
        int side = z + (sheet.length() >= 19 ? 0 : 1);
        booth(x - 4, back, 0, 0);
        booth(x + 4, back, 0, 1);
        booth(sheet.left + 2, side, 3, 2);
        booth(sheet.right - 2, side, 1, 3);
        for (int dx : new int[] {-1, 1}) {
            lamp(x + dx * (TREE + 2), sheet.front - 1);
            lamp(x + dx * (sheet.width() / 2 - 1), sheet.front - 1);
        }
        bench(x - TREE - 4, sheet.front - 1);
        bench(x + TREE + 3, sheet.front - 1);
        if (stage >= 2) {
            cartShed();
            booth(x, back, 0, 4);
            booth(sheet.left + 2, side + 4, 3, 5);
            lights();
        }
        if (stage >= 3) {
            weighHouse();
            booth(sheet.right - 2, side + 4, 1, 6);
        }
        sheet.snow();
    }

    /** Ein Ring aus hellem Stein um den Baum, von ihm laufen Streifen zu allen Seiten, der Rest ist gewachsenes Pflaster. */
    private void pavement() {
        sheet.part("Pflaster", Phase.ROHBAU);
        for (int px = sheet.left; px <= sheet.right; px++) {
            for (int pz = sheet.back; pz <= sheet.front; pz++) {
                double away = Math.hypot(px - x, pz - z);
                boolean ring = Math.abs(away - TREE - 1.5) < 0.55;
                boolean border = px == sheet.left + 1 || px == sheet.right - 1 || pz == sheet.back + 1 || pz == sheet.front - 1;
                boolean ray = away > TREE + 1 && (px == x || pz == z);
                double tone = sheet.dice("pflaster").patch(px, pz, 4) * 0.55 + sheet.dice("stein", px, pz).next() * 0.45;
                sheet.put(px, y, pz, ring || ray ? "polished_andesite" : border ? look.ashlar() : tone > 0.6 ? "andesite" : tone > 0.33 ? look.paving()
                    : "gravel");
            }
        }
    }

    /** Am Rand führt eine Stufe dorthin, wo die Gasse tiefer oder höher liegt. */
    private void rim() {
        sheet.part("Stufen", Phase.ROHBAU);
        for (int px = sheet.left; px <= sheet.right; px++) {
            for (int pz = sheet.back; pz <= sheet.front; pz++) {
                int dx = px == sheet.left ? -1 : px == sheet.right ? 1 : 0;
                int dz = pz == sheet.back ? -1 : pz == sheet.front ? 1 : 0;
                // In der Ecke gibt es keine, dort stieße die Treppe an zwei Seiten an
                if (dx == 0 == (dz == 0) || !sheet.owns(px, pz)) {
                    continue;
                }
                int outside = sheet.ground(px + dx, pz + dz);
                if (outside < y) {
                    sheet.put(px, y, pz, look.ashlarStairs(side(-dx, -dz)));
                    sheet.pile(px, y - 1, pz, look.stone());
                } else if (outside == y + 1) {
                    sheet.put(px, y + 1, pz, look.ashlarStairs(side(dx, dz)));
                }
            }
        }
    }

    private static String side(int dx, int dz) {
        return dx < 0 ? "west" : dx > 0 ? "east" : dz < 0 ? "north" : "south";
    }

    /** Dreizehn Blöcke hoch, mit Lichtern, Kugeln und einer Bank rund um den Fuß. */
    private void tree() {
        String leaves = "spruce_leaves[persistent=true]";
        sheet.part("Baumbeet", Phase.ROHBAU);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                if (Math.abs(dx) + Math.abs(dz) == 4) {
                    continue;
                }
                if (far == 2) {
                    sheet.put(x + dx, y + 1, z + dz, look.ashlarStairs(Math.abs(dx) == 2 ? side(-dx, 0) : side(0, -dz)));
                } else {
                    sheet.put(x + dx, y + 1, z + dz, "podzol");
                }
            }
        }
        sheet.part("Tanne", Phase.AUSBAU);
        for (int h = 2; h <= 13; h++) {
            sheet.put(x, y + h, z, "spruce_log[axis=y]");
        }
        double[] reach = {3.9, 3.4, 2.6, 3.3, 2.7, 1.9, 2.6, 1.9, 1.3, 1.5, 1};
        for (int i = 0; i < reach.length; i++) {
            for (int dx = -TREE; dx <= TREE; dx++) {
                for (int dz = -TREE; dz <= TREE; dz++) {
                    if (Math.hypot(dx, dz) <= reach[i]) {
                        sheet.putIfFree(x + dx, y + 4 + i, z + dz, leaves);
                    }
                }
            }
        }
        sheet.put(x, y + 14, z, leaves);
        sheet.put(x, y + 15, z, "glowstone");
        sheet.part("Baumschmuck", Phase.SCHMUCK);
        String[] baubles = {look.cloth() + "_concrete", "yellow_concrete", "white_concrete", "ochre_froglight[axis=y]"};
        for (int i : new int[] {0, 3, 6}) {
            for (int dx = -TREE; dx <= TREE; dx++) {
                for (int dz = -TREE; dz <= TREE; dz++) {
                    double away = Math.hypot(dx, dz);
                    if (away > reach[i] - 0.9 && away <= reach[i] && Math.floorMod(dx * 2 + dz + i, 4) == 0) {
                        sheet.put(x + dx, y + 4 + i, z + dz, baubles[sheet.dice("kugel", dx, i, dz).next(baubles.length)]);
                    }
                }
            }
        }
        for (int[] spot : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
            sheet.putIfFree(x + spot[0], y + 3, z + spot[1], "lantern[hanging=true]");
        }
    }

    // --------------------------------------------------------------------------- Buden

    /** Bude, drei mal drei. Der Tresen zeigt nach Süden, mit jeder Vierteldrehung weiter nach Westen, Norden, Osten. px und pz sind die Mitte. */
    private void booth(int px, int pz, int turns, int number) {
        String[] cloths = {look.wool(), "green_wool", "yellow_wool", "light_blue_wool"};
        String cloth = cloths[number % cloths.length];
        String[][] goods = {{"barrel[facing=up]", "pumpkin"}, {"white_wool", look.wool()}, {"hay_block[axis=y]", "potted_spruce_sapling"},
            {"decorated_pot[facing=south]", "decorated_pot[facing=south]"}, {"loom[facing=south]", "potted_fern"}, {"melon", "barrel[facing=up]"},
            {"potted_red_tulip", "brown_wool"}};
        sheet.part("Bude", Phase.ROHBAU);
        for (int dx = -1; dx <= 1; dx++) {
            put(px, pz, turns, dx, 0, -1, look.planks());
            for (int h = 1; h <= 3; h++) {
                put(px, pz, turns, dx, h, -1, dx == 0 ? look.planks() : look.beam("y"));
            }
            put(px, pz, turns, dx, 0, 0, look.planks());
            put(px, pz, turns, dx, 1, 1, dx == 0 ? "barrel[facing=up]" : look.planks());
        }
        for (int dx : new int[] {-1, 1}) {
            put(px, pz, turns, dx, 2, 1, look.fence());
            put(px, pz, turns, dx, 3, 1, look.fence());
            put(px, pz, turns, dx, 1, 0, look.planks());
        }
        sheet.part("Tuchdach", Phase.DACH);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                put(px, pz, turns, dx, 4, dz, dx == 0 ? "white_wool" : cloth);
            }
            // Der First liegt höher, so sieht das Tuch gespannt aus
            put(px, pz, turns, dx, 5, 0, dx == 0 ? "white_carpet" : cloth.replace("_wool", "_carpet"));
        }
        sheet.part("Auslage", Phase.EINRICHTUNG);
        put(px, pz, turns, -1, 2, 0, goods[number % goods.length][0]);
        put(px, pz, turns, 1, 2, 0, goods[number % goods.length][1]);
        put(px, pz, turns, 0, 3, 0, "lantern[hanging=true]");
        sheet.workplace(px + Blueprint.turn(0, 0, 1, turns).x(), y + 1, pz + Blueprint.turn(0, 0, 1, turns).z());
    }

    private void put(int px, int pz, int turns, int dx, int h, int dz, String state) {
        Pos at = Blueprint.turn(dx, h, dz, turns);
        sheet.put(px + at.x(), y + h, pz + at.z(), Blueprint.turnState(state, turns));
    }

    private void lamp(int px, int pz) {
        sheet.part("Laternenpfahl", Phase.AUSBAU);
        sheet.put(px, y + 1, pz, look.wall());
        for (int h = 2; h < LAMP_HEIGHT; h++) {
            sheet.put(px, y + h, pz, look.fence());
        }
        sheet.part("Licht", Phase.SCHMUCK);
        sheet.put(px, y + LAMP_HEIGHT, pz, "lantern");
    }

    private void bench(int px, int pz) {
        sheet.part("Bank", Phase.EINRICHTUNG);
        for (int i = 0; i < 2; i++) {
            sheet.putIfFree(px + i, y + 1, pz, look.stairs("south"));
        }
    }

    /** Lichterketten: Eine Kette läuft in der Höhe der Laternenpfähle quer über den Eingang, darunter hängen Laternen. */
    private void lights() {
        int pz = sheet.front - 1;
        int from = x - TREE - 2;
        int to = x + TREE + 2;
        sheet.part("Lichterkette", Phase.SCHMUCK);
        for (int px : new int[] {from, to}) {
            sheet.put(px, y + LAMP_HEIGHT, pz, look.fence());
            sheet.put(px, y + LAMP_HEIGHT + 1, pz, "lantern");
        }
        for (int px = from + 1; px < to; px++) {
            sheet.put(px, y + LAMP_HEIGHT, pz, "iron_chain[axis=x]");
            if (Math.floorMod(px - from, 3) == 0) {
                sheet.put(px, y + LAMP_HEIGHT - 1, pz, "lantern[hanging=true]");
            }
        }
    }

    // --------------------------------------------------------------------- Ecken hinten

    private void cartShed() {
        int x1 = sheet.left + 1;
        int z1 = sheet.back + 1;
        Carpentry.shed(sheet, x1, z1, x1 + CORNER - 2, z1 + 4, y, 3);
        sheet.part("Karrenstall", Phase.ROHBAU);
        for (int px = x1 + 1; px < x1 + CORNER - 2; px++) {
            sheet.put(px, y + 1, z1, look.planks());
            sheet.put(px, y + 2, z1, look.planks());
        }
        sheet.part("Karren", Phase.EINRICHTUNG);
        sheet.put(x1 + 1, y + 1, z1 + 1, "hay_block[axis=x]");
        sheet.put(x1 + 1, y + 2, z1 + 1, "hay_block[axis=x]");
        for (int i = 2; i <= 3; i++) {
            sheet.put(x1 + i, y + 1, z1 + 3, look.slab(true));
            sheet.put(x1 + i, y + 1, z1 + 4, look.flap("south", true));
            sheet.put(x1 + i, y + 1, z1 + 2, look.flap("north", true));
        }
        sheet.put(x1 + 2, y + 2, z1 + 3, "barrel[facing=up]");
        sheet.put(x1 + 4, y + 1, z1 + 3, look.fence());
        sheet.store(x1 + 2, y + 2, z1 + 3);
    }

    private void weighHouse() {
        int x2 = sheet.right - 1;
        int x1 = x2 - CORNER + 2;
        int z1 = sheet.back + 1;
        Carpentry.cottage(sheet, x1, z1, x2, z1 + 4, y, 2, 3, true);
        sheet.part("Waage", Phase.EINRICHTUNG);
        sheet.put(x2 - 1, y + 1, z1 + 1, "barrel[facing=up]");
        sheet.put(x1 + 1, y + 1, z1 + 1, "cartography_table");
        sheet.put(x1 + 2, y + 3, z1 + 2, "lantern[hanging=true]");
        sheet.put(x1 + 2, y + 4, z1 + 2, look.beam("x"));
        sheet.workplace(x1 + 1, y + 1, z1 + 1);
    }

    // ---------------------------------------------------------------------------- Hof

    /** Ein gemeinsamer Hof: Linde mit Rundbank, ein Weg hindurch, Wäscheleine, Holzstapel und abgedeckte Beete. */
    static void courtyard(Sheet sheet, int stage) {
        new Plaza(sheet).courtyard();
    }

    private void courtyard() {
        sheet.part("Weg", Phase.ROHBAU);
        for (int px = sheet.left; px <= sheet.right; px++) {
            for (int pz = sheet.back; pz <= sheet.front; pz++) {
                double away = Math.hypot(px - x, pz - z);
                boolean path = Math.abs(px - x) <= 1 && pz > z || away > 1.6 && away < 3.6;
                if (path && sheet.dice("weg", px, pz).chance(0.9)) {
                    sheet.put(px, y, pz, sheet.dice("stein", px, pz).chance(0.55) ? "gravel" : look.stone());
                }
            }
        }
        sheet.part("Rundbank", Phase.ROHBAU);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    sheet.put(x + dx, y + 1, z + dz, dx != 0 && dz != 0 ? look.slab(false) : look.stairs(side(-dx, -dz)));
                }
            }
        }
        sheet.part("Linde", Phase.AUSBAU);
        for (int h = 1; h <= 6; h++) {
            sheet.put(x, y + h, z, "oak_log[axis=y]");
        }
        double[] reach = {2.3, 3.3, 3.2, 2.3, 1.2};
        for (int i = 0; i < reach.length; i++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (Math.hypot(dx, dz) <= reach[i] - sheet.dice("laub", dx, i, dz).next() * 0.5) {
                        sheet.putIfFree(x + dx, y + 4 + i, z + dz, "oak_leaves[persistent=true]");
                    }
                }
            }
        }
        sheet.part("Licht", Phase.SCHMUCK);
        sheet.put(x + 2, y + 3, z, "lantern[hanging=true]");
        sheet.put(x - 2, y + 3, z, "lantern[hanging=true]");
        if (sheet.width() < 11) {
            return;
        }
        washing(sheet.left + 1, sheet.back + 1);
        sheet.part("Holzstapel", Phase.EINRICHTUNG);
        Carpentry.logs(sheet, sheet.right - 3, sheet.right - 1, sheet.back, y, 2);
        bed(sheet.right - 3, sheet.front - 2);
        bed(sheet.left + 1, sheet.front - 2);
    }

    private void washing(int px, int pz) {
        sheet.part("Wäscheleine", Phase.EINRICHTUNG);
        for (int dx : new int[] {0, 4}) {
            sheet.put(px + dx, y + 1, pz, look.fence());
            sheet.put(px + dx, y + 2, pz, look.fence());
        }
        for (int dx = 1; dx < 4; dx++) {
            sheet.put(px + dx, y + 2, pz, look.fence());
            sheet.put(px + dx, y + 3, pz, dx == 2 ? look.cloth() + "_carpet" : "white_carpet");
        }
    }

    /** Im Winter liegt Reisig auf den Beeten. */
    private void bed(int px, int pz) {
        sheet.part("Beet", Phase.EINRICHTUNG);
        for (int dx = 0; dx <= 2; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                sheet.put(px + dx, y, pz + dz, "podzol");
                sheet.put(px + dx, y + 1, pz + dz, dx == 1 ? look.slab(false) : "moss_carpet");
            }
        }
    }
}
