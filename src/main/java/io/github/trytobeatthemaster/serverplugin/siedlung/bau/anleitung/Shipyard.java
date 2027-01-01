package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Die große Werft: eine Halle über der Helling, unter ihr wächst mit jeder Stufe ein Schiff. Die Bahn läuft nach hinten ins Wasser. */
final class Shipyard {

    /** Kleinere Plätze bekommen die alte, kleine Werft */
    static final int SIZE = 18;
    private static final int HALL = 11;
    private static final int DEEP = 12;
    private static final int WALL = 6;

    private final Sheet sheet;
    private final Palette look;
    /** 1, wenn das Wasser rechts näher ist, sonst -1. Dort liegt die Helling */
    private final int wetter;
    private final int slip;
    private final int hallBack;
    private final int hallFront;
    private final int y;

    private Shipyard(Sheet sheet) {
        this.sheet = sheet;
        look = sheet.look;
        int wet = 0;
        for (int z = sheet.back; z <= sheet.back + sheet.length() * 2 / 3; z++) {
            for (int i = 0; i < 6; i++) {
                wet += (sheet.wet(sheet.right - i, z) ? 1 : 0) - (sheet.wet(sheet.left + i, z) ? 1 : 0);
            }
        }
        wetter = wet >= 0 ? 1 : -1;
        slip = wetter > 0 ? sheet.right - HALL / 2 - 1 : sheet.left + HALL / 2 + 1;
        hallFront = sheet.front - 1;
        hallBack = hallFront - DEEP + 1;
        y = Math.max(0, sheet.settle(sheet.left, hallBack, sheet.right, sheet.front));
    }

    static void draw(Sheet sheet, int stage) {
        new Shipyard(sheet).draw(stage);
    }

    private void draw(int stage) {
        yard();
        hall();
        slipway(stage);
        // Der Bug zeigt zum Wasser, die hinterste Reihe steht noch in der Halle
        Ship ship = new Ship(sheet, slip, hallBack + 1, DEEP - 2, 3, y + 2);
        ship.draw(Math.min(stage, Ship.PLANKED));
        props();
        workshop();
        if (stage >= 2) {
            winch();
            timber();
        }
        if (stage >= 3) {
            dock();
        }
        if (stage >= 4) {
            Harbour.beacon(sheet, wetter > 0 ? sheet.left + 1 : sheet.right - 1, sheet.back + 1);
        }
        sheet.snow();
    }

    private void yard() {
        sheet.part("Boden", Phase.ROHBAU);
        for (int z = hallBack - 1; z <= sheet.front; z++) {
            for (int x = sheet.left; x <= sheet.right; x++) {
                if (sheet.wet(x, z)) {
                    sheet.reclaim(x, z);
                    sheet.put(x, 0, z, look.stone());
                }
                double tone = sheet.dice("hof").patch(x, z, 4) * 0.6 + sheet.dice("hof", x, z).next() * 0.4;
                sheet.level(x, z, x, z, y);
                sheet.put(x, y, z, tone > 0.55 ? "gravel" : tone > 0.3 ? "coarse_dirt" : look.planks());
            }
        }
    }

    /** Vorn und hinten offen, die Seiten nur oben verbrettert. Der First läuft zum Wasser. */
    private void hall() {
        int x1 = slip - HALL / 2;
        int x2 = slip + HALL / 2;
        sheet.part("Werfthalle", Phase.ROHBAU);
        for (int x : new int[] {x1, x2}) {
            for (int z = hallBack; z <= hallFront; z++) {
                boolean post = Math.floorMod(hallFront - z, 4) == 0 || z == hallBack;
                for (int h = post ? 1 : 3; h <= WALL; h++) {
                    sheet.put(x, y + h, z, post ? look.log("y") : h == 3 || h == WALL ? look.beam("z") : look.planks());
                }
                if (post) {
                    sheet.pile(x, y, z, look.log("y"));
                }
            }
        }
        for (int z = hallBack; z <= hallFront; z++) {
            boolean truss = Math.floorMod(hallFront - z, 4) == 0 || z == hallBack;
            boolean gable = z == hallBack || z == hallFront;
            sheet.part("Dachstuhl", Phase.ROHBAU);
            for (int x = x1 + 1; truss && x < x2; x++) {
                sheet.put(x, y + WALL, z, look.beam("x"));
            }
            for (int h = 1; gable && h <= HALL / 2; h++) {
                for (int x = x1 + h; x <= x2 - h; x++) {
                    sheet.put(x, y + WALL + h, z, x == slip ? look.log("y") : Math.abs(x - slip) % 2 == 0 ? look.planks() : look.fill());
                }
            }
        }
        sheet.part("Dach", Phase.DACH);
        for (int z = hallBack - 1; z <= hallFront + 1; z++) {
            for (int row = 0; row <= HALL / 2 + 1; row++) {
                int dx = HALL / 2 + 1 - row;
                if (dx == 0) {
                    sheet.put(slip, y + WALL + row, z, look.accent() + "_planks");
                    sheet.put(slip, y + WALL + row + 1, z, look.roofSlab(false));
                } else {
                    boolean verge = z < hallBack || z > hallFront;
                    sheet.put(slip - dx, y + WALL + row, z, verge ? look.stairs("east") : look.roof("east"));
                    sheet.put(slip + dx, y + WALL + row, z, verge ? look.stairs("west") : look.roof("west"));
                }
            }
        }
        sheet.part("Licht", Phase.SCHMUCK);
        for (int z : new int[] {hallBack, hallFront}) {
            sheet.put(slip - 2, y + WALL - 1, z, "lantern[hanging=true]");
            sheet.put(slip + 2, y + WALL - 1, z, "lantern[hanging=true]");
        }
    }

