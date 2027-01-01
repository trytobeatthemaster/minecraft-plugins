package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Bays.Bay;
import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import io.github.trytobeatthemaster.serverplugin.hausbau.Look.Wall;
import io.github.trytobeatthemaster.serverplugin.hausbau.Look.Window;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/** Zieht Wände hoch: Ständer in festen Achsen, dazwischen Fenster, Türen und Gefache, oben der Giebel. */
final class Walls {

    private final Commission order;
    private final Site site;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final Layout layout;
    private final Roofing roofing;

    Walls(Commission order, Site site, Look look, Dice dice, Grid grid, Layout layout, Roofing roofing) {
        this.order = order;
        this.site = site;
        this.look = look;
        this.dice = dice;
        this.grid = grid;
        this.layout = layout;
        this.roofing = roofing;
    }

    void build() {
        for (Body body : layout.bodies) {
            if (body.isOpen()) {
                switch (body.kind()) {
                    case PORCH -> porch(body);
                    case VERANDA -> veranda(body);
                    default -> shed(body);
                }
                continue;
            }
            for (int storey = 0; storey < body.storeys(); storey++) {
                // Gemauerte Wände zuerst, dann gehören ihnen die Ecken
                for (boolean stone : new boolean[] {true, false}) {
                    for (Side side : Side.values()) {
                        if ((look.wall(body, storey, side) == Wall.STONE) == stone && !(body.kind() == Kind.ORIEL && side == Side.NORTH)) {
                            storey(body, storey, side);
                        }
                    }
                }
            }
            for (Side side : Side.values()) {
                if (body.kind() != Kind.CELLAR) {
                    gable(body, side);
                }
            }
            if (look.corbels && (body.kind() == Kind.MAIN || body.kind() == Kind.WING)) {
                corbels(body);
            }
            if (body.jetty()) {
                brackets(body.ground(), body.floor(1) - 1, layout.main());
            } else if (body.kind() == Kind.ORIEL) {
                brackets(body.ground().grow(Side.SOUTH, -1), body.floor() - 1, body);
            }
        }
    }

