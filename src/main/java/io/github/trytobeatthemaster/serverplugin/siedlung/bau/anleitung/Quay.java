package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Hafen aus Stein: Kaimauer, Kran, Mole und was darauf herumsteht. Der Kai liegt auf Höhe der Straße, einen Block über dem Wasser. */
final class Quay {

    private static final int PILE_EVERY = 4;
    /** So lang muss die Kante zum Wasser sein, damit eine Treppe hineinführt */
    private static final int STEPS_FROM = 7;
    private static final int BASIN = 4;

    private Quay() {
    }

    /** Erst Mauer und rohes Pflaster mit Treppen ins Wasser, dann Poller, Laternen und Waren. Die Mitte bleibt frei. */
    static void wall(Sheet sheet, int stage) {
        wharf(sheet, sheet.left, sheet.back, sheet.right, sheet.front, stage >= 2);
        int width = sheet.width();
        if (sheet.length() >= 6) {
            if (width >= 2 * STEPS_FROM + 4) {
                steps(sheet, sheet.left + width / 4);
                steps(sheet, sheet.right - width / 4);
            } else {
                steps(sheet, sheet.middle());
            }
        }
        sheet.part("Poller", Phase.AUSBAU);
        int edge = sheet.back + 1;
        for (int x = sheet.left + 1; x < sheet.right; x += PILE_EVERY) {
            if (sheet.open(x, sheet.back - 1) && isQuay(sheet, x, sheet.back)) {
                sheet.put(x, 1, sheet.back, sheet.look.log("y"));
            }
        }
        cargo(sheet, sheet.left + 1, edge + 1, 0);
        if (stage < 2) {
            return;
        }
        int lights = Math.max(1, width / 11);
        for (int i = 0; i <= lights; i++) {
            lantern(sheet, sheet.left + 2 + i * (width - 5) / lights, 0, edge);
        }
        if (sheet.length() >= 9) {
            cargo(sheet, sheet.right - 3, edge + 2, 1);
            cargo(sheet, sheet.left + 1, sheet.front - 3, 2);
            bench(sheet, sheet.right - 3, sheet.front - 2);
        }
    }

    private static boolean isQuay(Sheet sheet, int x, int z) {
        return sheet.at(x, 0, z) != null && !sheet.at(x, 0, z).contains("_stairs");
    }

    /**
     * Kaimauer zum offenen Wasser hin und Pflaster darauf, alles auf Höhe der Straße. Was dahinter im Wasser liegt, wird aufgefüllt.
     *
     * @param fine ohne Kies dazwischen
     */
    static void wharf(Sheet sheet, int x1, int z1, int x2, int z2, boolean fine) {
        Palette look = sheet.look;
        for (int z = z1; z <= z2; z++) {
            for (int x = x1; x <= x2; x++) {
                if (!sheet.owns(x, z) || sheet.street(x, z)) {
                    continue;
                }
                sheet.level(x, z, x, z, 0);
                boolean side = x == x1 && sheet.open(x - 1, z) || x == x2 && sheet.open(x + 1, z);
                boolean edge = side || z == z1 && sheet.open(x, z - 1);
                sheet.part("Kaimauer", Phase.ROHBAU);
                if (edge) {
                    boolean pile = Math.floorMod(side ? z2 - z : x - x1, PILE_EVERY) == 1;
                    sheet.put(x, 0, z, pile ? look.log("y") : look.ashlar());
                    sheet.pile(x, -1, z, pile ? look.log("y") : look.stone());
                } else {
                    sheet.reclaim(x, z);
                    sheet.part("Pflaster", Phase.ROHBAU);
                    double tone = sheet.dice("pflaster").patch(x, z, 4) * 0.55 + sheet.dice("stein", x, z).next() * 0.45;
                    boolean band = fine && (Math.floorMod(x - x1, 6) == 5 || z == z1 + 2);
                    sheet.put(x, 0, z, band ? "polished_andesite" : tone > 0.6 ? "andesite" : tone > 0.4 ? look.paving() : fine ? look.ashlar() : "gravel");
                }
            }
        }
    }

