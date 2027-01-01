package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.Spot;
import io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.Use;
import io.github.trytobeatthemaster.serverplugin.hausbau.Room.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Stellt die Möbel aus dem {@link Program} so auf, dass alles erreichbar bleibt und kein Fenster zugestellt wird. */
final class Furnisher {

    /** So viele Plätze werden für ein Möbel höchstens ganz durchgerechnet. */
    private static final int TRIES = 24;

    /** Eine mögliche Aufstellung: Ecke links hinten und wohin die Vorderseite zeigt. */
    private record Stand(int x, int z, Side front, double score) {

        Pos at(Spot spot, int floor) {
            Side right = front.turn(1);
            return new Pos(x + spot.along() * right.dx + spot.out() * front.dx, floor + 1, z + spot.along() * right.dz + spot.out() * front.dz);
        }
    }

    private final Commission order;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final Layout layout;
    private final boolean onlyFloor;
    final List<Pos> beds = new ArrayList<>();
    final List<Pos> work = new ArrayList<>();
    final List<Pos> stores = new ArrayList<>();

    /** onlyFloor: Es gibt kein Obergeschoss, also muss unten auch geschlafen werden. */
    Furnisher(Commission order, Look look, Dice dice, Grid grid, Layout layout, boolean onlyFloor) {
        this.order = order;
        this.look = look;
        this.dice = dice;
        this.grid = grid;
        this.layout = layout;
        this.onlyFloor = onlyFloor;
    }

    void furnish(Room room) {
        if (room.role == Role.TURM) {
            return;
        }
        Dice pick = dice.of("möbel", room.body.id(), room.storey, room.area.x1(), room.area.z1());
        if (order.purpose() == Purpose.KAPELLE && room.role == Role.STUBE) {
            chapel(room);
        }
        // In der Stube nur, wenn es keinen Flügel dafür gibt
        boolean sleep = onlyFloor && (room.role != Role.STUBE || !layout.hasSpareWing());
        Program.of(order.purpose(), room, order.wealth(), sleep).forEach(piece -> place(room, piece, pick));
        // Voll wirkt ein Raum, wenn etwa zwei Fünftel des Bodens belegt sind
        double wanted = 0.5 + 0.03 * order.wealth();
        List<Furniture> fillers = Program.fillers(order.purpose(), room, order.wealth());
        for (int i = 0; i < 8 && !fillers.isEmpty() && 1 - room.open / (double) room.size() < wanted - 0.12; i++) {
            place(room, fillers.get(i % fillers.size()), pick);
        }
        if (work.isEmpty() && room.role == Role.STUBE) {
            place(room, Furniture.wall(order.purpose().isHall() ? "*lectern[facing={f}]" : "*crafting_table"), pick);
        }
    }

    private void place(Room room, Furniture piece, Dice pick) {
        List<Stand> stands = new ArrayList<>();
        Area area = room.area;
        for (int z = area.z1() + 1; z < area.z2(); z++) {
            for (int x = area.x1() + 1; x < area.x2(); x++) {
                for (Side front : Side.values()) {
                    if (piece.wall() && area.encloses(x - front.dx, z - front.dz)) {
                        continue;
                    }
                    double score = score(room, piece, new Stand(x, z, front, 0));
                    if (score > 0) {
                        stands.add(new Stand(x, z, front, score + pick.next()));
                    }
                }
            }
        }
        stands.sort(Comparator.comparingDouble(Stand::score).reversed());
        for (Stand stand : stands.subList(0, Math.min(TRIES, stands.size()))) {
            if (put(room, piece, stand)) {
                return;
            }
        }
    }

