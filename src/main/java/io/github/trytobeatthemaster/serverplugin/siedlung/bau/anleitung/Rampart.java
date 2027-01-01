package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/**
 * Was einen Ort schützt: Wachfeuer, Tore, Wallstücke und Türme. Vorn liegt immer der Ort, hinten das freie Land. Wehrgänge laufen überall
 * {@link #WALK} Blöcke über dem Boden in der mittleren Reihe, so passen Wall, Turm und Tor aneinander.
 */
final class Rampart {

    private static final int WALK = 3;
    /** So viele Blöcke Kopffreiheit hat, wer durch ein Tor geht oder fährt. */
    private static final int HEADROOM = 4;
    private static final int POST_EVERY = 4;
    /** Ab dieser Länge hat ein Stück Wall einen Durchschlupf */
    private static final int POSTERN_FROM = 28;

    private Rampart() {
    }

    private static int base(Sheet sheet, int x, int z) {
        return sheet.wet(x, z) ? -1 : sheet.ground(x, z);
    }

    private static int centerZ(Sheet sheet) {
        return Math.floorDiv(sheet.back + sheet.front, 2);
    }

    // --------------------------------------------------------------------- Wallstück

    /** Erst ein Pfahlzaun hinter einem Erdwall, dann ein Wehrgang dahinter, zuletzt ein Fuß aus Stein. */
    static void wall(Sheet sheet, int stage) {
        int z = centerZ(sheet) - 1;
        curtain(sheet, sheet.left, sheet.right, z, stage);
        int width = sheet.width();
        int postern = width >= POSTERN_FROM ? sheet.left + width * 2 / 3 : Integer.MAX_VALUE;
        if (postern < sheet.right) {
            postern(sheet, postern, z, stage);
        }
        if (stage >= 2) {
            flight(sheet, sheet.left + Math.min(3, width / 4), z + 3);
            if (width >= 20) {
                flight(sheet, postern < sheet.right ? sheet.right - 6 : sheet.right - 8, z + 3);
            }
        }
    }

    /** Höhe des Wehrgangs über dieser Spalte. Er folgt dem Boden, steigt aber nie mehr als einen Block auf einmal. */
    private static int walk(Sheet sheet, int x, int z) {
        int height = Integer.MIN_VALUE;
        for (int dx = -6; dx <= 6; dx++) {
            if (sheet.owns(x + dx, z)) {
                int ground = Math.max(base(sheet, x + dx, z), Math.max(base(sheet, x + dx, z + 1), base(sheet, x + dx, z + 2)));
                height = Math.max(height, ground + WALK - Math.abs(dx));
            }
        }
        return height;
    }

    /** Pfahlreihe bei z, davor der Erdwall, dahinter zwei Reihen Wehrgang. Über Straßen liegt nur ein Balken. */
    private static void curtain(Sheet sheet, int x1, int x2, int z, int stage) {
        Palette look = sheet.look;
        for (int x = x1; x <= x2; x++) {
            if (!sheet.owns(x, z)) {
                continue;
            }
            int walk = walk(sheet, x, z);
            boolean road = sheet.street(x, z) || sheet.street(x, z + 1) || sheet.street(x, z + 2);
            boolean tall = Math.floorMod(x - x1, 2) == 0;
            sheet.part("Palisade", Phase.ROHBAU);
            if (road) {
                // Der Gang hört davor auf, sonst stieße sich jeder Reiter den Kopf
                sheet.put(x, walk - WALK + HEADROOM + 1, z, look.beam("x"));
                continue;
            }
            int ground = base(sheet, x, z);
            for (int y = ground - 1; y <= walk + (tall ? 2 : 1); y++) {
                boolean stone = stage >= 3 && y <= ground + 2;
                sheet.put(x, y, z, stone ? footing(sheet, x, y) : sheet.dice("pfahl", x).chance(0.18) ? look.beam("y") : look.log("y"));
            }
            sheet.pile(x, ground - 2, z, look.stone());
            bank(sheet, x, x1, z - 1, stage);
            if (stage >= 2) {
                gallery(sheet, x, x1, x2, z, walk);
            } else {
                // Innen stützt ein flacher Wall die Pfähle
                sheet.part("Erdwall", Phase.ROHBAU);
                earth(sheet, x, z + 1, 1);
            }
        }
    }