    /** Drei breit und zwei tief führt es ins Wasser. So kommt jeder wieder heraus, der hineinfällt. */
    private static void steps(Sheet sheet, int middle) {
        int z = sheet.back;
        for (int x = middle - 1; x <= middle + 1; x++) {
            if (!sheet.wet(x, z) || !sheet.wet(x, z + 1) || !sheet.open(x, z - 1)) {
                return;
            }
        }
        sheet.part("Treppe", Phase.ROHBAU);
        for (int x = middle - 1; x <= middle + 1; x++) {
            sheet.clear(x, 0, z);
            sheet.pile(x, -2, z, sheet.look.stone());
            sheet.put(x, -1, z, wet(sheet.look.ashlarStairs("south")));
            sheet.put(x, 0, z + 1, sheet.look.ashlarStairs("south"));
            sheet.pile(x, -1, z + 1, sheet.look.stone());
        }
    }

    static String wet(String state) {
        return state.substring(0, state.length() - 1) + ",waterlogged=true]";
    }

    /** Steinpfosten mit Laterne. */
    static void lantern(Sheet sheet, int x, int y, int z) {
        if (sheet.at(x, y, z) == null || sheet.at(x, y, z).contains("_stairs") || sheet.at(x, y + 1, z) != null) {
            return;
        }
        sheet.part("Licht", Phase.SCHMUCK);
        sheet.put(x, y + 1, z, sheet.look.wall());
        sheet.put(x, y + 2, z, sheet.look.fence());
        sheet.put(x, y + 3, z, "lantern");
    }

    static void bench(Sheet sheet, int x, int z) {
        sheet.part("Bank", Phase.EINRICHTUNG);
        for (int i = 0; i < 2; i++) {
            sheet.put(x + i, 1, z, sheet.look.stairs("south"));
        }
    }

    /** Waren auf drei mal zwei Blöcken: Fässer, Kisten oder Säcke. Die Fässer sind leer und gehören niemandem. */
    static void cargo(Sheet sheet, int x, int z, int kind) {
        Palette look = sheet.look;
        sheet.part("Waren", Phase.EINRICHTUNG);
        int y = 1;
        switch (Math.floorMod(kind, 3)) {
            case 0 -> {
                sheet.put(x, y, z, "barrel[facing=up]");
                sheet.put(x + 1, y, z, "barrel[facing=up]");
                sheet.put(x, y, z + 1, "barrel[facing=up]");
                sheet.put(x, y + 1, z, "barrel[facing=south]");
                sheet.put(x + 2, y, z + 1, look.slab(false));
            }
            case 1 -> {
                sheet.put(x, y, z, look.planks());
                sheet.put(x, y + 1, z, look.flap("north", false).replace("half=top", "half=bottom"));
                sheet.put(x + 1, y, z, look.accent() + "_planks");
                sheet.put(x + 1, y + 1, z, look.planks());
                sheet.put(x + 2, y, z, "barrel[facing=up]");
                sheet.put(x + 1, y, z + 1, look.slab(false));
            }
            default -> {
                sheet.put(x, y, z, "white_wool");
                sheet.put(x + 1, y, z, "hay_block[axis=x]");
                sheet.put(x, y + 1, z, "brown_carpet");
                sheet.put(x, y, z + 1, "light_gray_wool");
                sheet.put(x + 1, y + 1, z, look.cloth() + "_carpet");
                sheet.put(x + 2, y, z, look.planks());
            }
        }
    }

    // ------------------------------------------------------------------------- Kran

    /**
     * Der Kran steht über einer Ladebucht, in die ein Boot hineinpasst. Erst ein Mast mit Ausleger, dann das Kranhaus mit zwei Treträdern.
     */
    static void crane(Sheet sheet, int stage) {
        int x = sheet.middle();
        int basin = sheet.length() >= 14 ? BASIN : 0;
        wharf(sheet, sheet.left, sheet.back + basin, sheet.right, sheet.front, stage >= 2);
        if (basin > 0) {
            basin(sheet, stage >= 2);
        }
        int foot = sheet.back + basin + 2;
        sheet.part("Mast", Phase.ROHBAU);
        for (int y = 1; y <= 7; y++) {
            sheet.put(x, y, foot, sheet.look.log("y"));
        }
        if (stage == 1) {
            derrick(sheet, x, foot);
        } else {
            craneHouse(sheet, x, foot);
        }
        lantern(sheet, sheet.left, 0, sheet.front - 1);
        lantern(sheet, sheet.right, 0, sheet.front - 1);
        if (sheet.front - foot >= 9) {
            cargo(sheet, sheet.left, sheet.front - 4, 1);
            cargo(sheet, sheet.right - 2, sheet.front - 4, 0);
        }
        sheet.snow();
    }