    /** 0: passt dort nicht. Wandmöbel rücken gern zusammen, freie Möbel stehen gern in der Mitte. */
    private double score(Room room, Furniture piece, Stand stand) {
        double score = 1;
        for (Spot spot : piece.spots()) {
            Pos at = stand.at(spot, room.floor);
            if (!room.area.encloses(at.x(), at.z()) || !room.isFloor(at.x(), at.z())) {
                return 0;
            }
            for (int i = 2; i < spot.blocks().size(); i++) {
                // Hängende Lampen gehen vor
                if (!grid.isFree(at.x(), at.y() + i, at.z())) {
                    return 0;
                }
            }
            if (piece.wall() && spot.out() == 0) {
                Side front = stand.front();
                String behind = grid.get(at.x() - front.dx, at.y() + 1, at.z() - front.dz);
                if (spot.isTall() && !Blocks.isFull(behind)) {
                    return 0;
                }
                for (Side side : List.of(front.turn(1), front.turn(-1))) {
                    score += Blocks.isFull(grid.get(at.x() + side.dx, at.y(), at.z() + side.dz)) ? 0.35 : 0;
                }
            } else if (!piece.wall()) {
                score += 1 - (Math.abs(2 * at.x() - room.area.x1() - room.area.x2()) + Math.abs(2 * at.z() - room.area.z1() - room.area.z2())) / 40.0
                    / piece.spots().size();
            }
        }
        return score;
    }

    private boolean put(Room room, Furniture piece, Stand stand) {
        List<Pos> taken = new ArrayList<>();
        List<Pos> needed = new ArrayList<>();
        List<Pos> free = new ArrayList<>();
        for (Spot spot : piece.spots()) {
            Pos at = stand.at(spot, room.floor);
            if (spot.isSolid()) {
                taken.add(at);
            } else if (spot.use() == Use.STAND) {
                free.add(at);
            }
            if (spot.use() == Use.WORK || spot.use() == Use.STORE || spot.use() == Use.BED) {
                needed.add(at);
            }
        }
        if (!room.reserve(taken, needed, free)) {
            return false;
        }
        grid.work(Phase.EINRICHTUNG, room.body.id());
        for (Spot spot : piece.spots()) {
            Pos at = stand.at(spot, room.floor);
            for (int i = 0; i < spot.blocks().size(); i++) {
                String block = i > 0 && layout.backRoom != null ? clear(spot.blocks().get(i)) : spot.blocks().get(i);
                if (!block.equals("_")) {
                    grid.put(at.x(), at.y() + i, at.z(), Furniture.resolve(block, stand.front(), look));
                }
            }
            switch (spot.use()) {
                case WORK -> work.add(at);
                case STORE -> stores.add(at);
                case BED -> beds.add(at);
                default -> {
                }
            }
        }
        return true;
    }

    /**
     * Der Weg zum Pokern muss frei sein: Über Möbel klettern Bewohner. Mit einem Teppich auf dem Stapel stoßen sie an die Decke, und
     * auf einer Kerze bleiben sie stehen. Um eine Laterne gehen sie außen herum.
     */
    private static String clear(String block) {
        return block.endsWith("_carpet") ? "_" : block.startsWith("candle[") ? "lantern" : block;
    }

    /** Altar gegenüber der Tür, davor Bankreihen mit einem Mittelgang. */
    private void chapel(Room room) {
        Area area = room.area;
        int door = area.x1() + layout.door;
        int width = layout.wideDoor ? 2 : 1;
        for (int off = 0; off < area.width(); off++) {
            int x = door + (off % 2 == 0 ? off / 2 : -(off + 1) / 2) + 1;
            Stand stand = new Stand(x, area.z1() + 1, Side.SOUTH, 0);
            if (score(room, Program.altar(), stand) > 0 && put(room, Program.altar(), stand)) {
                break;
            }
        }
        for (int z = area.z1() + 4; z <= area.z2() - 3; z += 2) {
            for (int part = 0; part < 2; part++) {
                List<Pos> bench = new ArrayList<>();
                for (int x = part == 0 ? area.x1() + 2 : door + width; x < (part == 0 ? door : area.x2() - 1); x++) {
                    if (room.isFloor(x, z)) {
                        bench.add(new Pos(x, room.floor + 1, z));
                    }
                }
                if (bench.size() > 1 && room.reserve(bench, List.of(), List.of())) {
                    grid.work(Phase.EINRICHTUNG, room.body.id());
                    bench.forEach(at -> grid.put(at.x(), at.y(), at.z(), look.stairs(look.wood, Side.SOUTH)));
                }
            }
        }
    }
}