    /** Zwei Balkenbahnen. Erst nur unter dem Schiff, mit der zweiten Stufe bis ins Wasser. */
    private void slipway(int stage) {
        sheet.part("Helling", Phase.ROHBAU);
        for (int z = hallBack; z <= hallFront - 1; z++) {
            for (int dx : new int[] {-2, 0, 2}) {
                sheet.put(slip + dx, y, z, look.beam("z"));
            }
        }
        if (stage < 2) {
            return;
        }
        int run = hallBack - sheet.back;
        for (int i = 1; i <= run; i++) {
            int z = hallBack - i;
            int height = Math.max(-3, y - (i * (y + 3) + run / 2) / run);
            for (int dx = -3; dx <= 3; dx++) {
                int x = slip + dx;
                if (!sheet.owns(x, z)) {
                    continue;
                }
                boolean wall = Math.abs(dx) == 3;
                sheet.clear(x, y, z);
                boolean rail = Math.abs(dx) == 2 || dx == 0;
                if (!sheet.wet(x, z)) {
                    sheet.level(x, z, x, z, wall ? Math.max(0, Math.min(sheet.ground(x, z), y)) : height);
                }
                sheet.put(x, height, z, rail ? look.beam("z") : wall ? look.stone() : sheet.wet(x, z) ? look.planks() : "gravel");
                sheet.pile(x, height - 1, z, wall || i % 3 == 0 ? look.stone() : look.planks());
                for (int h = height + 1; h <= Math.max(wall ? 0 : -1, height); h++) {
                    sheet.put(x, h, z, wall ? h == 0 ? look.ashlar() : look.stone() : "water");
                }
                if (wall && height >= 0) {
                    sheet.put(x, height + 1, z, look.stoneSlab(false));
                }
            }
        }
    }

    /** Pallhölzer, damit der Rumpf nicht schwebt. */
    private void props() {
        sheet.part("Pallhölzer", Phase.ROHBAU);
        for (int z = hallBack + 2; z < hallFront; z += 3) {
            sheet.putIfFree(slip, y + 1, z, look.log("z"));
        }
        for (int z = hallBack + 4; z < hallFront - 1; z += 3) {
            for (int dx : new int[] {-4, 4}) {
                sheet.put(slip + dx, y + 1, z, look.fence());
                sheet.put(slip + dx, y + 2, z, look.slab(false));
            }
        }
    }

