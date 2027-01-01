package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.HashMap;
import java.util.Map;

/** Alles unter und vor dem Haus: Sockel bis zum Gelände, Pfähle, Stufen, Stege, Balkone und der Kamin. */
final class Groundwork {

    private final Habit habit;
    private final Purpose purpose;
    private final Site site;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final Layout layout;
    private final Roofing roofing;
    private final Map<Pos, Integer> graded = new HashMap<>();

    Groundwork(Habit habit, Purpose purpose, Site site, Look look, Dice dice, Grid grid, Layout layout, Roofing roofing) {
        this.habit = habit;
        this.purpose = purpose;
        this.site = site;
        this.look = look;
        this.dice = dice;
        this.grid = grid;
        this.layout = layout;
        this.roofing = roofing;
    }

    /** Liefert die Spalten (y = 0) vor der Tür, in denen das Gelände eine neue Höhe bekommt. */
    Map<Pos, Integer> build() {
        for (Body body : layout.bodies) {
            // Unter dem Haupthaus steht schon der Keller auf dem Boden
            if ((body.hasRooms() || body.isOpen()) && !(body.kind() == Kind.MAIN && layout.has(Kind.CELLAR))) {
                foundation(body);
            }
        }
        for (Layout.Exit exit : layout.exits) {
            if (exit.deck() != null) {
                deck(exit);
            } else {
                stepsDown(layout.bodies.get(exit.body()), exit);
            }
        }
        if (layout.stilts) {
            lampsBelow();
        }
        if (site.curbed()) {
            stepsToStreet();
        } else {
            steps();
        }
        chimney();
        return graded;
    }