    private static String footing(Sheet sheet, int x, int y) {
        double tone = sheet.dice("fuss", x, y).next();
        return tone > 0.75 ? "andesite" : tone > 0.6 ? sheet.look.ashlar() : sheet.look.stone();
    }

    /** Der Wall vor den Pfählen, mit dem steinernen Fuß kommen Strebepfeiler dazu. */
    private static void bank(Sheet sheet, int x, int x1, int z, int stage) {
        if (!sheet.owns(x, z) || sheet.street(x, z)) {
            return;
        }
        int ground = base(sheet, x, z);
        boolean pier = Math.floorMod(x - x1, 2 * POST_EVERY) == POST_EVERY;
        if (stage >= 3 && pier) {
            sheet.part("Strebepfeiler", Phase.ROHBAU);
            sheet.pile(x, ground + 2, z, sheet.look.stone());
            sheet.put(x, ground + 3, z, sheet.look.stoneStairs("south", false));
        } else if (stage >= 3 && !sheet.wet(x, z)) {
            sheet.part("Strebepfeiler", Phase.ROHBAU);
            sheet.put(x, ground + 1, z, sheet.look.stoneStairs("south", false));
        } else {
            sheet.part("Erdwall", Phase.ROHBAU);
            earth(sheet, x, z, sheet.dice("wall").patch(x, 0, 4) > 0.45 ? 2 : 1);
        }
    }

    private static void earth(Sheet sheet, int x, int z, int high) {
        if (!sheet.owns(x, z) || sheet.wet(x, z)) {
            return;
        }
        int ground = sheet.ground(x, z);
        for (int h = 1; h <= high; h++) {
            sheet.put(x, ground + h, z, sheet.dice("erde", x, z, h).chance(0.35) ? "gravel" : "coarse_dirt");
        }
    }

    /** Zwei Reihen Bohlen auf Stützen, am inneren Rand ein Geländer mit Lücken an den Treppen. */
    private static void gallery(Sheet sheet, int x, int x1, int x2, int z, int walk) {
        Palette look = sheet.look;
        boolean post = Math.floorMod(x - x1, POST_EVERY) == 0 || x == x2;
        sheet.part("Wehrgang", Phase.DACH);
        for (int dz = 1; dz <= 2; dz++) {
            sheet.put(x, walk, z + dz, dz == 2 ? look.beam("x") : look.planks());
            for (int side : new int[] {-1, 1}) {
                if (x + side >= x1 && x + side <= x2 && walk(sheet, x + side, z) > walk) {
                    sheet.put(x, walk + 1, z + dz, look.stairs(side < 0 ? "west" : "east"));
                }
            }
        }
        if (post) {
            sheet.part("Stützen", Phase.ROHBAU);
            sheet.pile(x, walk - 1, z + 2, look.log("y"));
            if (Math.floorMod(x - x1, 3 * POST_EVERY) == POST_EVERY && sheet.at(x, walk + 1, z + 2) == null) {
                sheet.part("Licht", Phase.SCHMUCK);
                sheet.put(x, walk + 1, z + 2, look.fence());
                sheet.put(x, walk + 2, z + 2, "lantern");
            }
        }
    }