    /** Die Bucht im Kai, notfalls ausgehoben. */
    private static void basin(Sheet sheet, boolean fine) {
        int z2 = sheet.back + BASIN - 1;
        wharf(sheet, sheet.left, sheet.back, sheet.left, z2, fine);
        wharf(sheet, sheet.right, sheet.back, sheet.right, z2, fine);
        sheet.part("Ladebucht", Phase.ROHBAU);
        for (int z = sheet.back; z <= z2 + 1; z++) {
            for (int x = sheet.left; x <= sheet.right; x++) {
                boolean wall = x == sheet.left || x == sheet.right || z > z2;
                if (wall) {
                    sheet.put(x, 0, z, sheet.look.ashlar());
                    // Auch wo vorher Land war, soll man zur Bucht hin eine Mauer sehen
                    for (int y = -1; y >= -2; y--) {
                        sheet.put(x, y, z, sheet.look.stone());
                    }
                    sheet.pile(x, -3, z, sheet.look.stone());
                } else if (!sheet.wet(x, z)) {
                    sheet.level(x, z, x, z, -3);
                    sheet.put(x, -3, z, "gravel");
                    sheet.put(x, -2, z, "water");
                    sheet.put(x, -1, z, "water");
                }
            }
        }
    }

    private static void derrick(Sheet sheet, int x, int foot) {
        Palette look = sheet.look;
        sheet.part("Ausleger", Phase.AUSBAU);
        for (int i = 1; i <= 4; i++) {
            sheet.put(x, 3 + i, foot - i, look.beam("z"));
            sheet.put(x, 2 + i, foot - i, look.wood() + "_stairs[facing=south,half=top]");
        }
        sheet.put(x, 8, foot, look.slab(false));
        rope(sheet, x, 6, 3, foot - 4);
        for (int i = 1; i <= 2; i++) {
            sheet.put(x, 7, foot + i, look.beam("z"));
        }
        // Gegengewicht und Winde
        rope(sheet, x, 6, 4, foot + 2);
        sheet.put(x, 3, foot + 2, look.stone());
        sheet.put(x - 1, 1, foot, look.stairs("east"));
        sheet.put(x + 1, 1, foot, look.stairs("west"));
        sheet.put(x, 1, foot + 1, look.beam("x"));
        sheet.put(x - 1, 1, foot + 1, look.fence());
        sheet.put(x + 1, 1, foot + 1, look.fence());
    }

    private static void rope(Sheet sheet, int x, int from, int to, int z) {
        for (int y = from; y >= to; y--) {
            sheet.put(x, y, z, "iron_chain[axis=y]");
        }
        sheet.put(x, to - 1, z, "barrel[facing=up]");
    }

    /** Drei breit, fünf tief, dazu links und rechts ein Tretrad. Unten kann man hindurch. */
    private static void craneHouse(Sheet sheet, int x, int foot) {
        Palette look = sheet.look;
        int z1 = foot - 1;
        int z2 = foot + 3;
        sheet.part("Kranhaus", Phase.ROHBAU);
        for (int side : new int[] {-1, 1}) {
            for (int z = z1; z <= z2; z++) {
                boolean post = z == z1 || z == z2;
                for (int y = 1; y <= 8; y++) {
                    boolean beam = y == 4 || y == 8;
                    if (post || y > 3) {
                        sheet.put(x + side, y, z, post ? look.log("y") : beam ? look.beam("z") : y < 8 && y > 4 && z == foot + 1 ? "glass_pane"
                            : look.fill());
                    }
                }
            }
        }
        for (int z : new int[] {z1, z2}) {
            for (int y = 4; y <= 8; y++) {
                sheet.put(x, y, z, y == 4 || y == 8 ? look.beam("x") : look.fill());
            }
        }
        for (int z = z1; z <= z2; z++) {
            sheet.putIfFree(x, 4, z, look.planks());
        }
        wheels(sheet, x, foot + 1);
        sheet.part("Dach", Phase.DACH);
        for (int z = z1 - 1; z <= z2 + 1; z++) {
            for (int side : new int[] {-1, 1}) {
                sheet.put(x + 2 * side, 8, z, look.roof(side < 0 ? "east" : "west"));
                sheet.put(x + side, 9, z, look.roof(side < 0 ? "east" : "west"));
            }
            sheet.put(x, 9, z, look.accent() + "_planks");
            sheet.put(x, 10, z, look.roofSlab(false));
        }
        sheet.part("Ausleger", Phase.AUSBAU);
        for (int i = 1; i <= 4; i++) {
            int z = z1 - i;
            sheet.put(x, 6 + i, z, look.beam("z"));
            sheet.put(x, 5 + i, z, look.wood() + "_stairs[facing=south,half=top]");
        }
        rope(sheet, x, 8, 4, z1 - 4);
        sheet.part("Kranhaus", Phase.SCHMUCK);
        sheet.put(x, 3, foot + 1, "lantern[hanging=true]");
        sheet.put(x, 7, z2 + 1, look.cloth() + "_wall_banner[facing=south]");
    }

