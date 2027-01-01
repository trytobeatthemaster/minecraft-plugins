package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Das Hinterzimmer mit dem Pokertisch: ein Flügel abseits der Straße oder der hintere Teil des Kellers. Steht schon im Entwurf
 * fest, damit es auf jeder Ausbaustufe an derselben Stelle liegt. Gerechnet wird wie überall mit der Straße im Süden.
 *
 * @param area   mit den Wänden
 * @param door   Tür zum übrigen Haus. Null, wenn der ganze Keller der Raum ist und die Treppe hineinführt
 * @param inward von der Tür in den Raum hinein
 * @param split  Die Wand mit der Tür gehört nicht schon zum Haus, sie wird extra gezogen
 * @param table  Tischplatte, zwei Blöcke
 * @param seats  je zwei an beiden Längsseiten, reihum. Dort liegt der Boden eine halbe Stufe tiefer, das sieht aus wie Sitzen
 * @param views  freie Plätze an den Stirnseiten, zum Zuschauen
 */
record BackRoom(Body body, Area area, Pos door, Side inward, boolean split, List<Pos> table, List<Pos> seats, List<Pos> views) {

    /** Größer muss der Raum nicht sein, der Rest bleibt lieber Vorrat. */
    private static final int WIDE = 5;
    private static final int LONG = 6;

    // ---------------------------------------------------------------------- Lage

    /** Im Erdgeschoss eines Flügels, der zu keiner Straße zeigt. Null, wenn keiner passt. */
    static BackRoom inWing(Layout layout, List<Body> bodies, Side corner) {
        List<BackRoom> found = new ArrayList<>();
        for (Body wing : bodies) {
            if (wing.kind() == Kind.WING && wing.side() != Side.SOUTH && wing.side() != corner) {
                int[] at = layout.opening(wing);
                add(found, fit(wing, wing.ground(), new Pos(at[0], wing.floor() + 1, at[1]), wing.side(), false, List.of(), Set.of()));
            }
        }
        return best(found);
    }

    /** Hinten im Keller hinter einer eigenen Wand, notfalls der ganze Keller. Null, wenn es keinen gibt oder er zu eng ist. */
    static BackRoom inCellar(Layout layout) {
        Body cellar = layout.future.stream().filter(body -> body.kind() == Kind.CELLAR).findFirst().orElse(null);
        if (cellar == null) {
            return null;
        }
        Area house = cellar.ground();
        int y = cellar.floor() + 1;
        Layout.Stairs stairs = layout.stairs;
        Side up = stairs.up();
        Pos foot = new Pos(stairs.x() - up.dx, y, stairs.z() - up.dz);
        List<Pos> landings = new ArrayList<>(List.of(foot));
        for (Layout.Exit exit : layout.exits) {
            if (exit.body() == cellar.id()) {
                landings.add(new Pos(house.wallX(exit.side(), exit.u()) - exit.side().dx, y, house.wallZ(exit.side(), exit.u()) - exit.side().dz));
            }
        }
        List<BackRoom> found = new ArrayList<>();
        // Unter der dritten Stufe steht die Wand quer, sonst neben der Treppe oder vor dem Antritt
        for (Side inward : Side.values()) {
            int off = inward == up ? 3 : inward == up.opposite() ? 1 : 2;
            int x = foot.x() + off * inward.dx;
            int z = foot.z() + off * inward.dz;
            Area rear = switch (inward) {
                case NORTH -> new Area(house.x1(), house.z1(), house.x2(), z);
                case SOUTH -> new Area(house.x1(), z, house.x2(), house.z2());
                case WEST -> new Area(house.x1(), house.z1(), x, house.z2());
                case EAST -> new Area(x, house.z1(), house.x2(), house.z2());
            };
            if (Math.min(rear.width(), rear.depth()) < 5 || landings.stream().anyMatch(pos -> rear.contains(pos.x(), pos.z()))) {
                continue;
            }
            // Die Tür liegt in der Ecke, die vom Antritt am weitesten weg ist
            int length = rear.length(inward);
            Pos door = Stream.of(1, length - 2)
                .map(u -> new Pos(rear.wallX(inward.opposite(), u), y, rear.wallZ(inward.opposite(), u)))
                .max(Comparator.comparingInt(pos -> Math.abs(pos.x() - foot.x()) + Math.abs(pos.z() - foot.z()))).orElseThrow();
            add(found, fit(cellar, rear, door, inward, true, List.of(), Set.of()));
        }
        if (found.isEmpty()) {
            Set<Pos> steps = new HashSet<>();
            for (int i = 0; i < Body.STOREY; i++) {
                steps.add(new Pos(stairs.x() + i * up.dx, y, stairs.z() + i * up.dz));
            }
            add(found, fit(cellar, house, null, null, false, landings, steps));
        }
        return best(found);
    }