    /** Treppe an der Innenseite, quer vor dem Wehrgang. */
    private static void flight(Sheet sheet, int x, int z) {
        Palette look = sheet.look;
        int top = walk(sheet, x + WALK, z - 3);
        if (!sheet.owns(x, z) || !sheet.owns(x + WALK, z)) {
            return;
        }
        sheet.part("Treppe", Phase.AUSBAU);
        int steps = top - base(sheet, x, z);
        for (int i = 0; i < steps; i++) {
            int px = x + WALK - i;
            int y = top - i;
            if (!sheet.owns(px, z) || sheet.street(px, z) || y <= base(sheet, px, z)) {
                return;
            }
            sheet.put(px, y, z, look.stairs("east"));
            sheet.pile(px, y - 1, z, i == 0 ? look.log("y") : look.planks());
        }
    }

    /** Zwei Blöcke breit und drei hoch, immer offen: Niemand soll vor dem eigenen Ort stehen und nicht hineinkommen. */
    private static void postern(Sheet sheet, int x, int z, int stage) {
        Palette look = sheet.look;
        sheet.part("Durchschlupf", Phase.AUSBAU);
        int ground = Math.max(base(sheet, x, z), base(sheet, x + 1, z));
        for (int px = x; px <= x + 1; px++) {
            sheet.level(px, z - 1, px, z + 3, ground);
            for (int dz = -1; dz <= 3; dz++) {
                for (int y = ground - 2; y <= ground + 2; y++) {
                    sheet.clear(px, y, z + dz);
                }
                sheet.put(px, ground, z + dz, sheet.dice("pfad", px, dz).chance(0.5) ? "gravel" : look.stone());
            }
            sheet.put(px, ground + 3, z, look.beam("x"));
        }
        for (int px : new int[] {x - 1, x + 2}) {
            for (int y = ground - 1; y <= ground + 5; y++) {
                sheet.put(px, y, z, stage >= 3 && y <= ground + 2 ? look.ashlar() : look.log("y"));
            }
            sheet.clear(px, ground + 1, z - 1);
            sheet.clear(px, ground + 2, z - 1);
            sheet.put(px, ground + 3, z - 1, "lantern[hanging=true]");
            sheet.put(px, ground + 4, z - 1, look.roofSlab(false));
        }
        for (int px = x; px <= x + 1; px++) {
            sheet.put(px, ground + 4, z - 1, look.roofSlab(false));
        }
    }

    // --------------------------------------------------------------------- Wehrturm