    /** Neben der Halle ein Anbau mit Werkbank und Lager. */
    private void workshop() {
        int near = slip - wetter * (HALL / 2 + 1);
        int far = wetter > 0 ? sheet.left + 1 : sheet.right - 1;
        int x1 = Math.min(near, far);
        int x2 = Math.max(near, far);
        if (x2 - x1 < 3) {
            return;
        }
        int z1 = hallFront - 6;
        sheet.part("Anbau", Phase.ROHBAU);
        for (int z = z1; z <= hallFront; z++) {
            for (int x = x1; x <= x2; x++) {
                sheet.put(x, y, z, look.planks());
                boolean corner = x == far && (z == z1 || z == hallFront);
                if (corner) {
                    for (int h = 1; h <= 3; h++) {
                        sheet.put(x, y + h, z, look.log("y"));
                    }
                } else if (x == far || z == z1) {
                    sheet.put(x, y + 1, z, look.stone());
                    sheet.put(x, y + 2, z, Math.floorMod(x + z, 3) == 0 ? "glass_pane" : look.fill());
                    sheet.put(x, y + 3, z, look.beam(x == far ? "z" : "x"));
                } else if (z == hallFront) {
                    sheet.put(x, y + 3, z, look.beam("x"));
                }
            }
        }
        sheet.part("Dach", Phase.DACH);
        int wide = x2 - x1;
        for (int z = z1 - 1; z <= hallFront + 1; z++) {
            for (int i = -1; i <= wide; i++) {
                // Jede Stufe steigt einen halben Block, bis an die Wand der Halle
                sheet.putIfFree(far + wetter * i, y + 4 + Math.floorDiv(i, 2), z, look.roofSlab(i % 2 != 0));
            }
        }
        sheet.part("Werkzeug", Phase.EINRICHTUNG);
        int inner = far + wetter;
        sheet.put(inner, y + 1, z1 + 1, "crafting_table");
        sheet.put(inner + wetter, y + 1, z1 + 1, "fletching_table");
        sheet.put(inner, y + 1, z1 + 3, "barrel[facing=up]");
        sheet.put(inner, y + 1, z1 + 4, "barrel[facing=up]");
        sheet.put(inner, y + 2, z1 + 3, "lantern");
        sheet.workplace(inner, y + 1, z1 + 1);
        sheet.store(inner, y + 1, z1 + 4);
    }

    private void winch() {
        sheet.part("Winde", Phase.AUSBAU);
        int z = hallFront;
        for (int dx : new int[] {-1, 1}) {
            sheet.put(slip + dx, y + 1, z, look.log("y"));
            sheet.put(slip + dx, y + 2, z, look.log("y"));
        }
        sheet.put(slip, y + 1, z, look.beam("x"));
        sheet.put(slip, y + 2, z, look.beam("x"));
    }

    /** Krummholz und Planken auf der trockenen Seite. */
    private void timber() {
        int x1 = wetter > 0 ? sheet.left : sheet.right - 4;
        int z = hallBack - 1;
        sheet.part("Holzlager", Phase.EINRICHTUNG);
        Carpentry.logs(sheet, x1, x1 + 4, z, y, 2);
        sheet.put(x1 + 1, y + 1, z + 3, look.slab(false));
        sheet.put(x1 + 2, y + 1, z + 3, look.slab(false));
        sheet.put(x1 + 3, y + 1, z + 3, look.slab(false));
    }

    /** Ein Steg neben der Helling, am Ende ein kleiner Kran. */
    private void dock() {
        int x1 = slip - wetter * 4;
        sheet.part("Dock", Phase.ROHBAU);
        for (int z = sheet.back; z < hallBack - 1; z++) {
            for (int i = 0; i < 2; i++) {
                int x = x1 - wetter * i;
                boolean pole = Math.floorMod(z - sheet.back, 4) == 0 && i == 1;
                if (sheet.wet(x, z) || sheet.ground(x, z) <= 0) {
                    sheet.level(x, z, x, z, 0);
                    sheet.put(x, 0, z, look.planks());
                    if (pole) {
                        sheet.put(x, 0, z, look.log("y"));
                        sheet.pile(x, -1, z, look.log("y"));
                    }
                }
            }
        }
        int z = sheet.back + 2;
        int foot = Math.max(0, sheet.wet(x1, z) ? 0 : sheet.ground(x1, z));
        sheet.part("Kran", Phase.AUSBAU);
        for (int h = 1; h <= 6; h++) {
            sheet.put(x1, foot + h, z, look.log("y"));
        }
        for (int i = 1; i <= 3; i++) {
            sheet.put(x1 + wetter * i, foot + 6, z, look.beam("x"));
        }
        sheet.put(x1 + wetter, foot + 5, z, look.wood() + "_stairs[facing=" + (wetter > 0 ? "west" : "east") + ",half=top]");
        sheet.put(x1 + wetter * 3, foot + 5, z, "iron_chain[axis=y]");
        sheet.put(x1 + wetter * 3, foot + 4, z, "iron_chain[axis=y]");
        sheet.put(x1 + wetter * 3, foot + 3, z, look.log("x"));
        sheet.part("Dock", Phase.EINRICHTUNG);
        sheet.putIfFree(x1 - wetter, 1, sheet.back + 4, "barrel[facing=up]");
    }
}
