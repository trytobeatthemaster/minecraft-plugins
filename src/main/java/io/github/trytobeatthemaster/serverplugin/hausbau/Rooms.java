package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import io.github.trytobeatthemaster.serverplugin.hausbau.Room.Role;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Das Innere: Böden, Treppen, Trennwände, Durchgänge und genug Licht, damit nichts Böses entsteht. */
final class Rooms {

    private static final int DARKEST = 5;

    private final Commission order;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final Layout layout;
    private final List<Room> rooms = new ArrayList<>();
    final List<Pos> beds = new ArrayList<>();
    final List<Pos> work = new ArrayList<>();
    final List<Pos> stores = new ArrayList<>();
    /** Pokerraum, null wenn es keinen gibt */
    Den den;

    Rooms(Commission order, Look look, Dice dice, Grid grid, Layout layout) {
        this.order = order;
        this.look = look;
        this.dice = dice;
        this.grid = grid;
        this.layout = layout;
    }

    /** Jede Stelle im Haus, an der man stehen kann: Füße. */
    List<Pos> standing() {
        List<Pos> result = new ArrayList<>();
        for (Room room : rooms) {
            for (int z = room.area.z1() + 1; z < room.area.z2(); z++) {
                for (int x = room.area.x1() + 1; x < room.area.x2(); x++) {
                    if (Blocks.isPassable(grid.get(x, room.floor + 1, z)) && Blocks.isPassable(grid.get(x, room.floor + 2, z))
                        && Blocks.isFlatOnTop(grid.get(x, room.floor, z))) {
                        result.add(new Pos(x, room.floor + 1, z));
                    }
                }
            }
        }
        return result;
    }

    void build() {
        for (Body body : layout.bodies) {
            if (body.hasRooms()) {
                for (int storey = 0; storey < body.storeys(); storey++) {
                    if (body.kind() == Kind.MAIN || body.kind() == Kind.WING) {
                        beams(body, storey);
                    }
                    if (body.kind() != Kind.TOWER) {
                        floor(body, storey);
                    }
                    divide(body, storey);
                }
            }
        }
        BackRoom back = layout.backRoom;
        if (back != null) {
            back.raise(grid, look, dice);
        }
        Body main = layout.main();
        for (int i = 0; i < (layout.wideDoor ? 2 : 1); i++) {
            keep(main.ground().x1() + layout.door + i, main.floor(), main.ground().z2() - 1);
        }
        for (int storey = 0; storey < main.storeys() - 1; storey++) {
            stairs(main.floor(storey));
        }
        for (Body body : layout.bodies) {
            if (body.kind() == Kind.TOWER) {
                spiral(body);
            } else if (body.kind() == Kind.CELLAR) {
                stairs(body.floor());
            }
        }
        for (Body body : layout.bodies) {
            if (body.parent() >= 0 && body.hasRooms() && body.kind() != Kind.CELLAR) {
                for (int storey = 0; storey < Math.min(body.storeys(), main.storeys()); storey++) {
                    passage(body, storey);
                }
            } else if (body.kind() == Kind.ORIEL) {
                oriel(body);
            }
        }
        for (Layout.Exit exit : layout.exits) {
            Body body = layout.bodies.get(exit.body());
            keep(body.ground().wallX(exit.side(), exit.u()) - exit.side().dx, body.floor(exit.storey()),
                body.ground().wallZ(exit.side(), exit.u()) - exit.side().dz);
        }
        if (back != null) {
            openBackRoom(back);
        }
        rooms.forEach(this::closeCorners);
        // Erst die Lampen, solange noch überall Platz ist
        lights();
        Furnisher furnisher = new Furnisher(order, look, dice, grid, layout, main.storeys() == 1);
        rooms.forEach(furnisher::furnish);
        beds.addAll(furnisher.beds);
        work.addAll(furnisher.work);
        stores.addAll(furnisher.stores);
        lights();
        rooms.stream().filter(room -> room.role != Role.TURM && room.role != Role.ANBAU && room.role != Role.KELLER && room.role != Role.HINTERZIMMER).forEach(this::rug);
    }