    private static void add(List<BackRoom> found, BackRoom room) {
        if (room != null) {
            found.add(room);
        }
    }

    private static BackRoom best(List<BackRoom> found) {
        return found.stream().max(Comparator.comparingInt(BackRoom::comfort)).orElse(null);
    }

    /** Unter gleich guten ist der kleinste der gemütlichste. */
    private int comfort() {
        int width = area.width() - 2;
        int depth = area.depth() - 2;
        return 1000 * (Math.min(Math.min(width, depth), WIDE) + Math.min(Math.max(width, depth), LONG) + views.size()) - width * depth;
    }

    // ------------------------------------------------------------- Tisch und Plätze

    /** Sucht den besten Platz für den Tisch. Alles andere im Raum bleibt von den Eingängen aus erreichbar. Null, wenn es zu eng ist. */
    private static BackRoom fit(Body body, Area area, Pos door, Side inward, boolean split, List<Pos> landings, Set<Pos> blocked) {
        List<Pos> entries = door == null ? landings : List.of(new Pos(door.x() + inward.dx, door.y(), door.z() + inward.dz));
        BackRoom best = null;
        double bestScore = -1e9;
        for (Side along : List.of(Side.EAST, Side.SOUTH)) {
            Side across = along.turn(1);
            for (int z = area.z1() + 1; z < area.z2(); z++) {
                for (int x = area.x1() + 1; x < area.x2(); x++) {
                    int y = body.floor() + 1;
                    List<Pos> table = List.of(new Pos(x, y, z), new Pos(x + along.dx, y, z + along.dz));
                    List<Pos> seats = List.of(beside(table.getFirst(), across), beside(table.getLast(), across),
                        beside(table.getLast(), across.opposite()), beside(table.getFirst(), across.opposite()));
                    Set<Pos> taken = new HashSet<>(blocked);
                    taken.addAll(table);
                    taken.addAll(seats);
                    if (!seats.stream().allMatch(seat -> area.encloses(seat.x(), seat.z())) || taken.size() < blocked.size() + 6
                        || entries.stream().anyMatch(taken::contains)) {
                        continue;
                    }
                    Set<Pos> reached = reached(area, entries.getFirst(), taken);
                    if (reached.size() != (area.width() - 2) * (area.depth() - 2) - taken.size() || !seats.stream().allMatch(seat -> isNear(seat, reached))) {
                        continue;
                    }
                    List<Pos> views = Stream.of(beside(table.getFirst(), along.opposite()), beside(table.getLast(), along)).filter(reached::contains).toList();
                    if (views.isEmpty()) {
                        continue;
                    }
                    double score = 4 * views.size() - Math.abs(2 * x + along.dx - area.x1() - area.x2()) - Math.abs(2 * z + along.dz - area.z1() - area.z2())
                        + (along.dx == 0 == area.depth() > area.width() ? 0.5 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        List<Pos> floor = seats.stream().map(seat -> new Pos(seat.x(), seat.y() - 1, seat.z())).toList();
                        best = new BackRoom(body, area, door, inward, split, table, floor, views);
                    }
                }
            }
        }
        return best;
    }

    private static Pos beside(Pos pos, Side side) {
        return new Pos(pos.x() + side.dx, pos.y(), pos.z() + side.dz);
    }

    private static boolean isNear(Pos seat, Set<Pos> reached) {
        return Stream.of(Side.values()).anyMatch(side -> reached.contains(beside(seat, side)));
    }