    /** Gehört diese Stelle zum Inneren eines anderen Baukörpers? */
    private boolean isInside(Body own, int x, int y, int z) {
        for (Body other : layout.bodies) {
            if (other != own && !other.isOpen() && other.encloses(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** Steht davor nichts, weder Anbau noch Nachbar noch Erde? */
    private boolean isOpen(Body own, int x, int y, int z, Side side) {
        int outX = x + side.dx;
        int outZ = z + side.dz;
        boolean narrow = side != Side.SOUTH && (site.neighbour(outX, outZ) || site.neighbour(outX + side.dx, outZ + side.dz));
        if (narrow || site.height(outX, outZ) >= y) {
            return false;
        }
        for (Body other : layout.bodies) {
            if (other == own || other.kind() == Kind.DORMER || other.kind() == Kind.GABLE) {
                continue;
            }
            Area area = other.roofed();
            if (other.kind() == Kind.VERANDA && y < roofing.height(other, outX, outZ) || other.kind() == Kind.CELLAR) {
                continue;
            }
            // Unter fremden Dächern wird es dunkel
            if (area.contains(outX, outZ) && y > other.floor() && y <= roofing.height(other, outX, outZ)) {
                return false;
            }
        }
        Layout.Chimney chimney = layout.chimney;
        return chimney.outside() == null || Math.abs(outX - chimney.x()) + Math.abs(outZ - chimney.z()) > (y <= layout.main().floor() + 4 ? 1 : 0);
    }

    // ------------------------------------------------------------------- Geschosse

    private void storey(Body body, int storey, Side side) {
        Area area = body.area(storey);
        int length = area.length(side);
        Bays bays = body.kind() == Kind.ORIEL ? Bays.of(length, dice.of("erker")) : body.jetty() && storey > 0
            && !side.wallAlongX() ? shifted(body, side) : Layout.bays(dice, body, side);
        Wall kind = look.wall(body, storey, side);
        boolean cellar = body.kind() == Kind.CELLAR;
        int base = body.floor(storey);
        int top = storey == body.storeys() - 1 ? body.top() : base + Body.STOREY;
        for (int u = 0; u < length; u++) {
            int x = area.wallX(side, u);
            int z = area.wallZ(side, u);
            boolean corner = u == 0 || u == length - 1;
            for (int y = base; y <= top; y++) {
                if (isInside(body, x, y, z)) {
                    continue;
                }
                grid.work(Phase.ROHBAU, body.id());
                String block;
                if (y == base) {
                    block = storey == 0 && body.kind() != Kind.ORIEL ? layout.stilts ? look.beam(side) : look.footing(dice, x, y, z) : band(kind, side);
                } else if (y == top) {
                    block = band(kind, side);
                } else if (cellar || look.plinth && storey == 0 && y == base + 1 && kind == Wall.STONE) {
                    block = look.footing(dice, x, y, z);
                } else if (kind == Wall.STONE) {
                    block = corner && (y - base) % 2 == 1 ? look.quoin : look.masonry(dice, x, y, z);
                } else if (kind == Wall.LOGS) {
                    // Ständer teilen lange Blockwände
                    block = !corner && length > 7 && bays.isPost(u) ? look.post()
                        : look.beam((y + (side.wallAlongX() ? 0 : 1)) % 2 == 0 || !corner ? side : side.turn(1));
                } else {
                    block = bays.isPost(u) ? look.post() : look.plaster;
                }
                // Ecken und gemeinsame Wände gehören dem, der zuerst baut
                grid.putIfFree(x, y, z, corner && kind != Wall.STONE && (y == top || y == base && storey > 0) ? look.post() : block);
            }
        }
        boolean front = body.kind() == Kind.MAIN && storey == 0 && side == Side.SOUTH;
        Layout.Exit exit = layout.exit(body, storey, side);
        Purpose purpose = order.purpose();
        boolean hatches = purpose == Purpose.LAGER && body.kind() == Kind.MAIN && !body.alongX() && side == Side.SOUTH && storey > 0;
        Bay middle = hatches ? inside(bays).getFirst() : null;
        Bay gate = front && (purpose == Purpose.WERKSTATT || purpose == Purpose.LADEN) ? widest(body, bays, side, base) : null;
        boolean opened = false;
        List<Bay> closed = new ArrayList<>();
        for (Bay bay : bays.fields()) {
            if (front && bay.holds(layout.door)) {
                door(body, bay);
            } else if (exit != null && bay.holds(exit.u())) {
                leaf(area.wallX(side, exit.u()), base + 1, area.wallZ(side, exit.u()), side, true);
            } else if (bay == middle) {
                hatch(area, side, bay, base);
            } else if (bay == gate) {
                if (purpose == Purpose.LADEN) {
                    shopWindow(area, bay, base);
                } else {
                    gate(area, bay, base);
                }
            } else if (!isSecret(body, storey, side, bay) && window(body, storey, side, bays, bay, base, top, false)) {
                opened = true;
                continue;
            } else {
                closed.add(bay);
                continue;
            }
            opened = true;
        }
        if (!opened) {
            // Eine Wand ganz ohne Öffnung sieht aus wie eine Rückwand
            for (Bay bay : inside(bays)) {
                if (!isSecret(body, storey, side, bay) && window(body, storey, side, bays, bay, base, top, true)) {
                    closed.remove(bay);
                    break;
                }
            }
        }
        closed.forEach(bay -> panel(body, storey, side, area, bay, base));
    }

    /** Ins Hinterzimmer schaut niemand hinein: Dort gibt es kein Fenster. */
    private boolean isSecret(Body body, int storey, Side side, Bay bay) {
        BackRoom room = layout.backRoom;
        Area area = body.area(storey);
        return room != null && room.isIn(body, storey) && IntStream.rangeClosed(bay.from(), bay.to())
            .anyMatch(u -> room.area().contains(area.wallX(side, u), area.wallZ(side, u)));
    }

    /** Die Felder von der Mitte der Wand nach außen. */
    private static List<Bay> inside(Bays bays) {
        return bays.fields().stream().sorted(Comparator.comparingInt(bay -> Math.abs(bay.from() + bay.to() - bays.length() + 1))).toList();
    }

    /** Das breiteste freie Feld neben der Haustür, null wenn es dafür zu eng ist. */
    private Bay widest(Body body, Bays bays, Side side, int base) {
        Bay best = null;
        for (Bay bay : inside(bays)) {
            boolean free = !bay.holds(layout.door) && bay.width() > 1;
            for (int u = bay.from(); u <= bay.to(); u++) {
                for (int y = base + 1; y <= base + 3; y++) {
                    free &= isClear(body, side, u, y, body.ground());
                }
            }
            if (free && (best == null || bay.width() > best.width())) {
                best = bay;
            }
        }
        return best;
    }

    /** Ragt das Geschoss vor, bleiben die Ständer der Seitenwand über denen von unten. */
    private Bays shifted(Body body, Side side) {
        Bays below = Layout.bays(dice, body, side);
        int shift = side == Side.EAST ? 1 : 0;
        List<Bay> fields = below.fields().stream().map(bay -> new Bay(bay.from() + shift, bay.to() + shift)).toList();
        return new Bays(below.length() + 1, fields);
    }

    /**
     * Ein Fenster in diesem Feld. Liegt davor ein fremdes Dach, wird es schmaler oder rückt nach oben. Liefert false,
     * wenn das Feld zu bleibt. sure: Es soll auf jeden Fall eines hin.
     */
    private boolean window(Body body, int storey, Side side, Bays bays, Bay bay, int base, int top, boolean sure) {
        Area area = body.area(storey);
        Dice pick = dice.of("fenster", body.id(), side.ordinal(), storey,
            Math.min(bay.from(), bays.length() - 1 - bay.to()));
        boolean street = look.shown.contains(side) || body.kind() == Kind.ORIEL;
        boolean cellar = body.kind() == Kind.CELLAR;
        boolean store = order.purpose() == Purpose.LAGER;
        double share = cellar ? 0.7 : store ? 0.6 : street ? 0.95 : 0.8;
        if (bay.width() == 1 && bays.fields().size() > 1 && body.kind() != Kind.TOWER) {
            share = street ? 0.75 : 0.25;
        }
        boolean wanted = pick.chance(share);
        if (body.kind() != Kind.ORIEL && !sure && !wanted) {
            return false;
        }
        boolean tall = look.window == Window.TALL;
        if (tall && bay.width() == 4) {
            // Zwei schmale mit einem breiten Pfeiler dazwischen
            boolean left = window(body, storey, side, bays, new Bay(bay.from(), bay.from()), base, top, true);
            return window(body, storey, side, bays, new Bay(bay.to(), bay.to()), base, top, true) | left;
        }
        boolean chapel = order.purpose() == Purpose.KAPELLE && !cellar && body.hasRooms();
        int from = bay.width() >= 3 ? bay.from() + 1 : bay.from();
        int to = bay.width() >= 3 ? bay.to() - 1 : bay.to();
        int low = chapel ? base + 1 : top - base > 3 ? base + 2 : base + 1;
        int high = chapel ? top - 1 : Math.min(low + 1, top - 1);
        if (cellar || store && side != Side.SOUTH) {
            low = high;
        } else if (look.window == Window.SMALL && bay.width() > 1 && !street) {
            high = low;
        } else if (tall && !chapel && storey > 0 && body.kind() == Kind.MAIN && order.wealth() > 3) {
            low--;
        }
        Area glass = fit(body, side, area, new Area(from, low, to, high), top - 1);
        if (glass == null) {
            return false;
        }
        Wall kind = look.wall(body, storey, side);
        for (int u = glass.x1(); u <= glass.x2(); u++) {
            for (int y = glass.z1(); y <= glass.z2(); y++) {
                grid.work(Phase.AUSBAU, body.id());
                boolean stained = chapel && y == glass.z2() || order.purpose() == Purpose.RATHAUS && street && storey > 0 && y == glass.z2();
                grid.put(area.wallX(side, u), y, area.wallZ(side, u), stained ? "yellow_stained_glass_pane" : look.pane);
            }
            if (cellar || !isClear(body, side, u, glass.z1() - 1, area)) {
                continue;
            }
            boolean box = glass.z1() == base + 2 && pick.chance(order.style().habit.boxes);
            outside(area, side, u, glass.z1() - 1, box ? order.style().habit.bush : kind == Wall.STONE && tall
                ? look.slab(look.trimStone, true) : look.ledge(side));
        }
        boolean flanked = look.shutters && !cellar && !chapel && bay.width() != 1;
        for (int y = glass.z1(); y <= glass.z2(); y++) {
            flanked &= isClear(body, side, glass.x1() - 1, y, area) && isClear(body, side, glass.x2() + 1, y, area);
        }
        for (int y = glass.z1(); flanked && y <= glass.z2(); y++) {
            outside(area, side, glass.x1() - 1, y, look.shutter(side));
            outside(area, side, glass.x2() + 1, y, look.shutter(side));
        }
        return true;
    }

    /**
     * Das größte Stück Glas nahe am Wunsch, vor dem nichts steht: x zählt entlang der Wand, z ist die Höhe. Null, wenn
     * alles verdeckt ist.
     */
    private Area fit(Body body, Side side, Area area, Area wanted, int highest) {
        Area best = null;
        double bestScore = 0;
        for (int low = wanted.z1(); low <= highest; low++) {
            for (int high = low; high <= Math.min(highest, low + wanted.depth() - 1); high++) {
                for (int from = wanted.x1(); from <= wanted.x2(); from++) {
                    for (int to = from; to <= wanted.x2(); to++) {
                        boolean clear = true;
                        for (int u = from; u <= to && clear; u++) {
                            for (int y = low; y <= high && clear; y++) {
                                clear = isClear(body, side, u, y, area);
                            }
                        }
                        double score = (high - low + 1) * (to - from + 1) - 0.3 * (low - wanted.z1());
                        if (clear && score > bestScore) {
                            bestScore = score;
                            best = new Area(from, low, to, high);
                        }
                    }
                }
            }
        }
        return best;
    }

    /** Liegt draußen freie Luft und drinnen weder ein anderer Baukörper noch der Kamin? */
    private boolean isClear(Body body, Side side, int u, int y, Area area) {
        int x = area.wallX(side, u);
        int z = area.wallZ(side, u);
        int inX = x - side.dx;
        int inZ = z - side.dz;
        Layout.Chimney chimney = layout.chimney;
        boolean hearth = body.kind() == Kind.MAIN && (chimney.outside() == null ? inX == chimney.x() && inZ == chimney.z()
            : chimney.outside() == side && y < layout.main().floor() + 4 && Math.abs(x - chimney.x()) + Math.abs(z - chimney.z()) <= 2);
        return !hearth && isOpen(body, x, y, z, side) && !isInside(body, x, y, z) && (body.kind() == Kind.ORIEL || !isInside(body, inX, y, inZ));
    }

    /** Geschlossenes Feld, manche mit einer Tafel aus Brettern. */
    private void panel(Body body, int storey, Side side, Area area, Bay bay, int base) {
        if (bay.width() < 2 || look.wall(body, storey, side) == Wall.STONE) {
            return;
        }
        for (int u = bay.from(); u <= bay.to(); u++) {
            int x = area.wallX(side, u);
            int z = area.wallZ(side, u);
            if (isOpen(body, x, base + 1, z, side)) {
                outside(area, side, u, base + 1, look.shutter(side));
            }
        }
    }

    /** Schaufenster über das ganze Feld, darunter eine Brüstung. Markise und Auslage stellt {@link Trade} davor. */
    private void shopWindow(Area area, Bay bay, int base) {
        for (int u = bay.from(); u <= bay.to(); u++) {
            grid.work(Phase.AUSBAU, 0);
            grid.put(area.wallX(Side.SOUTH, u), base + 1, area.z2(), look.wood + "_planks");
            grid.put(area.wallX(Side.SOUTH, u), base + 2, area.z2(), look.pane);
        }
    }

    /** Großes Tor der Werkstatt: Flügel aus Brettern in einem Rahmen. */
    private void gate(Area area, Bay bay, int base) {
        for (int u = bay.from(); u <= bay.to(); u++) {
            for (int y = base + 1; y <= base + 3; y++) {
                grid.work(Phase.ROHBAU, 0);
                grid.put(area.wallX(Side.SOUTH, u), y, area.z2(), look.accent + "_planks");
                outside(area, Side.SOUTH, u, y, look.shutter(Side.SOUTH));
            }
        }
    }

    /** Setzt etwas vor die Wand, wenn dort eigener Grund und noch nichts ist. */
    private void outside(Area area, Side side, int u, int y, String block) {
        int x = area.wallX(side, u) + side.dx;
        int z = area.wallZ(side, u) + side.dz;
        boolean indoors = layout.bodies.stream().anyMatch(body -> body.hasRooms() && body.ground().contains(x, z) && y > body.floor() && y <= body.top());
        boolean way = layout.way != null && layout.way.contains(x, z) && y <= site.height(x, z) + 2;
        if (!indoors && !way && site.owns(x, z) && site.height(x, z) < y) {
            grid.work(Phase.AUSBAU, 0);
            grid.putIfFree(x, y, z, block);
        }
    }

    private void door(Body body, Bay bay) {
        Area area = body.ground();
        int base = body.floor();
        int z = area.z2();
        for (int i = 0; i < (layout.wideDoor ? 2 : 1); i++) {
            int x = area.x1() + layout.door + i;
            grid.work(Phase.AUSBAU, body.id());
            leaf(x, base + 1, z, Side.SOUTH, i == 0);
        }
        if (layout.has(Kind.PORCH) || layout.has(Kind.VERANDA)) {
            return;
        }
        int left = layout.door - 1;
        int right = layout.door + (layout.wideDoor ? 2 : 1);
        if (order.style().habit.frame && !layout.stilts) {
            frame(area, left, right, base);
            return;
        }
        // Kleines Vordach mit Laternen
        int hook = body.jetty() ? base + 3 : base + 2;
        if (!body.jetty()) {
            for (int u = left; u <= right; u++) {
                outside(area, Side.SOUTH, u, base + 3, look.stairs(look.tiling == Look.Tiling.STRIPED ? "dark_oak" : look.roof, Side.NORTH));
            }
        }
        outside(area, Side.SOUTH, left, hook, "lantern[hanging=true]");
        if (layout.wideDoor || body.jetty()) {
            outside(area, Side.SOUTH, right, hook, "lantern[hanging=true]");
        }
    }

    /** Zwei Stempel und ein Sturz vor der Tür, wie am Eingang eines Stollens. */
    private void frame(Area area, int left, int right, int base) {
        int z = area.z2() + 1;
        for (int u : new int[] {left, right}) {
            int x = area.x1() + u;
            for (int y = site.height(x, z) + 1; y <= base + 2; y++) {
                outside(area, Side.SOUTH, u, y, look.post());
            }
        }
        for (int u = left - 1; u <= right + 1; u++) {
            outside(area, Side.SOUTH, u, base + 3, look.beam(Side.SOUTH));
        }
        outside(area, Side.SOUTH, left - 1, base + 2, "lantern[hanging=true]");
        outside(area, Side.SOUTH, right + 1, base + 2, "lantern[hanging=true]");
    }

    /** Eine Tür, outer zeigt nach draußen. */
    private void leaf(int x, int y, int z, Side outer, boolean left) {
        grid.work(Phase.AUSBAU, 0);
        for (int half = 0; half < 2; half++) {
            grid.put(x, y + half, z, look.accent + "_door[facing=" + outer.opposite().key() + ",half="
                + (half == 0 ? "lower" : "upper") + ",hinge=" + (left ? "left" : "right") + "]");
        }
    }

    /** Ladeluke: zwei Flügel, immer zu. */
    private void hatch(Area area, Side side, Bay bay, int base) {
        for (int u = bay.from(); u <= bay.to(); u++) {
            for (int y = base + 1; y <= base + 3; y++) {
                outside(area, side, u, y, look.shutter(side));
            }
        }
    }

    /** Balkenlage zwischen den Geschossen, bei Mauerwerk ein Gesims. */
    private String band(Wall kind, Side side) {
        return kind == Wall.STONE ? look.quoin : look.beam(side);
    }

    /** Knaggen tragen die Traufe. */
    private void corbels(Body body) {
        Area area = body.roofed();
        for (Side side : Side.values()) {
            if (body.isGable(side) || body.side() == side.opposite()) {
                continue;
            }
            int length = area.length(side);
            for (int u = 1; u < length - 1; u += 2) {
                int x = area.wallX(side, u);
                int z = area.wallZ(side, u);
                if (isOpen(body, x, body.top() - 1, z, side) && roofing.rules(body, x + side.dx, z + side.dz)
                    && !Blocks.name(grid.get(x, body.top() - 1, z)).endsWith("_pane")) {
                    outside(area, side, u, body.top() - 1, look.corbel(look.wood, side.opposite()));
                }
            }
        }
    }

    // --------------------------------------------------------------------- Giebel

    /** Füllt die Wand vom obersten Balken bis unter das Dach. */
    private void gable(Body body, Side side) {
        if (body.side() != null && side == body.side().opposite()) {
            return;
        }
        Area area = body.roofed();
        int length = area.length(side);
        Bays bays = Bays.of(length, dice.of("giebel", body.id(), side.ordinal()));
        boolean dormer = body.kind() == Kind.DORMER;
        for (int u = 0; u < length; u++) {
            int x = area.wallX(side, u);
            int z = area.wallZ(side, u);
            int top = roofing.height(body, x, z) - 1;
            int from = body.top() + 1;
            if (body.storeys() == 0) {
                // Wächst aus dem Dach des Haupthauses
                from = Math.min(from, roofing.height(layout.main(), x, z));
            }
            for (int y = from; y <= top; y++) {
                int level = y - body.top() - 1;
                if (isInside(body, x, y, z) || !roofing.rules(body, x, z) && y >= roofing.height(x, z)) {
                    continue;
                }
                boolean edge = u == 0 || u == length - 1;
                boolean middle = Math.abs(2 * u - length + 1) <= 1;
                boolean opening = middle && (dormer ? y >= body.top() - 1 && y <= body.top() : level < 2 && length >= 5)
                    && side == (body.isGable(side) ? side : null) && isOpen(body, x, y, z, side);
                grid.work(opening ? Phase.AUSBAU : Phase.ROHBAU, body.id());
                boolean stone = look.wall(body, Math.max(0, body.storeys() - 1), side) == Wall.STONE && body.kind() != Kind.DORMER;
                String block = opening ? look.pane : stone ? level >= 0 && edge ? look.quoin : look.masonry(dice, x, y, z) : level >= 0 && level % 3 == 2 && !dormer ? look.beam(side)
                    : edge || bays.isPost(u) && !dormer ? look.post() : look.gable;
                grid.put(x, y, z, block);
            }
        }
    }

    // ----------------------------------------------------------- Vordach und Knaggen

    private void porch(Body body) {
        Area area = body.ground();
        int base = body.floor();
        grid.work(Phase.ROHBAU, body.id());
        boards(area, base);
        for (int x : new int[] {area.x1(), area.x2()}) {
            for (int z = area.z1() + 1; z <= area.z2(); z++) {
                grid.put(x, body.top(), z, look.beam(Side.EAST));
            }
            for (int y = base + 1; y < body.top(); y++) {
                grid.put(x, y, area.z2(), look.column());
            }
            for (int z = area.z1() + 1; z < area.z2(); z++) {
                grid.put(x, base + 1, z, look.wood + "_fence");
                grid.put(x, base + 2, z, "lantern");
            }
        }
        for (int x = area.x1() + 1; x < area.x2(); x++) {
            grid.put(x, body.top(), area.z2(), look.beam(Side.SOUTH));
            for (int y = body.top() + 1; y < roofing.height(body, x, area.z2()); y++) {
                grid.put(x, y, area.z2(), look.gable);
            }
        }
    }

    private void boards(Area area, int y) {
        for (int z = area.z1() + 1; z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                grid.put(x, y, z, look.boards);
            }
        }
    }

    /** Offener Unterstand an einer Hauswand: gepflasterter Boden, Pfosten, Balken. Eingerichtet wird er in {@link Trade}. */
    private void shed(Body body) {
        Area area = body.ground();
        Side side = body.side();
        int length = area.length(side);
        grid.work(Phase.ROHBAU, body.id());
        for (int u = 0; u < length; u++) {
            for (int out = 0; out < 3; out++) {
                int x = area.wallX(side, u) - out * side.dx;
                int z = area.wallZ(side, u) - out * side.dz;
                boolean edge = u == 0 || u == length - 1;
                grid.put(x, body.floor(), z, layout.stilts ? look.boards : look.footing(dice, x, 0, z));
                if (out == 0 || edge) {
                    grid.put(x, body.top(), z, look.beam(out == 0 ? side : side.turn(1)));
                }
                if (out == 0 && (edge || length > 6 && u == length / 2)) {
                    for (int y = body.floor() + 1; y < body.top(); y++) {
                        grid.put(x, y, z, look.post());
                    }
                }
            }
        }
    }

    /** Laube vor dem ganzen Haus: Dielen, Pfosten, Geländer, davor führt die Treppe hinauf. */
    private void veranda(Body body) {
        Area area = body.ground();
        int base = body.floor();
        int door = area.x1() + layout.door;
        int last = door + (layout.wideDoor ? 1 : 0);
        grid.work(Phase.ROHBAU, body.id());
        boards(area, base);
        for (int x = area.x1(); x <= area.x2(); x++) {
            grid.put(x, body.top(), area.z2(), look.beam(Side.SOUTH));
            boolean post = x == area.x1() || x == area.x2() || x == door - 1 || x == last + 1
                || Math.floorMod(x - door, 4) == 3 && Math.abs(x - door) > 2 && x < area.x2() - 1 && x > area.x1() + 1;
            if (post) {
                for (int y = base + 1; y < body.top(); y++) {
                    grid.put(x, y, area.z2(), look.post());
                }
            } else if (x < door || x > last) {
                grid.put(x, base + 1, area.z2(), look.wood + "_fence");
            }
        }
        for (int x : new int[] {area.x1(), area.x2()}) {
            for (int z = area.z1() + 1; z < area.z2(); z++) {
                grid.put(x, base + 1, z, look.wood + "_fence");
                grid.put(x, body.top(), z, look.beam(Side.EAST));
            }
        }
        grid.work(Phase.AUSBAU, body.id());
        for (int x : new int[] {door - 2, last + 2}) {
            if (x > area.x1() && x < area.x2() && Blocks.name(grid.get(x, base + 1, area.z2())).endsWith("_fence")) {
                grid.put(x, base + 2, area.z2(), "lantern");
            }
        }
    }

    /** Knaggen an der Wand unter einem vorspringenden Geschoss, an den Ständern. */
    private void brackets(Area below, int y, Body body) {
        Bays bays = body.kind() == Kind.ORIEL ? Bays.of(below.width(), dice.of("erker")) : Layout.bays(dice, body, Side.SOUTH);
        for (int u = 0; u < below.width(); u++) {
            if (bays.isPost(u)) {
                outside(below, Side.SOUTH, u, y, look.corbel(look.wood, Side.NORTH));
            }
        }
    }
}