    /** Erst ein Gerüst mit Ausguck, dann ein Turm mit steinernem Fuß, auskragender Stube und Zeltdach. */
    static void tower(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x - 3, z - 3, x + 3, z + 3);
        for (int px = x - 3; px <= x + 3; px++) {
            for (int pz = z - 3; pz <= z + 3; pz++) {
                // Am Ufer steht der Turm auf einem Sockel statt auf Pfählen
                sheet.reclaim(px, pz);
            }
        }
        y = Math.max(y, sheet.wet(x, z) ? 0 : -1);
        int top = y + 7;
        sheet.part("Sockel", Phase.ROHBAU);
        for (int px = x - 3; px <= x + 3; px++) {
            for (int pz = z - 3; pz <= z + 3; pz++) {
                boolean out = Math.max(Math.abs(px - x), Math.abs(pz - z)) == 3;
                sheet.put(px, sheet.wet(px, pz) ? 0 : y, pz, out && !sheet.wet(px, pz) ? sheet.dice("sockel", px, pz).chance(0.5) ? "gravel" : "coarse_dirt"
                    : look.stone());
            }
        }
        sheet.part(stage == 1 ? "Gerüst" : "Turm", Phase.ROHBAU);
        for (int px : new int[] {x - 2, x + 2}) {
            for (int pz : new int[] {z - 2, z + 2}) {
                for (int h = 1; y + h <= top + 3; h++) {
                    sheet.put(px, y + h, pz, stage >= 2 && h <= WALK ? look.ashlar() : look.log("y"));
                }
            }
        }
        floors(sheet, x, y, z, top);
        if (stage == 1) {
            braces(sheet, x, y, z, top);
            canopy(sheet, x, top + 4, z, 3);
        } else {
            walls(sheet, x, y, z, top);
            canopy(sheet, x, top + 4, z, 3);
        }
        sheet.part("Leiter", Phase.AUSBAU);
        for (int h = y + 1; h <= top; h++) {
            sheet.put(x + 1, h, z - 1, "ladder[facing=south]");
            if (sheet.at(x + 1, h, z - 2) == null || sheet.at(x + 1, h, z - 2).contains("fence")) {
                sheet.put(x + 1, h, z - 2, look.planks());
            }
        }
        sheet.part("Licht", Phase.SCHMUCK);
        sheet.put(x, top + 3, z, "lantern[hanging=true]");
        sheet.put(x, top + 4, z, look.beam("x"));
        sheet.snow();
    }

    /** Ein Boden auf Höhe der Wehrgänge nebenan, einer oben. */
    private static void floors(Sheet sheet, int x, int y, int z, int top) {
        Palette look = sheet.look;
        for (int level : new int[] {y + WALK, top}) {
            for (int px = x - 2; px <= x + 2; px++) {
                for (int pz = z - 2; pz <= z + 2; pz++) {
                    boolean corner = Math.abs(px - x) == 2 && Math.abs(pz - z) == 2;
                    if (!corner) {
                        boolean edge = Math.abs(px - x) == 2 || Math.abs(pz - z) == 2;
                        sheet.put(px, level, pz, edge ? look.beam(Math.abs(pz - z) == 2 ? "x" : "z") : look.planks());
                    }
                }
            }
        }
    }

    /** Geländer und Kreuzstreben. Wo ein Wehrgang ankommen kann, ist ein Türchen im Geländer. */
    private static void braces(Sheet sheet, int x, int y, int z, int top) {
        Palette look = sheet.look;
        sheet.part("Streben", Phase.AUSBAU);
        for (int level : new int[] {y + WALK, top}) {
            for (int i = -1; i <= 1; i++) {
                for (int side : new int[] {-2, 2}) {
                    boolean gate = i == 0 && level < top;
                    sheet.put(x + i, level + 1, z + side, gate ? look.wood() + "_fence_gate[facing=south]" : look.fence());
                    sheet.put(x + side, level + 1, z + i, gate ? look.wood() + "_fence_gate[facing=east]" : look.fence());
                }
            }
        }
        for (int side : new int[] {-2, 2}) {
            for (int i : new int[] {-1, 1}) {
                sheet.put(x + i, y + WALK - 1, z + side, look.wood() + "_stairs[facing=" + (i < 0 ? "west" : "east") + ",half=top]");
                sheet.put(x + side, y + WALK - 1, z + i, look.wood() + "_stairs[facing=" + (i < 0 ? "north" : "south") + ",half=top]");
                sheet.put(x + i, top - 1, z + side, look.wood() + "_stairs[facing=" + (i < 0 ? "west" : "east") + ",half=top]");
                sheet.put(x + side, top - 1, z + i, look.wood() + "_stairs[facing=" + (i < 0 ? "north" : "south") + ",half=top]");
            }
        }
    }

    private static void walls(Sheet sheet, int x, int y, int z, int top) {
        Palette look = sheet.look;
        sheet.part("Mauer", Phase.ROHBAU);
        for (int i = -1; i <= 1; i++) {
            for (int side : new int[] {-2, 2}) {
                for (int h = y + 1; h < top; h++) {
                    String block = h < y + WALK ? footing(sheet, x + i * 7, h + side) : h == y + WALK ? null : h == top - 1 ? look.beam("x") : look.fill();
                    boolean passage = i == 0 && (h == y + WALK + 1 || h == y + WALK + 2);
                    if (block != null && !passage) {
                        sheet.put(x + i, h, z + side, block);
                        sheet.put(x + side, h, z + i, h == top - 1 ? look.beam("z") : block);
                    }
                }
            }
        }
        for (int side : new int[] {-2, 2}) {
            sheet.put(x, y + WALK + 1, z + side, look.wood() + "_fence_gate[facing=south]");
            sheet.put(x + side, y + WALK + 1, z, look.wood() + "_fence_gate[facing=east]");
        }
        sheet.clear(x, y + 1, z + 2);
        sheet.clear(x, y + 2, z + 2);
        sheet.put(x, y + 1, z + 2, look.accent() + "_door[facing=north,half=lower,hinge=left]");
        sheet.put(x, y + 2, z + 2, look.accent() + "_door[facing=north,half=upper,hinge=left]");
        sheet.door(x, y + 1, z + 2);
        // Die Stube oben kragt ringsum einen Block aus
        sheet.part("Türmerstube", Phase.AUSBAU);
        for (int px = x - 3; px <= x + 3; px++) {
            for (int pz = z - 3; pz <= z + 3; pz++) {
                int dx = Math.abs(px - x);
                int dz = Math.abs(pz - z);
                if (Math.max(dx, dz) != 3) {
                    continue;
                }
                boolean corner = dx == 3 && dz == 3;
                sheet.put(px, top, pz, corner ? look.log("y") : look.beam(dz == 3 ? "x" : "z"));
                sheet.put(px, top + 1, pz, corner ? look.log("y") : look.planks());
                if (corner) {
                    sheet.put(px, top + 2, pz, look.log("y"));
                    sheet.put(px, top + 3, pz, look.log("y"));
                } else {
                    sheet.put(px, top + 3, pz, look.beam(dz == 3 ? "x" : "z"));
                    if (Math.min(dx, dz) == 2 || Math.min(dx, dz) == 0) {
                        sheet.put(px, top + 2, pz, look.fence());
                    }
                }
                if (!corner && Math.min(dx, dz) < 2) {
                    String up = dz == 3 ? pz < z ? "south" : "north" : px < x ? "east" : "west";
                    sheet.put(px, top - 1, pz, look.wood() + "_stairs[facing=" + up + ",half=top]");
                }
            }
        }
        for (int px : new int[] {x - 2, x + 2}) {
            for (int pz : new int[] {z - 2, z + 2}) {
                for (int h = top + 1; h <= top + 3; h++) {
                    sheet.clear(px, h, pz);
                }
                sheet.put(px, top, pz, look.planks());
            }
        }
    }

    /** Zeltdach über einem Quadrat, es steht einen Block über. */
    private static void canopy(Sheet sheet, int x, int y, int z, int half) {
        Palette look = sheet.look;
        sheet.part("Dach", Phase.DACH);
        int ring = half + (sheet.owns(x + half + 1, z) ? 1 : 0);
        for (int step = 0; ring - step >= 0; step++) {
            int r = ring - step;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    String shape = dx == -r && dz == -r ? "south,half=bottom,shape=outer_left" : dx == r && dz == -r ? "south,half=bottom,shape=outer_right"
                        : dx == -r && dz == r ? "north,half=bottom,shape=outer_right" : dx == r && dz == r ? "north,half=bottom,shape=outer_left"
                        : (dz == -r ? "south" : dz == r ? "north" : dx == -r ? "east" : "west") + ",half=bottom";
                    sheet.put(x + dx, y + step, z + dz, r == 0 ? look.accent() + "_planks" : look.accent() + "_stairs[facing=" + shape + "]");
                }
            }
        }
        sheet.part("Fahne", Phase.SCHMUCK);
        sheet.put(x, y + ring + 1, z, look.cloth() + "_banner[rotation=4]");
    }

    // ---------------------------------------------------------------------- Landtor

    /** Ein Balkentor mit Ausguck und kurzem Wall zu beiden Seiten, dann wird daraus ein Torhaus, zuletzt steht es auf Stein. Zu geht es nie. */
    static void gate(Sheet sheet, int stage) {
        int z = centerZ(sheet);
        int x1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE;
        int road = Integer.MIN_VALUE;
        for (int pz = z - 2; pz <= z + 2; pz++) {
            for (int x = sheet.left; x <= sheet.right; x++) {
                if (sheet.street(x, pz)) {
                    x1 = Math.min(x1, x);
                    x2 = Math.max(x2, x);
                }
            }
        }
        if (x1 > x2) {
            x1 = sheet.middle() - 2;
            x2 = sheet.middle() + 2;
        }
        x1 = Math.max(x1, sheet.left + 3);
        x2 = Math.min(x2, sheet.right - 3);
        for (int x = x1; x <= x2; x++) {
            for (int pz = z - 3; pz <= z + 3; pz++) {
                road = Math.max(road, base(sheet, x, pz));
            }
        }
        int lintel = road + HEADROOM + 1;
        curtain(sheet, sheet.left, x1 - 4, z - 1, stage);
        curtain(sheet, x2 + 4, sheet.right, z - 1, stage);
        if (stage == 1) {
            frame(sheet, x1, x2, z, lintel);
        } else {
            gatehouse(sheet, x1, x2, z, lintel, stage);
        }
        sheet.snow();
    }

    /** Das offene Gerüst des späteren Torhauses: acht Pfosten, darüber ein Ausguck mit Geländer, hinauf geht es über Leitern. */
    private static void frame(Sheet sheet, int x1, int x2, int z, int lintel) {
        Palette look = sheet.look;
        int z1 = z - 2;
        int z2 = z + 2;
        for (int side : new int[] {-1, 1}) {
            int in = side < 0 ? x1 - 1 : x2 + 1;
            int mid = in + side;
            int out = in + 2 * side;
            int ground = base(sheet, mid, z);
            sheet.part("Tor", Phase.ROHBAU);
            for (int x : new int[] {in, out}) {
                for (int pz : new int[] {z1, z2}) {
                    for (int y = ground + 1; y < lintel; y++) {
                        sheet.put(x, y, pz, y == ground + 1 ? look.stone() : look.log("y"));
                    }
                    sheet.pile(x, ground, pz, look.stone());
                }
            }
            // Außen Pfähle zwischen den Pfosten, innen daran die Leiter
            for (int y = ground + 1; y < lintel; y++) {
                sheet.put(mid, y, z1, y == ground + 1 ? look.stone() : look.log("y"));
            }
            sheet.pile(mid, ground, z1, look.stone());
            sheet.part("Leiter", Phase.AUSBAU);
            for (int y = ground + 1; y <= lintel; y++) {
                sheet.put(mid, y, z1 + 1, "ladder[facing=south]");
            }
            sheet.part("Streben", Phase.AUSBAU);
            for (int pz : new int[] {z1, z2}) {
                sheet.put(in - side, lintel - 1, pz, look.wood() + "_stairs[facing=" + (side < 0 ? "west" : "east") + ",half=top]");
            }
            sheet.put(mid, lintel - 1, z2, look.beam("x"));
        }
        sheet.part("Ausguck", Phase.ROHBAU);
        int from = x1 - 3;
        int to = x2 + 3;
        for (int x = from; x <= to; x++) {
            for (int pz = z1; pz <= z2; pz++) {
                boolean endX = x == from || x == to;
                boolean endZ = pz == z1 || pz == z2;
                sheet.putIfFree(x, lintel, pz, endZ ? look.beam("x") : endX ? look.beam("z") : look.planks());
                if (endX && endZ) {
                    sheet.put(x, lintel + 1, pz, look.log("y"));
                    if (pz == z2) {
                        sheet.put(x, lintel + 2, pz, "lantern");
                    }
                } else if (endX || endZ) {
                    sheet.put(x, lintel + 1, pz, pz == z1 && Math.floorMod(x - from, 2) == 0 ? look.log("y") : look.fence());
                }
            }
        }
        sheet.part("Fahne", Phase.SCHMUCK);
        sheet.put(from, lintel + 2, z1, look.cloth() + "_banner[rotation=8]");
        sheet.put(to, lintel + 2, z1, look.cloth() + "_banner[rotation=8]");
        garland(sheet, x1, x2, z2, lintel);
    }

    private static void garland(Sheet sheet, int x1, int x2, int z, int lintel) {
        int middle = Math.floorDiv(x1 + x2, 2);
        sheet.part("Kranz", Phase.SCHMUCK);
        for (int x = middle - 1; x <= middle + 1; x++) {
            sheet.putIfFree(x, lintel - 1, z, x == middle ? "lantern[hanging=true]" : sheet.look.leaves());
        }
    }

    /** Zwei Füße und darüber eine Stube quer über die Straße. Vom Wehrgang geht es in die Füße, von dort eine Leiter hinauf. */
    private static void gatehouse(Sheet sheet, int x1, int x2, int z, int lintel, int stage) {
        Palette look = sheet.look;
        int z1 = z - 2;
        int z2 = z + 2;
        for (int side : new int[] {-1, 1}) {
            int in = side < 0 ? x1 - 1 : x2 + 1;
            int out = in + 2 * side;
            int ground = base(sheet, in + side, z);
            sheet.part("Torfuß", Phase.ROHBAU);
            for (int x = Math.min(in, out); x <= Math.max(in, out); x++) {
                for (int pz = z1; pz <= z2; pz++) {
                    boolean endX = x == in || x == out;
                    boolean endZ = pz == z1 || pz == z2;
                    if (!endX && !endZ) {
                        sheet.put(x, ground, pz, look.stone());
                        sheet.put(x, ground + WALK, pz, look.planks());
                        continue;
                    }
                    for (int y = ground + 1; y < lintel; y++) {
                        boolean stone = y <= ground + (stage >= 3 ? HEADROOM : 1);
                        boolean post = endX && endZ;
                        boolean opening = x == out && pz == z && (y == ground + WALK + 1 || y == ground + WALK + 2);
                        if (!opening) {
                            sheet.put(x, y, pz, stone ? post && stage >= 3 ? look.ashlar() : stage >= 3 ? footing(sheet, x * 3 + pz, y) : look.stone()
                                : post ? look.log("y") : look.fill());
                        }
                    }
                    sheet.pile(x, ground, pz, look.stone());
                }
            }
            // Tür von der Ortsseite, innen die Leiter
            int mid = in + side;
            sheet.put(mid, ground + 1, z2, look.accent() + "_door[facing=north,half=lower,hinge=left]");
            sheet.put(mid, ground + 2, z2, look.accent() + "_door[facing=north,half=upper,hinge=left]");
            sheet.door(mid, ground + 1, z2);
            sheet.part("Leiter", Phase.AUSBAU);
            for (int y = ground + 1; y <= lintel; y++) {
                sheet.put(mid, y, z - 1, "ladder[facing=south]");
            }
        }
        room(sheet, x1 - 3, x2 + 3, z1, z2, lintel);
        if (stage >= 3) {
            // Ein Bogen unter dem Sturz
            sheet.part("Torbogen", Phase.AUSBAU);
            for (int pz = z1; pz <= z2; pz++) {
                sheet.put(x1, lintel - 1, pz, look.stoneStairs("west", true));
                sheet.put(x2, lintel - 1, pz, look.stoneStairs("east", true));
            }
        }
        garland(sheet, x1, x2, z2, lintel);
    }

    private static void room(Sheet sheet, int x1, int x2, int z1, int z2, int floor) {
        Palette look = sheet.look;
        sheet.part("Torstube", Phase.ROHBAU);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean endX = x == x1 || x == x2;
                boolean endZ = z == z1 || z == z2;
                sheet.putIfFree(x, floor, z, endZ ? look.beam("x") : endX ? look.beam("z") : look.planks());
                if (!endX && !endZ) {
                    continue;
                }
                boolean post = endX && endZ || endZ && Math.floorMod(x - x1, 4) == 0;
                boolean window = endZ ? Math.floorMod(x - x1, 4) == 2 : z == (z1 + z2) / 2;
                sheet.put(x, floor + 1, z, post ? look.log("y") : look.fill());
                sheet.put(x, floor + 2, z, post ? look.log("y") : window ? "glass_pane" : look.fill());
                sheet.put(x, floor + 3, z, endX && endZ ? look.log("y") : look.beam(endZ ? "x" : "z"));
            }
        }
        Carpentry.roof(sheet, x1, z1, x2, z2, floor + 4, true);
        Carpentry.verge(sheet, x1, x2, z1, z2, floor + 4);
        sheet.part("Torstube", Phase.EINRICHTUNG);
        int middle = Math.floorDiv(x1 + x2, 2);
        sheet.put(middle, floor + 3, (z1 + z2) / 2, "lantern[hanging=true]");
        sheet.put(middle, floor + 4, (z1 + z2) / 2, look.beam("x"));
        sheet.put(middle - 1, floor + 1, z1 + 1, "barrel[facing=up]");
        sheet.put(middle + 1, floor + 1, z1 + 1, look.stairs("north"));
        sheet.part("Fahne", Phase.SCHMUCK);
        for (int x : new int[] {middle - 3, middle + 3}) {
            sheet.putIfFree(x, floor + 2, z2 + 1, look.cloth() + "_wall_banner[facing=south]");
            sheet.putIfFree(x, floor + 2, z1 - 1, look.cloth() + "_wall_banner[facing=north]");
        }
    }

    // -------------------------------------------------------------------- Wachfeuer

    /** Ein Feuerkorb auf einem Steinsockel, weit zu sehen, daneben Holz und ein Platz zum Sitzen. */
    static void beacon(Sheet sheet, int stage) {
        Palette look = sheet.look;
        int x = sheet.middle();
        int z = centerZ(sheet);
        int y = sheet.settle(x - 2, z - 2, x + 2, z + 2);
        sheet.part("Sockel", Phase.ROHBAU);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int far = Math.abs(dx) + Math.abs(dz);
                if (far < 4) {
                    sheet.put(x + dx, y, z + dz, sheet.dice("platz", dx, dz).chance(0.4) ? "gravel" : look.stone());
                }
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 1) {
                    String up = dz == 0 ? dx < 0 ? "east" : "west" : dz < 0 ? "south" : "north";
                    sheet.put(x + dx, y + 1, z + dz, far == 2 ? look.stone() : look.stoneStairs(up, false));
                }
            }
        }
        sheet.put(x, y + 1, z, look.stone());
        sheet.put(x, y + 2, z, look.ashlar());
        sheet.put(x, y + 3, z, look.ashlar());
        sheet.part("Feuerkorb", Phase.AUSBAU);
        sheet.put(x, y + 4, z, "campfire[facing=north,lit=true,signal_fire=true]");
        sheet.put(x + 1, y + 4, z, look.accent() + "_trapdoor[facing=east,half=bottom,open=true]");
        sheet.put(x - 1, y + 4, z, look.accent() + "_trapdoor[facing=west,half=bottom,open=true]");
        sheet.put(x, y + 4, z + 1, look.accent() + "_trapdoor[facing=south,half=bottom,open=true]");
        sheet.put(x, y + 4, z - 1, look.accent() + "_trapdoor[facing=north,half=bottom,open=true]");
        sheet.part("Holz", Phase.EINRICHTUNG);
        sheet.put(x - 2, y + 1, z, look.log("z"));
        sheet.put(x - 2, y + 1, z + 1, look.log("z"));
        sheet.put(x - 2, y + 2, z, look.log("z"));
        sheet.put(x + 2, y + 1, z + 1, look.stairs("east"));
        sheet.put(x + 2, y + 1, z, look.stairs("east"));
    }
}