    private void foundation(Body body) {
        grid.work(Phase.FUNDAMENT, body.id());
        Area area = body.ground();
        if (layout.stilts) {
            stilts(body);
            return;
        }
        for (int z = area.z1(); z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                int ground = site.height(x, z);
                if (site.water(x, z)) {
                    if (isPile(area, x, z)) {
                        column(x, z, ground, body.floor(), look.post());
                    } else if (area.onEdge(x, z) || (x - area.x1()) % 3 == 0) {
                        // Schwellen auf den Pfählen, dazwischen sieht man die Dielen
                        grid.putIfFree(x, body.floor() - 1, z, look.beam(x == area.x1() || x == area.x2() || z != area.z1() && z != area.z2()
                            ? Side.EAST : Side.SOUTH));
                    }
                    continue;
                }
                // Hohe Grundmauern am Hang gliedern Pfeiler
                boolean pillar = body.floor() - ground > 4 && (z == area.z1() || z == area.z2() ? isPost(x - area.x1(), area.width())
                    : (x == area.x1() || x == area.x2()) && isPost(z - area.z1(), area.depth()));
                for (int y = Math.min(ground, body.floor() - 1); y < body.floor(); y++) {
                    if (area.onEdge(x, z) || body.isOpen()) {
                        grid.putIfFree(x, y, z, pillar ? look.quoin : look.footing(dice, x, y, z));
                    } else {
                        // Unter dem Fußboden bleibt kein dunkler Hohlraum
                        grid.putIfFree(x, y, z, "cobblestone");
                    }
                }
            }
        }
    }

    private static boolean isPile(Area area, int x, int z) {
        return (x == area.x1() || x == area.x2() || (x - area.x1()) % 3 == 0) && (z == area.z1() || z == area.z2() || (z - area.z1()) % 3 == 0);
    }

    /**
     * Pfahlwerk mit viel Luft: starke Pfähle an den Ecken und alle vier bis fünf Blöcke, schräge Streben daneben, sonst
     * nur Zaunpfosten. Unter Laube und Unterstand reichen Zaunpfosten.
     */
    private void stilts(Body body) {
        Area area = body.ground();
        int beam = body.floor() - 1;
        for (int z = area.z1(); z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                boolean pile = isPost(x - area.x1(), area.width()) && isPost(z - area.z1(), area.depth());
                if (pile) {
                    int ground = site.height(x, z);
                    for (int y = Math.max(Grid.BOTTOM, ground); y < beam; y++) {
                        // Über der Wasserlinie sind manche Pfähle vom Moor zerfressen
                        boolean old = y <= ground + 1 && dice.of("pfahl", x, z).chance(0.3);
                        grid.putIfFree(x, y, z, y > ground && body.isOpen() ? look.wood + "_fence" : old ? "muddy_mangrove_roots[axis=y]" : look.post());
                    }
                    grid.putIfFree(x, beam, z, look.post());
                } else if (area.onEdge(x, z)) {
                    grid.putIfFree(x, beam, z, look.beam(z == area.z1() || z == area.z2() ? Side.SOUTH : Side.EAST));
                }
            }
        }
        if (body.isOpen()) {
            return;
        }
        for (Side side : Side.values()) {
            int length = area.length(side);
            for (int u = 1; u < length - 1; u++) {
                for (int back : new int[] {-1, 1}) {
                    if (isPost(u + back, length) && !isPost(u, length)) {
                        // Von außen gesehen läuft u nach rechts
                        Side toPile = back > 0 ? side.turn(-1) : side.turn(1);
                        grid.putIfFree(area.wallX(side, u), beam - 1, area.wallZ(side, u), look.corbel(look.wood, toPile));
                    }
                }
            }
        }
    }

    /** Ecken und dazwischen gleichmäßig verteilt, höchstens fünf Blöcke auseinander. */
    private static boolean isPost(int at, int length) {
        int spans = Math.max(1, (length - 1 + 4) / 5);
        for (int i = 0; i <= spans; i++) {
            if (at == Math.round(i * (length - 1) / (float) spans)) {
                return true;
            }
        }
        return false;
    }

    private void column(int x, int z, int from, int to, String block) {
        for (int y = Math.max(Grid.BOTTOM, from); y < to; y++) {
            grid.putIfFree(x, y, z, block);
        }
    }

    /** Stufen von der Tür oder vom Vordach zur Straße hinunter. */
    private void steps() {
        Body main = layout.main();
        int left = main.ground().x1() + layout.door;
        for (int x = left; x <= left + (layout.wideDoor ? 1 : 0); x++) {
            int y = main.floor();
            for (int z = layout.front() + 1; site.owns(x, z) && site.walkway(x, z) < y; z++, y--) {
                grid.work(Phase.FUNDAMENT, 0);
                boolean wooden = layout.stilts || site.water(x, z);
                grid.put(x, y, z, look.stairs(wooden ? look.wood : look.stone.contains("cobblestone") ? "cobblestone" : look.trimStone, Side.NORTH));
                if (wooden) {
                    // Wangen aus Brettern, Wasser und Boden darunter bleiben frei
                    grid.put(x, y - 1, z, site.height(x, z) < y - 1 ? look.boards : look.footing(dice, x, y - 1, z));
                    continue;
                }
                for (int below = site.height(x, z) + 1; below < y; below++) {
                    grid.put(x, below, z, look.footing(dice, x, below, z));
                }
            }
        }
    }

    /**
     * Von der Tür bis zur Straße, auch durch eine Böschung oder über eine Mulde: höchstens eine Stufe je Feld, und das letzte Feld liegt so hoch
     * wie die Straße. Dazwischen bleibt der Boden, wie er ist, soweit es geht.
     */
    private void stepsToStreet() {
        Body main = layout.main();
        int left = main.ground().x1() + layout.door;
        String stairs = look.stone.contains("cobblestone") ? "cobblestone" : look.trimStone;
        for (int x = left; x <= left + (layout.wideDoor ? 1 : 0); x++) {
            int from = layout.front() + 1;
            int way = site.toStreet(x, from);
            int street = Math.clamp(site.height(x, from + way), main.floor() - way, main.floor());
            int before = main.floor();
            for (int i = 0; i < way; i++) {
                int z = from + i;
                int ground = site.walkway(x, z);
                int level = Math.clamp(ground, Math.max(before - 1, street), Math.min(before, street + way - 1 - i));
                boolean wooden = layout.stilts || site.water(x, z);
                grid.work(Phase.FUNDAMENT, 0);
                if (level < before) {
                    grid.put(x, before, z, look.stairs(wooden ? look.wood : stairs, Side.NORTH));
                }
                if (level != ground) {
                    grid.put(x, level, z, wooden ? look.boards : look.footing(dice, x, level, z));
                }
                if (!site.water(x, z)) {
                    graded.put(new Pos(x, 0, z), level);
                }
                before = level;
            }
        }
    }

    /** Von der Kellertür auf den Boden. */
    private void stepsDown(Body body, Layout.Exit exit) {
        Side side = exit.side();
        grid.work(Phase.FUNDAMENT, body.id());
        for (int step = 1; step <= 4; step++) {
            int x = body.ground().wallX(side, exit.u()) + step * side.dx;
            int z = body.ground().wallZ(side, exit.u()) + step * side.dz;
            int y = body.floor() - step + 1;
            if (site.height(x, z) >= y) {
                return;
            }
            grid.put(x, y, z, look.stairs(look.stone.contains("cobblestone") ? "cobblestone" : look.trimStone, side.opposite()));
            for (int below = site.height(x, z) + 1; below < y; below++) {
                grid.put(x, below, z, look.footing(dice, x, below, z));
            }
        }
    }

    /** Steg am Wasser oder Balkon: Dielen, Geländer mit Laternen, darunter Pfähle oder Knaggen. */
    private void deck(Layout.Exit exit) {
        Area deck = exit.deck();
        Side side = exit.side();
        Area house = layout.main().ground();
        int floor = layout.main().floor(exit.storey());
        boolean balcony = exit.storey() > 0;
        // Vorn am Steg bleibt eine Lücke zum Be- und Entladen
        int gapX = house.wallX(side, exit.u());
        int gapZ = house.wallZ(side, exit.u());
        for (int z = deck.z1(); z <= deck.z2(); z++) {
            for (int x = deck.x1(); x <= deck.x2(); x++) {
                boolean outer = side == Side.NORTH ? z == deck.z1() : side == Side.SOUTH ? z == deck.z2()
                    : side == Side.WEST ? x == deck.x1() : x == deck.x2();
                boolean end = side.wallAlongX() ? x == deck.x1() || x == deck.x2() : z == deck.z1() || z == deck.z2();
                boolean gate = !balcony && outer && !end && (side.wallAlongX() ? Math.abs(x - gapX) : Math.abs(z - gapZ)) <= 1;
                grid.work(balcony ? Phase.ROHBAU : Phase.FUNDAMENT, 0);
                grid.put(x, floor, z, balcony ? look.slab(look.wood, true) : look.boards);
                boolean along = side.wallAlongX() ? (x - deck.x1()) % 3 == 0 || x == deck.x2() : (z - deck.z1()) % 3 == 0 || z == deck.z2();
                if (!balcony && outer && along) {
                    column(x, z, site.height(x, z), floor, look.post());
                } else if (balcony && along && !outer) {
                    grid.putIfFree(x, floor - 1, z, look.corbel(look.wood, side.opposite()));
                }
                grid.work(Phase.AUSBAU, 0);
                if ((outer || end) && !gate) {
                    grid.put(x, floor + 1, z, look.wood + "_fence");
                    if (outer && end || !balcony && outer && gate(side, x, z, gapX, gapZ)) {
                        grid.put(x, floor + 2, z, "lantern");
                    }
                }
            }
        }
    }

    private static boolean gate(Side side, int x, int z, int gapX, int gapZ) {
        return (side.wallAlongX() ? Math.abs(x - gapX) : Math.abs(z - gapZ)) == 2;
    }

    /** Laternen unter dem Pfahlhaus, damit dort nichts entsteht. */
    private void lampsBelow() {
        for (Body body : layout.bodies) {
            if (!body.hasRooms() && !body.isOpen()) {
                continue;
            }
            Area area = body.ground();
            grid.work(Phase.AUSBAU, body.id());
            for (int x = area.x1() + 1; x < area.x2(); x += 5) {
                for (int z = area.z1() + 1; z < area.z2(); z += 5) {
                    int y = grid.isFree(x, body.floor() - 1, z) ? body.floor() - 1 : body.floor() - 2;
                    if (grid.isFree(x, y, z) && site.walkway(x, z) < y) {
                        grid.put(x, y, z, "lantern[hanging=true]");
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------- Kamin

    private void chimney() {
        Layout.Chimney chimney = layout.chimney;
        Body main = layout.main();
        int x = chimney.x();
        int z = chimney.z();
        int ridge = roofing.ridge(main);
        grid.work(Phase.ROHBAU, main.id());
        if (chimney.outside() == null) {
            int top = Math.max(roofing.height(x, z) + 2, Math.min(ridge + 1, roofing.height(x, z) + 5));
            for (int y = main.floor() + 1; y <= roofing.height(x, z); y++) {
                grid.put(x, y, z, look.footing(dice, x, y, z));
            }
            int[] tip = stack(x, z, roofing.height(x, z) + 1, top, main.alongX() ? Side.EAST : Side.SOUTH);
            // Offene Feuerstelle zur Stube hin
            grid.work(Phase.EINRICHTUNG, main.id());
            grid.put(x, main.floor() + 1, z, "furnace[facing=south,lit=true]");
            head(tip[0], top, tip[1]);
            return;
        }
        Side outside = chimney.outside();
        Side along = outside.turn(1);
        // Der Schlot einer Schmiede bleibt bis unter die Traufe breit
        int shoulder = main.floor() + (purpose == Purpose.SCHMIEDE || purpose == Purpose.BAECKEREI ? Math.max(4, main.top() - main.floor()) : 4);
        for (int i = -1; i <= 1; i++) {
            int cx = x + i * along.dx;
            int cz = z + i * along.dz;
            for (int y = Math.min(site.height(cx, cz), main.floor()); y < shoulder; y++) {
                grid.put(cx, y, cz, look.footing(dice, cx, y, cz));
            }
            if (i != 0) {
                grid.put(cx, shoulder, cz, look.stairs(look.chimneyTop, i < 0 ? along : along.opposite()));
            }
        }
        int top = Math.max(ridge + 1, main.top() + 5);
        int[] tip = stack(x, z, shoulder, top, along);
        head(tip[0], top, tip[1]);
        int inX = x - outside.dx;
        int inZ = z - outside.dz;
        for (int i = -1; i <= 1; i++) {
            for (int y = main.floor() + 1; y <= main.floor() + 3; y++) {
                grid.put(inX + i * along.dx, y, inZ + i * along.dz, look.footing(dice, inX + i, y, inZ));
            }
        }
        grid.work(Phase.EINRICHTUNG, main.id());
        grid.put(inX, main.floor() + 1, inZ, "furnace[facing=" + outside.opposite().key() + ",lit=true]");
    }

    /** Der Schlot über dem Dach. Schiefe rücken alle paar Lagen zur Seite und wieder zurück. Liefert die Spitze. */
    private int[] stack(int x, int z, int from, int to, Side along) {
        int shift = 0;
        for (int y = from; y <= to; y++) {
            int next = habit.crooked && to - y < 6 ? (to - y) / 2 % 2 : 0;
            int[] at = {x + shift * along.dx, z + shift * along.dz};
            grid.put(at[0], y, at[1], look.chimney);
            if (next != shift && site.owns(x + next * along.dx, z + next * along.dz)
                && (grid.isFree(x + next * along.dx, y, z + next * along.dz) || next == 0)) {
                shift = next;
                grid.put(x + shift * along.dx, y, z + shift * along.dz, look.chimney);
            }
        }
        return new int[] {x + shift * along.dx, z + shift * along.dz};
    }

    /** Der Kopf des Kamins. y ist der oberste Stein. Ein Feuer sitzt versenkt, man sieht nur den Rauch. */
    private void head(int x, int y, int z) {
        grid.work(Phase.SCHMUCK, 0);
        int kind = dice.of("rauch").next(20);
        if (kind < 9 && isRoomy(x, y, z)) {
            grid.put(x, y, z, "campfire[facing=north,lit=true,signal_fire=false]");
            for (Side side : Side.values()) {
                grid.put(x + side.dx, y, z + side.dz, look.shutter(side));
            }
        } else if (kind < 13 && isRoomy(x, y, z)) {
            // Ausladender Kranz mit einem Topf darauf
            for (Side side : Side.values()) {
                grid.put(x + side.dx, y, z + side.dz, look.chimneyTop + "_slab[type=bottom]");
            }
            grid.put(x, y + 1, z, "flower_pot");
        } else if (kind < 16) {
            grid.put(x, y + 1, z, "flower_pot");
        } else {
            grid.put(x, y + 1, z, look.chimneyTop + "_wall");
            grid.put(x, y + 2, z, look.chimneyTop + "_slab[type=bottom]");
        }
    }

    private boolean isRoomy(int x, int y, int z) {
        for (Side side : Side.values()) {
            if (!site.owns(x + side.dx, z + side.dz) || !grid.isFree(x + side.dx, y, z + side.dz) || roofing.height(x + side.dx, z + side.dz) == y) {
                return false;
            }
        }
        return true;
    }
}