    /** Ein Ring aus Bohlen, dazwischen die Speichen. */
    private static void wheels(Sheet sheet, int x, int z) {
        Palette look = sheet.look;
        sheet.part("Tretrad", Phase.AUSBAU);
        for (int side : new int[] {-2, 2}) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    int far = Math.abs(dz) + Math.abs(dy);
                    boolean rim = Math.max(Math.abs(dz), Math.abs(dy)) == 2;
                    if (rim && far < 4 || far < 2) {
                        sheet.put(x + side, 4 + dy, z + dz, far == 0 ? look.log("x") : rim ? look.planks() : look.fence());
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------- Anleger

    /** Ab dieser Breite liegt neben dem Steg ein Schiff. */
    static final int GRAND = 10;
    private static final int PLANKS = 4;

    /** Rechts ein breiter Steg, links daneben das Schiff. Zuletzt bekommt der Steg am Land ein Dach mit Räucherofen. */
    static void pier(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x1 = sheet.right - PLANKS + 1;
        int reach = stage == 1 ? sheet.length() * 3 / 5 : sheet.length();
        sheet.part("Steg", Phase.ROHBAU);
        for (int i = 0; i < reach; i++) {
            int z = sheet.front - i;
            boolean piles = i % 5 == 4 || i == reach - 1;
            for (int x = x1; x <= sheet.right; x++) {
                boolean side = x == x1 || x == sheet.right;
                sheet.level(x, z, x, z, 0);
                sheet.put(x, 0, z, piles ? look.beam("x") : look.planks());
                if (piles && side && sheet.wet(x, z)) {
                    sheet.put(x, 0, z, look.log("y"));
                    sheet.pile(x, -1, z, look.log("y"));
                    sheet.put(x, 1, z, look.log("y"));
                }
            }
        }
        for (int i = 9; i < reach; i += 10) {
            int x = i % 20 == 9 ? x1 : sheet.right;
            sheet.part("Licht", Phase.SCHMUCK);
            if (sheet.at(x, 1, sheet.front - i) != null) {
                sheet.put(x, 2, sheet.front - i, look.fence());
                sheet.put(x, 3, sheet.front - i, "lantern");
            }
        }
        sheet.part("Fischerei", Phase.EINRICHTUNG);
        int last = sheet.front - reach + 2;
        for (int z : new int[] {last, sheet.front - 7}) {
            sheet.putIfFree(sheet.right, 1, z, "barrel[facing=up]");
            sheet.workplace(sheet.right, 1, z);
        }
        sheet.putIfFree(sheet.right, 1, last + 1, look.slab(false));
        if (stage >= 2) {
            int room = sheet.width() - PLANKS;
            int half = room >= 7 ? 3 : 2;
            Ship ship = new Ship(sheet, sheet.left + half, sheet.back + 3, Math.min(23, sheet.length() - 6), half, 0);
            ship.draw(Ship.READY);
            ship.gangway(x1 - 1);
        }
        if (stage >= 3) {
            smokehouse(sheet, x1, sheet.front - 6);
        }
        sheet.snow();
    }

    /** Vier Pfosten und ein Dach über dem Steg, in der Mitte geht man hindurch. */
    private static void smokehouse(Sheet sheet, int x1, int z1) {
        Palette look = sheet.look;
        int x2 = sheet.right;
        int z2 = z1 + 4;
        sheet.part("Räucherhütte", Phase.ROHBAU);
        for (int x : new int[] {x1, x2}) {
            for (int z = z1; z <= z2; z++) {
                boolean post = z == z1 || z == z2;
                sheet.put(x, 1, z, post ? look.log("y") : look.planks());
                sheet.put(x, 2, z, post ? look.log("y") : look.fence());
                sheet.put(x, 3, z, post ? look.log("y") : look.beam("z"));
            }
        }
        sheet.put(x1, 1, z1 + 1, "smoker[facing=east,lit=true]");
        sheet.put(x1, 1, z1 + 2, "barrel[facing=east]");
        sheet.put(x2, 1, z1 + 2, "barrel[facing=west]");
        sheet.workplace(x1, 1, z1 + 1);
        sheet.store(x2, 1, z1 + 2);
        sheet.part("Dach", Phase.DACH);
        for (int z = z1 - 1; z <= z2 + 1; z++) {
            sheet.put(x1, 4, z, look.roof("east"));
            sheet.put(x2, 4, z, look.roof("west"));
            sheet.put(x1 + 1, 5, z, look.roof("east"));
            sheet.put(x2 - 1, 5, z, look.roof("west"));
        }
        for (int z : new int[] {z1, z2}) {
            sheet.put(x1 + 1, 4, z, look.beam("x"));
            sheet.put(x2 - 1, 4, z, look.beam("x"));
        }
        sheet.part("Fischerei", Phase.EINRICHTUNG);
        sheet.put(x1 + 1, 3, z1, "lantern[hanging=true]");
    }

    // ------------------------------------------------------------------------- Mole

    /** Ein Damm aus Bruchstein. Zur offenen See eine Brüstung, innen können Boote anlegen. Am Ende ist er offen, dort geht es weiter. */
    static void mole(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int out = sea(sheet);
        int outer = out < 0 ? sheet.left : sheet.right;
        int inner = out < 0 ? sheet.right : sheet.left;
        for (int z = sheet.back; z <= sheet.front; z++) {
            for (int x = sheet.left; x <= sheet.right; x++) {
                if (!sheet.owns(x, z) || sheet.street(x, z)) {
                    continue;
                }
                boolean land = !sheet.wet(x, z);
                sheet.level(x, z, x, z, 0);
                sheet.part("Damm", Phase.ROHBAU);
                if (x == sheet.left || x == sheet.right) {
                    sheet.pile(x, -1, z, rubble(sheet, x, z));
                } else {
                    sheet.reclaim(x, z);
                }
                if (x == inner) {
                    boolean post = Math.floorMod(sheet.front - z, 6) == 3;
                    sheet.put(x, 0, z, post ? look.log("y") : land ? look.stone() : look.ashlarStairs(out < 0 ? "west" : "east"));
                    if (post && !land) {
                        sheet.pile(x, -1, z, look.log("y"));
                        sheet.put(x, 1, z, look.log("y"));
                    }
                } else if (x == outer) {
                    sheet.put(x, 0, z, rubble(sheet, x, z));
                } else {
                    double tone = sheet.dice("pflaster", x, z).next();
                    sheet.put(x, 0, z, tone > 0.55 ? look.ashlar() : tone > 0.2 ? look.paving() : "andesite");
                }
            }
            if (sheet.wet(outer, z)) {
                breakwater(sheet, outer, z, out);
            }
        }
        for (int z = sheet.front - 5; z > sheet.back; z -= 9) {
            sheet.part("Licht", Phase.SCHMUCK);
            sheet.put(outer, 1, z, look.stone());
            sheet.put(outer, 2, z, look.wall());
            sheet.put(outer, 3, z, "lantern");
        }
    }

    /** Die Seite mit dem tieferen Wasser, -1 links und 1 rechts. */
    private static int sea(Sheet sheet) {
        int deeper = 0;
        for (int z = sheet.back; z <= sheet.front; z++) {
            deeper += sheet.ground(sheet.left - 1, z) - sheet.ground(sheet.right + 1, z);
        }
        return deeper > 0 ? 1 : -1;
    }

    private static String rubble(Sheet sheet, int x, int z) {
        double tone = sheet.dice("bruchstein", x, z).next();
        return tone > 0.7 ? "andesite" : tone > 0.45 && sheet.look.stone().equals("cobblestone") ? "mossy_cobblestone" : sheet.look.stone();
    }

    /** Unregelmäßig aufgetürmte Brocken, an denen sich die Wellen brechen. */
    private static void breakwater(Sheet sheet, int x, int z, int out) {
        double size = sheet.dice("brocken", x, z).next();
        String inland = out < 0 ? "east" : "west";
        sheet.part("Brüstung", Phase.AUSBAU);
        if (size > 0.45) {
            sheet.put(x, 1, z, rubble(sheet, x, z + 100));
            if (size > 0.85) {
                sheet.put(x, 2, z, sheet.look.stoneSlab(false));
            }
        } else {
            sheet.put(x, 1, z, size > 0.2 ? sheet.look.stoneStairs(inland, false) : sheet.look.stoneSlab(false));
        }
    }

    // -------------------------------------------------------------------- Netzplatz

    /** Hier trocknen die Netze. Dazwischen liegt ein Kahn kieloben auf Böcken. */
    static void nets(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int y = sheet.settle(sheet.left, sheet.back, sheet.right, sheet.front);
        sheet.part("Boden", Phase.ROHBAU);
        for (int z = sheet.back; z <= sheet.front; z++) {
            for (int x = sheet.left; x <= sheet.right; x++) {
                double tone = sheet.dice("boden").patch(x, z, 3) * 0.6 + sheet.dice("boden", x, z).next() * 0.4;
                sheet.put(x, y, z, sheet.wet(x, z) ? look.planks() : tone > 0.5 ? "gravel" : "coarse_dirt");
            }
        }
        int x2 = Math.min(sheet.right, sheet.left + 8);
        rack(sheet, sheet.left, x2 - 2, sheet.back + 1, y);
        rail(sheet, sheet.left + 2, x2, sheet.back + 4, y);
        boat(sheet, sheet.left, sheet.left + 3, sheet.front - 1, y);
        sheet.part("Fischerei", Phase.EINRICHTUNG);
        sheet.put(x2, y + 1, sheet.front, "barrel[facing=up]");
        sheet.put(x2 - 1, y + 1, sheet.front, "barrel[facing=up]");
        sheet.put(x2, y + 2, sheet.front, "lantern");
        sheet.put(x2, y + 1, sheet.back, "barrel[facing=up]");
        sheet.put(x2 - 3, y + 1, sheet.front, look.stairs("south"));
        sheet.workplace(x2 - 1, y + 1, sheet.front);
    }

    /** Dünne Pfosten mit einer Stange, darüber hängt das Netz. */
    private static void rack(Sheet sheet, int x1, int x2, int z, int y) {
        Palette look = sheet.look;
        sheet.part("Trockengestell", Phase.ROHBAU);
        for (int x = x1; x <= x2; x++) {
            boolean post = x == x1 || x == x2 || x == (x1 + x2) / 2;
            for (int h = 1; h <= 2 && post; h++) {
                sheet.put(x, y + h, z, look.fence());
            }
            sheet.put(x, y + 3, z, look.beam("x"));
        }
        sheet.part("Netze", Phase.SCHMUCK);
        for (int x = x1; x <= x2; x++) {
            if (sheet.at(x, y + 2, z) != null) {
                continue;
            }
            boolean deep = sheet.dice("netz", x, z).chance(0.7);
            sheet.put(x, y + 2, z, "pale_hanging_moss[tip=" + !deep + "]");
            if (deep) {
                sheet.put(x, y + 1, z, "pale_hanging_moss[tip=true]");
            }
        }
    }

    /** Ein Geländer, über dem Netze und Segeltuch liegen. */
    private static void rail(Sheet sheet, int x1, int x2, int z, int y) {
        String[] cloth = {"light_gray_carpet", "white_carpet", sheet.look.cloth() + "_carpet"};
        sheet.part("Trockengestell", Phase.ROHBAU);
        for (int x = x1; x <= x2; x++) {
            sheet.put(x, y + 1, z, sheet.look.fence());
        }
        sheet.part("Netze", Phase.SCHMUCK);
        for (int x = x1; x <= x2; x++) {
            if (!sheet.dice("tuch", x).chance(0.25)) {
                sheet.put(x, y + 2, z, cloth[sheet.dice("farbe", x / 2).next(cloth.length)]);
            }
        }
    }

    /** Kieloben: Stufen außen, Bohlen als Kiel. */
    private static void boat(Sheet sheet, int x1, int x2, int z, int y) {
        Palette look = sheet.look;
        sheet.part("Kahn", Phase.AUSBAU);
        for (int x = x1; x <= x2; x++) {
            boolean end = x == x1 || x == x2;
            if (end) {
                sheet.put(x, y + 1, z, look.stairs(x == x1 ? "east" : "west"));
            } else {
                sheet.put(x, y + 1, z, look.planks());
                sheet.put(x, y + 1, z - 1, look.stairs("south"));
                sheet.put(x, y + 1, z + 1, look.stairs("north"));
                sheet.put(x, y + 2, z, look.roofSlab(false));
            }
        }
    }
}