    private static Set<Pos> reached(Area area, Pos start, Set<Pos> taken) {
        Set<Pos> reached = new HashSet<>(Set.of(start));
        ArrayDeque<Pos> open = new ArrayDeque<>(reached);
        while (!open.isEmpty()) {
            Pos at = open.poll();
            for (Side side : Side.values()) {
                Pos next = beside(at, side);
                if (area.encloses(next.x(), next.z()) && !taken.contains(next) && reached.add(next)) {
                    open.add(next);
                }
            }
        }
        return reached;
    }

    // ----------------------------------------------------------------------- Bauen

    /** Ist das der Raum für dieses Geschoss? */
    boolean isIn(Body other, int storey) {
        return storey == 0 && other.id() == body.id();
    }

    /** Der Teil des Kellers vor der Wand. */
    Area rest() {
        Area house = body.ground();
        return switch (inward) {
            case NORTH -> new Area(house.x1(), area.z2(), house.x2(), house.z2());
            case SOUTH -> new Area(house.x1(), house.z1(), house.x2(), area.z1());
            case WEST -> new Area(area.x2(), house.z1(), house.x2(), house.z2());
            case EAST -> new Area(house.x1(), house.z1(), area.x1(), house.z2());
        };
    }

    /** Boden aus Dielen, im Keller die Wand zum Vorrat, sie sieht aus wie die Kellermauern. */
    void raise(Grid grid, Look look, Dice dice) {
        grid.work(Phase.FUNDAMENT, body.id());
        for (int z = area.z1(); z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                if (area.encloses(x, z)) {
                    grid.put(x, body.floor(), z, look.boards);
                } else if (split && body.ground().encloses(x, z)) {
                    for (int y = body.floor() + 1; y < body.floor() + Body.STOREY; y++) {
                        grid.put(x, y, z, look.footing(dice, x, y, z));
                    }
                }
            }
        }
        Side across = lengthwise().turn(1);
        // Ein Balken für die Lampe, falls darüber der Dachraum offen ist
        Pos lamp = lamp();
        for (int i = -Grid.TOP; i <= Grid.TOP; i++) {
            int x = lamp.x() + i * across.dx;
            int z = lamp.z() + i * across.dz;
            if (area.encloses(x, z)) {
                grid.putIfFree(x, body.floor() + Body.STOREY, z, look.beam(across.turn(1)));
            }
        }
    }

    /** Eine schlichte Tür wie zu einer Abstellkammer. */
    void hangDoor(Grid grid, Look look) {
        grid.work(Phase.AUSBAU, body.id());
        for (int half = 0; half < 2; half++) {
            grid.put(door.x(), door.y() + half, door.z(), look.wood + "_door[facing=" + inward.key() + ",half=" + (half == 0 ? "lower" : "upper") + ",hinge=left]");
        }
    }

    /** Niedriger Tisch, tiefere Plätze und eine Lampe über der Tischmitte. */
    void furnish(Grid grid, Look look) {
        grid.work(Phase.FUNDAMENT, body.id());
        seats.forEach(seat -> grid.put(seat.x(), seat.y(), seat.z(), look.slab(look.wood, false)));
        grid.work(Phase.EINRICHTUNG, body.id());
        // Dunkler als die Plätze, sonst verschwimmt alles
        String top = look.accent.equals(look.wood) ? "dark_oak" : look.accent;
        table.forEach(pos -> grid.put(pos.x(), pos.y(), pos.z(), look.slab(top, false)));
        Pos lamp = lamp();
        grid.put(lamp.x(), lamp.y(), lamp.z(), "lantern[hanging=true]");
    }

    private Side lengthwise() {
        return table.getFirst().x() == table.getLast().x() ? Side.SOUTH : Side.EAST;
    }

    private Pos lamp() {
        return new Pos(table.getFirst().x(), body.floor() + Body.STOREY - 1, table.getFirst().z());
    }

    Den den() {
        return new Den(new Pos(area.x1() + 1, body.floor() + 1, area.z1() + 1), new Pos(area.x2() - 1, body.floor() + Body.STOREY - 1, area.z2() - 1), table, seats);
    }
}