    // --------------------------------------------------------------------- Rohbau

    private void floor(Body body, int storey) {
        grid.work(storey == 0 ? Phase.FUNDAMENT : Phase.ROHBAU, body.id());
        Area area = body.area(storey);
        for (int z = area.z1(); z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                grid.putIfFree(x, body.floor(storey), z, body.kind() == Kind.CELLAR ? look.footing(dice, x, 0, z) : look.boards);
            }
        }
    }

    /** Legt die Räume eines Geschosses an. Lange Geschosse teilt eine Wand mit Tür in zwei. */
    private void divide(Body body, int storey) {
        Area area = body.area(storey);
        Role role = switch (body.kind()) {
            case MAIN -> storey == 0 ? Role.STUBE : Role.OBEN;
            case CELLAR -> Role.KELLER;
            case ANNEX -> Role.ANBAU;
            case TOWER -> Role.TURM;
            default -> storey == 0 ? Role.FLUEGEL : Role.OBEN;
        };
        BackRoom back = layout.backRoom;
        if (back != null && back.isIn(body, storey)) {
            rooms.add(new Room(grid, body, storey, back.area(), Role.HINTERZIMMER));
            if (back.split()) {
                rooms.add(new Room(grid, body, storey, back.rest(), role));
            }
            return;
        }
        int wall = body.kind() == Kind.MAIN && !order.purpose().isHall() && order.purpose() != Purpose.LAGER ? partition(area, storey) : 0;
        if (wall == 0) {
            rooms.add(new Room(grid, body, storey, area, role));
            return;
        }
        boolean alongX = area.width() >= area.depth();
        Area first = alongX ? new Area(area.x1(), area.z1(), wall, area.z2()) : new Area(area.x1(), area.z1(), area.x2(), wall);
        Area second = alongX ? new Area(wall, area.z1(), area.x2(), area.z2()) : new Area(area.x1(), wall, area.x2(), area.z2());
        Pos door = new Pos(body.ground().x1() + layout.door, 0, body.ground().z2() - 1);
        boolean doorFirst = first.encloses(door.x(), door.z());
        rooms.add(new Room(grid, body, storey, first, storey > 0 || doorFirst ? role : Role.KAMMER));
        rooms.add(new Room(grid, body, storey, second, storey > 0 || !doorFirst ? role : Role.KAMMER));
        partitionWall(area, body, storey, wall, alongX);
    }

    /** Wo die Trennwand steht: x oder z, 0 wenn es keine gibt. Sie weicht Treppe, Türen, Fenstern und Kamin aus. */
    private int partition(Area area, int storey) {
        boolean alongX = area.width() >= area.depth();
        int from = (alongX ? area.x1() : area.z1()) + 4;
        int to = (alongX ? area.x2() : area.z2()) - 4;
        if (to - from < (storey > 0 ? 2 : 4)) {
            return 0;
        }
        Set<Integer> taken = new HashSet<>();
        if (layout.stairs != null) {
            for (int i = -1; i <= Body.STOREY; i++) {
                taken.add(alongX ? layout.stairs.x() + i * layout.stairs.up().dx : layout.stairs.z() + i * layout.stairs.up().dz);
            }
        }
        for (Body other : layout.future) {
            if (other.kind() == Kind.ORIEL && alongX) {
                for (int x = other.ground().x1(); x <= other.ground().x2(); x++) {
                    taken.add(x);
                }
            } else if (other.parent() >= 0 && other.hasRooms() && other.kind() != Kind.CELLAR) {
                int[] at = layout.opening(other);
                taken.add(alongX ? at[0] : at[1]);
            }
        }
        for (Layout.Exit exit : layout.exits) {
            taken.add(alongX ? area.wallX(exit.side(), exit.u()) : area.wallZ(exit.side(), exit.u()));
        }
        if (storey == 0 && alongX) {
            taken.add(area.x1() + layout.door);
            taken.add(area.x1() + layout.door + 1);
        }
        Layout.Chimney chimney = layout.chimney;
        for (int i = -2; i <= 2; i++) {
            taken.add(alongX ? chimney.x() + i : chimney.z() + i);
        }
        int middle = (from + to) / 2;
        for (int off = 0; off <= to - from; off++) {
            int at = middle + (off % 2 == 0 ? off / 2 : -(off + 1) / 2);
            if (at >= from && at <= to && !taken.contains(at) && isSolid(area, storey, at, alongX)) {
                return at;
            }
        }
        return 0;
    }

    /** Stößt die Trennwand auf beiden Seiten an Wand statt an Glas? */
    private boolean isSolid(Area area, int storey, int at, boolean alongX) {
        int floor = layout.main().floor(storey);
        for (int y = floor + 1; y < floor + Body.STOREY; y++) {
            if (!Blocks.isFull(alongX ? grid.get(at, y, area.z1()) : grid.get(area.x1(), y, at))
                || !Blocks.isFull(alongX ? grid.get(at, y, area.z2()) : grid.get(area.x2(), y, at))) {
                return false;
            }
        }
        return true;
    }

    private void partitionWall(Area area, Body body, int storey, int wall, boolean alongX) {
        int floor = body.floor(storey);
        int from = alongX ? area.z1() : area.x1();
        int to = alongX ? area.z2() : area.x2();
        // Die Tür liegt neben der Mitte und nie an der Treppe
        int door = (from + to) / 2;
        for (int off = 0; off < to - from - 2; off++) {
            int at = (from + to) / 2 + (off % 2 == 0 ? off / 2 : -(off + 1) / 2);
            if (at > from && at < to && !isStair(alongX ? wall - 1 : at, alongX ? at : wall - 1) && !isStair(alongX ? wall + 1 : at, alongX ? at : wall + 1)) {
                door = at;
                break;
            }
        }
        for (int i = from + 1; i < to; i++) {
            int x = alongX ? wall : i;
            int z = alongX ? i : wall;
            grid.work(Phase.ROHBAU, body.id());
            for (int y = floor + 1; y < floor + Body.STOREY; y++) {
                grid.put(x, y, z, (i - from) % 3 == 0 && i != door ? look.post() : look.wood + "_planks");
            }
            grid.putIfFree(x, floor + Body.STOREY, z, look.beam(alongX ? Side.EAST : Side.SOUTH));
            if (i == door) {
                grid.work(Phase.AUSBAU, body.id());
                Side facing = alongX ? Side.EAST : Side.SOUTH;
                for (int half = 0; half < 2; half++) {
                    grid.put(x, floor + 1 + half, z, look.wood + "_door[facing=" + facing.key() + ",half=" + (half == 0 ? "lower" : "upper") + ",hinge=left]");
                }
            }
        }
        keep(alongX ? wall - 1 : door, floor, alongX ? door : wall - 1);
        keep(alongX ? wall + 1 : door, floor, alongX ? door : wall + 1);
    }

    private boolean isStair(int x, int z) {
        Layout.Stairs stairs = layout.stairs;
        for (int i = 0; stairs != null && i < Body.STOREY; i++) {
            if (x == stairs.x() + i * stairs.up().dx && z == stairs.z() + i * stairs.up().dz) {
                return true;
            }
        }
        return false;
    }

    private Room roomAt(int x, int floor, int z) {
        return rooms.stream().filter(room -> room.floor == floor && room.area.encloses(x, z)).findFirst().orElseThrow();
    }

    /** Hier kommt man herein oder heraus, der Platz bleibt frei. */
    private void keep(int x, int floor, int z) {
        roomAt(x, floor, z).kept.add(new Pos(x, floor + 1, z));
    }

    /** Vier Stufen vom Geschoss mit diesem Boden ins nächste. */
    private void stairs(int floor) {
        Layout.Stairs stairs = layout.stairs;
        Side up = stairs.up();
        int next = floor + Body.STOREY;
        grid.work(Phase.AUSBAU, 0);
        for (int i = 0; i < Body.STOREY; i++) {
            int x = stairs.x() + i * up.dx;
            int z = stairs.z() + i * up.dz;
            if (i < Body.STOREY - 1) {
                grid.clear(x, next, z);
            }
            grid.put(x, floor + 1 + i, z, look.stairs(look.wood, up));
        }
        keep(stairs.x() - up.dx, floor, stairs.z() - up.dz);
        keep(stairs.x() + Body.STOREY * up.dx, next, stairs.z() + Body.STOREY * up.dz);
    }

    /** Wendeltreppe in 3 x 3 um einen Pfosten, ein Geschoss je Umlauf. Beginnt neben dem Durchgang zum Haupthaus. */
    private void spiral(Body tower) {
        Area area = tower.ground();
        int cx = area.x1() + 2;
        int cz = area.z1() + 2;
        int[] opening = layout.opening(tower);
        int startX = opening[0] + tower.side().dx;
        int startZ = opening[1] + tower.side().dz;
        // Erst an der gemeinsamen Wand entlang, damit der Durchgang neben einem Podest liegt
        List<int[]> ring = List.of(new int[] {-1, -1}, new int[] {0, -1}, new int[] {1, -1}, new int[] {1, 0}, new int[] {1, 1},
            new int[] {0, 1}, new int[] {-1, 1}, new int[] {-1, 0});
        int start = 0;
        while (ring.get(start)[0] != startX - cx || ring.get(start)[1] != startZ - cz) {
            start++;
        }
        int last = tower.floor(tower.storeys() - 1);
        grid.work(Phase.AUSBAU, tower.id());
        for (int y = tower.floor(); y <= last + 1; y++) {
            grid.put(cx, y, cz, (y - tower.floor()) % Body.STOREY == 3 ? "lantern" : look.post());
        }
        grid.put(cx, last + 2, cz, "lantern");
        for (int[] at : ring) {
            grid.putIfFree(cx + at[0], tower.floor(), cz + at[1], look.boards);
        }
        for (int storey = 0; storey < tower.storeys(); storey++) {
            int floor = tower.floor(storey);
            for (int i = 0; i < ring.size(); i++) {
                int[] at = ring.get((start + i) % 8);
                int x = cx + at[0];
                int z = cz + at[1];
                if (i == 0) {
                    grid.put(x, floor, z, look.boards);
                } else if (storey == tower.storeys() - 1) {
                    if (i == 1) {
                        grid.putIfFree(x, floor, z, look.boards);
                    }
                } else if (i % 2 == 0) {
                    grid.put(x, floor + i / 2, z, look.boards);
                } else {
                    int[] next = ring.get((start + i + 1) % 8);
                    Side up = Side.NORTH;
                    for (Side side : Side.values()) {
                        up = side.dx == next[0] - at[0] && side.dz == next[1] - at[1] ? side : up;
                    }
                    grid.put(x, floor + (i + 1) / 2, z, look.stairs(look.wood, up));
                }
            }
        }
    }

    /** Durchgang vom Haupthaus in einen Anbau. */
    private void passage(Body body, int storey) {
        int[] at = layout.opening(body);
        int floor = body.floor(storey);
        int x = at[0];
        int z = at[1];
        for (int y = floor + 1; y <= floor + 2; y++) {
            grid.clear(x, y, z);
        }
        grid.work(Phase.AUSBAU, 0);
        grid.put(x, floor, z, look.boards);
        keep(x - body.side().dx, floor, z - body.side().dz);
        keep(x + body.side().dx, floor, z + body.side().dz);
    }

    /** Tür, Tisch und Plätze. Die Stirnseiten des Tisches bleiben frei. */
    private void openBackRoom(BackRoom back) {
        int floor = back.body().floor();
        if (back.door() != null) {
            back.hangDoor(grid, look);
        }
        if (back.split()) {
            keep(back.door().x() - back.inward().dx, floor, back.door().z() - back.inward().dz);
            keep(back.door().x() + back.inward().dx, floor, back.door().z() + back.inward().dz);
        }
        back.furnish(grid, look);
        back.views().forEach(pos -> keep(pos.x(), floor, pos.z()));
        den = back.den();
    }

    private void oriel(Body body) {
        Area area = body.ground();
        for (int x = area.x1() + 1; x < area.x2(); x++) {
            for (int y = body.floor() + 1; y < body.top(); y++) {
                grid.clear(x, y, area.z1());
            }
        }
    }

    /**
     * Balken quer zum First. Im obersten Geschoss überspannen sie den offenen Dachraum, darunter liegen sie in der
     * Decke, so bleiben sie beim Aufstocken an ihrem Platz.
     */
    private void beams(Body body, int storey) {
        Area area = body.ground();
        int length = body.alongX() ? area.width() : area.depth();
        int beams = Math.max(1, (length - 2) / 4);
        grid.work(Phase.ROHBAU, body.id());
        for (int i = 1; i <= beams; i++) {
            int at = i * (length - 1) / (beams + 1);
            for (int j = 1; j < (body.alongX() ? body.area(storey).depth() : body.area(storey).width()) - 1; j++) {
                int x = body.alongX() ? area.x1() + at : area.x1() + j;
                int z = body.alongX() ? area.z1() + j : area.z1() + at;
                grid.putIfFree(x, body.floor(storey + 1), z, look.beam(body.alongX() ? Side.EAST : Side.SOUTH));
            }
        }
    }

    /** Winkel, in die niemand kommt, werden zugestellt. */
    private void closeCorners(Room room) {
        BitSet reached = room.reached(List.of());
        room.open = reached.cardinality();
        if (room.role == Role.HINTERZIMMER) {
            // Auch vor den Plätzen darf später nichts stehen
            room.reserve(List.of(), layout.backRoom.seats(), List.of());
        }
        for (int z = room.area.z1() + 1; z < room.area.z2(); z++) {
            for (int x = room.area.x1() + 1; x < room.area.x2(); x++) {
                if (room.role != Role.TURM && room.isFloor(x, z) && !room.isReached(reached, x, z)) {
                    grid.work(Phase.EINRICHTUNG, room.body.id());
                    grid.put(x, room.floor + 1, z, "barrel[facing=up]");
                }
            }
        }
    }

    /**
     * Wer auf einem Teppich steht, ist für einen Bewohner einen Hauch zu hoch: An Türen und neben der Kellertreppe stößt er mit dem
     * Kopf an und bleibt hängen. In Häusern mit Hinterzimmer muss der Weg dorthin frei sein, alle anderen stehen schon so.
     */
    private boolean isWayToBackRoom(Room room, int x, int z) {
        if (layout.backRoom == null) {
            return false;
        }
        Stream<Pos> spots = room.kept.stream();
        if (room.floor == layout.main().floor() && layout.has(Kind.CELLAR)) {
            Layout.Stairs stairs = layout.stairs;
            spots = Stream.concat(spots, IntStream.range(0, Body.STOREY)
                .mapToObj(i -> new Pos(stairs.x() + i * stairs.up().dx, 0, stairs.z() + i * stairs.up().dz)));
        }
        return spots.anyMatch(pos -> Math.abs(x - pos.x()) + Math.abs(z - pos.z()) <= 1);
    }

    /** Teppich in der Mitte, soweit dort noch frei ist. In der Kapelle liegt er als Läufer vom Eingang zum Altar. */
    private void rug(Room room) {
        if (order.wealth() < 2 || order.purpose() == Purpose.LAGER || order.purpose() == Purpose.SCHMIEDE) {
            return;
        }
        Area area = room.area;
        int cx = (area.x1() + area.x2()) / 2;
        int cz = (area.z1() + area.z2()) / 2;
        int reach = Math.min(2, (Math.min(area.width(), area.depth()) - 3) / 3);
        boolean aisle = order.purpose() == Purpose.KAPELLE && room.role == Role.STUBE;
        int first = area.x1() + layout.door;
        grid.work(Phase.EINRICHTUNG, room.body.id());
        for (int z = area.z1() + 1; z < area.z2(); z++) {
            for (int x = area.x1() + 1; x < area.x2(); x++) {
                boolean covered = aisle ? x == first || x == first + 1 && layout.wideDoor
                    : Math.abs(x - cx) <= reach && Math.abs(z - cz) <= reach;
                if (covered && room.isFloor(x, z) && !isWayToBackRoom(room, x, z)) {
                    boolean edge = aisle || Math.abs(x - cx) == reach || Math.abs(z - cz) == reach;
                    grid.put(x, room.floor + 1, z, (edge ? look.cloth : "gray") + "_carpet");
                }
            }
        }
    }

    // ----------------------------------------------------------------------- Licht

    /** Hängt Laternen auf, bis nirgends im Haus mehr ein dunkler Fleck ist. */
    private void lights() {
        Set<Pos> hopeless = new HashSet<>();
        Light light = new Light(grid);
        while (true) {
            Pos darkest = null;
            int least = DARKEST;
            for (Pos at : standing()) {
                int level = light.at(at.x(), at.y(), at.z());
                if (level < least && !hopeless.contains(at)) {
                    least = level;
                    darkest = at;
                }
            }
            if (darkest == null) {
                return;
            }
            Pos lamp = hang(darkest);
            if (lamp == null) {
                hopeless.add(darkest);
            } else {
                light.add(lamp.x(), lamp.y(), lamp.z(), Blocks.lightOf(grid.get(lamp.x(), lamp.y(), lamp.z())));
            }
        }
    }

    /** So nah wie möglich an der dunklen Stelle, null wenn nirgends Platz ist. */
    private Pos hang(Pos dark) {
        Room room = rooms.stream().filter(it -> it.floor + 1 == dark.y() && it.area.encloses(dark.x(), dark.z())).findFirst().orElseThrow();
        Pos best = null;
        double nearest = 1e9;
        for (int z = room.area.z1() + 1; z < room.area.z2(); z++) {
            for (int x = room.area.x1() + 1; x < room.area.x2(); x++) {
                int y = room.floor + 3;
                double middle = Math.hypot(x - (room.area.x1() + room.area.x2()) / 2.0, z - (room.area.z1() + room.area.z2()) / 2.0);
                double distance = Math.hypot(x - dark.x(), z - dark.z()) + middle;
                String above = grid.get(x, y + 1, z);
                if (distance < nearest && grid.isFree(x, y, z) && Blocks.isFull(above) && !room.kept.contains(new Pos(x, room.floor + 1, z))) {
                    nearest = distance;
                    best = new Pos(x, y, z);
                }
            }
        }
        grid.work(Phase.EINRICHTUNG, room.body.id());
        if (best != null) {
            grid.put(best.x(), best.y(), best.z(), "lantern[hanging=true]");
            return best;
        }
        // Unter niedrigen Dächern stehen Laternen auf Fässern
        Dice pick = dice.of("licht", dark.x(), dark.z());
        List<Pos> edge = new ArrayList<>();
        for (int z = room.area.z1() + 1; z < room.area.z2(); z++) {
            for (int x = room.area.x1() + 1; x < room.area.x2(); x++) {
                if (room.area.grow(-1).onEdge(x, z) && room.isFloor(x, z)) {
                    edge.add(pick.next(edge.size() + 1), new Pos(x, room.floor + 1, z));
                }
            }
        }
        for (Pos at : edge) {
            if (room.role != Role.TURM && room.role != Role.HINTERZIMMER && room.reserve(List.of(at), List.of(at), List.of())) {
                grid.put(at.x(), at.y(), at.z(), "barrel[facing=up]");
                grid.put(at.x(), at.y() + 1, at.z(), "lantern");
                stores.add(at);
                return new Pos(at.x(), at.y() + 1, at.z());
            }
        }
        // Oder eine Fackel an der Wand, die steht nie im Weg
        for (Pos at : edge) {
            for (Side front : Side.values()) {
                if (Blocks.isFull(grid.get(at.x() - front.dx, at.y() + 1, at.z() - front.dz)) && grid.isFree(at.x(), at.y() + 1, at.z())) {
                    grid.put(at.x(), at.y() + 1, at.z(), "wall_torch[facing=" + front.key() + "]");
                    return new Pos(at.x(), at.y() + 1, at.z());
                }
            }
        }
        return null;
    }
}
