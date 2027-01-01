package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Bays.Bay;
import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Form;
import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.ArrayList;
import java.util.List;

/**
 * Entwirft die Baukörper. Immer wird gleich das ganze Haus bis zur letzten Stufe geplant, eine frühere Stufe ist
 * dann nur ein Teil davon. Deshalb steht beim Ausbau nichts im Weg. Gerechnet wird mit der Straße im Süden.
 */
final class Layout {

    /** Kamin: außen an einer Giebelwand oder innen. x, z ist der Schacht. */
    record Chimney(int x, int z, Side outside) {
    }

    /** Treppe im Haupthaus: Antritt vor (x, z), dann vier Stufen in Richtung up. */
    record Stairs(int x, int z, Side up) {
    }

    /**
     * Weitere Tür nach draußen, u zählt auf der Außenwand des Baukörpers. deck ist die Plattform davor: Balkon, Steg
     * oder null, wenn man gleich auf dem Boden steht.
     */
    record Exit(int body, int storey, Side side, int u, Area deck) {
    }

    private enum Growth { RAISE, WING, WING_UP, ANNEX, TOWER, PORCH, ORIEL, GABLE, DORMER }

    private static final int MAX_SIZE = 15;
    /** Auf einen Flügel, der erst nach dieser Stufe kommt, wartet kein Pokerraum, wenn auch ein Keller geht */
    private static final int EARLY = 3;
    private static final List<Growth> LAST_RESORT = List.of(Growth.RAISE, Growth.WING_UP, Growth.TOWER, Growth.ORIEL,
        Growth.GABLE, Growth.DORMER, Growth.PORCH);

    final List<Body> bodies;
    /** Stelle der Haustür auf der Südwand des Haupthauses. */
    final int door;
    /** Zwei Blöcke breite Tür, die zweite Hälfte liegt rechts von {@link #door}. */
    final boolean wideDoor;
    final Chimney chimney;
    final Stairs stairs;
    final List<Exit> exits;
    /** Steht auf Pfählen, unter dem Haus ist es offen. */
    final boolean stilts;
    /** Alle Baukörper der letzten Stufe, damit heute nichts steht, wo morgen ein Durchgang ist. */
    final List<Body> future;
    /** Hinterzimmer mit Pokertisch, null solange es keines gibt */
    final BackRoom backRoom;
    /** Weg zum Garten, von der Gartentür oder am Haus vorbei bis auf die erste Spalte darin. Null ohne beides. */
    final Area way;

    private Layout(List<Body> bodies, List<Body> future, int door, boolean wideDoor, Chimney chimney, Stairs stairs,
                   List<Exit> exits, boolean stilts, BackRoom backRoom, Area way) {
        this.bodies = List.copyOf(bodies);
        this.future = List.copyOf(future);
        this.exits = List.copyOf(exits);
        this.stilts = stilts;
        this.door = door;
        this.wideDoor = wideDoor;
        this.chimney = chimney;
        this.stairs = stairs;
        this.backRoom = backRoom;
        this.way = way;
    }

    /**
     * Durchgang in der gemeinsamen Wand zu einem Anbau, null wenn es keinen gibt. Er weicht Treppe und Kamin aus und
     * liegt sonst möglichst in der Mitte, bei Türmen an einer Ecke, weil dort die Wendeltreppe beginnt.
     */
    static int[] opening(Body main, Body other, Stairs stairs, Chimney inner) {
        Area house = main.ground();
        Area area = other.ground();
        int[] best = null;
        double bestScore = 1e9;
        for (int u = 1; u < area.length(other.side()) - 1; u++) {
            int x = area.wallX(other.side().opposite(), u);
            int z = area.wallZ(other.side().opposite(), u);
            int inX = x - other.side().dx;
            int inZ = z - other.side().dz;
            boolean corner = u == 1 || u == area.length(other.side()) - 2;
            if (!house.encloses(inX, inZ) || other.kind() == Kind.TOWER && !corner || isTaken(inX, inZ, stairs, inner)) {
                continue;
            }
            double score = Math.abs(u - (area.length(other.side()) - 1) / 2.0);
            if (score < bestScore) {
                bestScore = score;
                best = new int[] {x, z};
            }
        }
        return best;
    }

    private static boolean isTaken(int x, int z, Stairs stairs, Chimney inner) {
        if (inner != null && inner.outside() == null && x == inner.x() && z == inner.z()) {
            return true;
        }
        for (int i = 0; stairs != null && i < Body.STOREY; i++) {
            if (x == stairs.x() + i * stairs.up().dx && z == stairs.z() + i * stairs.up().dz) {
                return true;
            }
        }
        return false;
    }

    int[] opening(Body other) {
        return opening(main(), other, stairs, chimney);
    }

    Body main() {
        return bodies.getFirst();
    }

    boolean has(Kind kind) {
        return bodies.stream().anyMatch(body -> body.kind() == kind);
    }

    /** Die Tür in dieser Wand oder null. */
    Exit exit(Body body, int storey, Side side) {
        return exits.stream().filter(exit -> exit.body() == body.id() && exit.storey() == storey && exit.side() == side)
            .findFirst().orElse(null);
    }

    /** Vorderkante des Hauses vor der Tür, dahinter beginnen die Stufen. */
    int front() {
        return bodies.stream().filter(Body::isEntrance).mapToInt(body -> body.ground().z2()).max().orElse(main().ground().z2());
    }

    /**
     * Null, wenn auf dem Grundstück kein Haus Platz hat oder man nicht in den Garten käme.
     *
     * @param site nur das Bauland, ohne den Garten
     * @param plot der Garten, null wenn es keinen gibt
     */
    static Layout create(Commission order, Site site, Plot plot) {
        Layout plain = new Planner(order, site, plot, false).plan();
        if (plain == null || !order.den()) {
            return plain;
        }
        // Welcher Raum es wird, darf nicht von der Stufe abhängen, sonst zöge er beim Ausbau um
        BackRoom wing = BackRoom.inWing(plain, new Planner(order.at(EARLY), site, plot, false).plan().bodies, site.corner());
        if (wing != null && new Dice(order.seed()).of("hinterzimmer").chance(0.6)) {
            return plain.with(wing);
        }
        Layout dug = new Planner(order, site, plot, true).plan();
        BackRoom cellar = dug == null ? null : BackRoom.inCellar(dug);
        return cellar != null ? dug.with(cellar) : plain.with(wing != null ? wing : BackRoom.inWing(plain, plain.future, site.corner()));
    }

    /** Ein Flügel, der erst später angebaut wird, zählt noch nicht. */
    private Layout with(BackRoom room) {
        boolean stands = room != null && bodies.stream().anyMatch(body -> body.id() == room.body().id());
        return new Layout(bodies, future, door, wideDoor, chimney, stairs, exits, stilts, stands ? room : null, way);
    }

    /** Gibt es einen Flügel zum Wohnen? */
    boolean hasSpareWing() {
        return bodies.stream().anyMatch(body -> body.kind() == Kind.WING && (backRoom == null || !backRoom.isIn(body, 0)));
    }

    static Bays bays(Dice dice, Body body, Side side) {
        return bays(dice, body.id(), body.ground(), side);
    }

    private static Bays bays(Dice dice, int id, Area ground, Side side) {
        return Bays.of(ground.length(side), dice.of("achsen", id, side.ordinal()));
    }

    private static final class Planner {
        private final Commission order;
        private final Site site;
        private final Dice dice;
        private final List<Body> bodies = new ArrayList<>();
        private int door;
        private boolean wideDoor;
        /** Vor der Haustür darf nichts stehen. */
        private Area entrance;
        private boolean jettied;
        private boolean tight;
        private Stairs stairs;
        private Chimney inner;
        private final Habit habit;
        private final Side corner;
        private boolean stilts;
        private boolean veranda;
        /** So viele Blöcke bleiben vor dem Haus frei. */
        private int setback;
        /** Auch ohne Hang einen Keller graben */
        private final boolean dig;
        /** Der Garten, null wenn es keinen gibt */
        private final Plot plot;
        private Exit gardenDoor;
        private Area way;

        Planner(Commission order, Site site, Plot plot, boolean dig) {
            this.order = order;
            this.plot = plot;
            this.dig = dig;
            habit = order.style().habit;
            corner = site.corner();
            this.site = site;
            dice = new Dice(order.seed());
        }

        Layout plan() {
            Body main = placeMain();
            if (main == null) {
                return null;
            }
            bodies.add(main);
            stairs = placeStairs(main.ground());
            inner = innerChimney(main.ground());
            addCellar(main);
            addVeranda(main);
            addShed(main);
            if (plot != null && !openGarden(main)) {
                return null;
            }
            jettied = dice.of("auskragung").chance(order.purpose() == Purpose.LAGER ? habit.jetty / 3 : habit.jetty)
                && owns(main.ground().grow(Side.SOUTH, 3)) && !order.purpose().isHall();
            List<List<Growth>> stages = growth(dice.of("wachsen"));
            List<Body> wanted = null;
            for (int stage = 1; stage <= Commission.STAGES; stage++) {
                if (stage > 1) {
                    int step = stage;
                    if (stages.get(stage - 2).stream().noneMatch(growth -> grow(growth, dice.of("ausbau", step, growth.ordinal())))) {
                        // Auf engem Grund geht es nur noch nach oben
                        tight = true;
                        LAST_RESORT.stream().anyMatch(growth -> grow(growth, dice.of("ausbau", step, growth.ordinal())));
                    }
                    if (dice.of("zugabe", stage).chance(0.15 * order.wealth())) {
                        Growth extra = dice.of("welche zugabe", stage)
                            .pick(List.of(Growth.DORMER, Growth.ORIEL, Growth.PORCH, Growth.GABLE));
                        grow(extra, dice.of("extra", stage));
                    }
                }
                if (stage == order.stage()) {
                    wanted = List.copyOf(bodies);
                }
            }
            List<Exit> exits = placeExits();
            Body now = wanted.getFirst();
            return new Layout(wanted, bodies, door, wideDoor, placeChimney(exits), stairs,
                exits.stream().filter(exit -> exit.storey() < now.storeys()).toList(), stilts, null, way);
        }

        // -------------------------------------------------------------- Haupthaus

        private Body placeMain() {
            Dice pick = dice.of("haupthaus");
            boolean hall = order.purpose().isHall();
            int size = (hall ? 1 : 0) + (order.wealth() + pick.next(3)) / 3;
            int span = Math.min(habit.widest + (hall ? 1 : 0), 6 + size + pick.next(2));
            if (order.purpose() == Purpose.KAPELLE && span % 2 == 0) {
                // Der Dachreiter sitzt mitten auf dem First
                span--;
            }
            int length = Math.min(MAX_SIZE, span + 2 + pick.next(4) + (hall ? 2 : 0));
            boolean row = isRow();
            // Gewürfelt wird immer, damit gleiche Zahlen gleich viele Würfe brauchen
            boolean gableFront = pick.chance(order.purpose().showsGable() ? 0.95 : habit.gableFront);
            if (row) {
                // In der Zeile füllt das Haus die Lücke
                int gap = frontage();
                gableFront = gap <= 11 && pick.chance(habit.gableRow) && (plot == null || hasDepth(9));
                if (gableFront) {
                    length = Math.max(length, gap + 2);
                    span = Math.max(5, gap);
                } else {
                    length = Math.clamp(gap, 7, MAX_SIZE);
                }
            }
            stilts = habit.stilts > 0 && !row;
            veranda = pick.chance(hall || row ? 0 : habit.veranda);
            boolean tall = pick.chance(habit.graded && order.wealth() < 3 ? habit.tall / 2 : habit.tall);
            // In der Zeile springt die Bauflucht, sonst stünden alle Häuser an derselben Linie
            setback = row ? 1 + pick.next(3) : 3;
            for (int less = 0; less < 10; less++) {
                // Passt es nicht, wird es erst kürzer, dann schmaler, zuletzt gedreht
                int l = Math.max(7, length - less);
                int s = row && gableFront ? span : Math.max(5, Math.min(span, span - (less - 2) / 2));
                for (int turn = 0; turn < (row ? 1 : 2); turn++) {
                    boolean alongX = gableFront == (turn == 1);
                    Area best = bestSpot(alongX ? l : s, alongX ? s : l, dice.of("platz", less, turn));
                    if (best != null) {
                        placeDoor(best);
                        int floor = floorFor(best);
                        Form form = pick.chance(habit.halfHipped) && s >= 7 ? Form.HALF_HIPPED : Form.GABLED;
                        int storeys = tall && Math.max(l, s) >= 8 && order.purpose() != Purpose.KAPELLE ? 2 : 1;
                        return new Body(0, Kind.MAIN, best, floor, storeys, floor + Body.STOREY * storeys, false, alongX, form, -1, null);
                    }
                }
            }
            return null;
        }

        /** Breite des Grundstücks an seiner schmalsten Stelle, jede zweite Reihe zählt. */
        private int frontage() {
            int least = MAX_SIZE;
            for (int z = -site.extent(); z <= site.extent(); z += 2) {
                int width = 0;
                for (int x = -site.extent(); x <= site.extent(); x++) {
                    width += site.owns(x, z) ? 1 : 0;
                }
                least = width == 0 ? least : Math.min(least, width);
            }
            return least;
        }

        /** Ist das Bauland vor dem Garten irgendwo so tief? Flachere Häuser stehen mit der Traufe zur Straße. */
        private boolean hasDepth(int wanted) {
            for (int x = -site.extent(); x <= site.extent(); x++) {
                int depth = 0;
                for (int z = -site.extent(); z <= site.extent(); z++) {
                    depth += site.owns(x, z) ? 1 : 0;
                }
                if (depth >= wanted) {
                    return true;
                }
            }
            return false;
        }

        /** Steht links oder rechts schon ein Haus? */
        private boolean isRow() {
            int beside = 0;
            for (int z = -site.extent(); z <= site.extent(); z++) {
                for (int x = -site.extent(); x <= site.extent(); x++) {
                    if (site.owns(x, z) && (site.neighbour(x - 1, z) || site.neighbour(x + 1, z))) {
                        beside++;
                    }
                }
            }
            return beside >= 5;
        }

        private Area bestSpot(int width, int depth, Dice noise) {
            Area best = null;
            double bestScore = -1e9;
            int reach = site.extent();
            // Ist das Grundstück groß, bleibt vorn Platz für Stufen und Vordach
            for (int z2 = reach; z2 >= -reach + depth; z2--) {
                for (int x1 = -reach; x1 + width - 1 <= reach; x1++) {
                    Area area = new Area(x1, z2 - depth + 1, x1 + width - 1, z2);
                    if (!hasRoom(area) || !owns(new Area(x1 + 1, z2, area.x2() - 1, z2 + 1)) || !isWalkable(area)) {
                        continue;
                    }
                    int front = 0;
                    while (front < 8 && site.owns(x1 + width / 2, z2 + 1 + front)) {
                        front++;
                    }
                    double score = -Math.abs(front - setback - (veranda ? 2 : 0) - (stilts ? habit.stilts - 1 : 0)) * 1.5 - unevenness(area) * 0.6 + noise.next() * 3;
                    // Zeilenhäuser schließen an den Nachbarn an
                    score += neighbours(area) * 2.5;
                    if (corner != null) {
                        // Das Eckhaus steht an beiden Straßen
                        for (int gap = 1; gap < 6 && site.owns((corner == Side.EAST ? area.x2() : area.x1()) + gap * corner.dx, z2); gap++) {
                            score -= gap > 2 ? 1.5 : 0;
                        }
                    }
                    if (score > bestScore) {
                        best = area;
                        bestScore = score;
                    }
                }
            }
            return best;
        }

        /** Kommt man von der Straße ohne Klettern bis vor die Wand? */
        private boolean isWalkable(Area area) {
            for (int x = area.x1() + 1; x < area.x2(); x++) {
                for (int z = area.z2() + 1; site.owns(x, z + 1); z++) {
                    // Auf einem Steg darf es gar keinen Buckel geben, daran käme man nicht vorbei
                    int step = Math.abs(site.walkway(x, z + 1) - site.walkway(x, z));
                    if (step > (site.water(x, z) || site.water(x, z + 1) ? 0 : 1)) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** Überstand rundherum auf eigenem Grund, nur zum Nachbarhaus darf eine Wand bündig stehen. */
        private boolean hasRoom(Area area) {
            if (!site.owns(area)) {
                return false;
            }
            for (Side side : Side.values()) {
                int length = area.length(side);
                int own = 0;
                int next = 0;
                for (int u = -1; u <= length; u++) {
                    int x = area.wallX(side, u) + side.dx;
                    int z = area.wallZ(side, u) + side.dz;
                    own += site.owns(x, z) ? 1 : 0;
                    next += site.neighbour(x, z) ? 1 : 0;
                }
                boolean flush = side == Side.SOUTH || side == Side.NORTH && next < length - 2
                    ? own >= length && own + next == length + 2 : next >= length - 2;
                if (own < length + 2 && !flush) {
                    return false;
                }
            }
            return true;
        }

        private int neighbours(Area area) {
            int count = 0;
            for (Side side : List.of(Side.EAST, Side.WEST)) {
                count += site.neighbour(area.wallX(side, 1) + side.dx, area.wallZ(side, 1) + side.dz) ? 1 : 0;
            }
            return count;
        }

        private int unevenness(Area area) {
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            for (int z = area.z1(); z <= area.z2(); z += 2) {
                for (int x = area.x1(); x <= area.x2(); x += 2) {
                    int height = ground(x, z);
                    low = Math.min(low, height);
                    high = Math.max(high, height);
                }
            }
            return high - low;
        }

        /** Boden, im Wasser die Wasserlinie. */
        private int ground(int x, int z) {
            return site.water(x, z) ? -1 : site.height(x, z);
        }

        /** Einen Block über der Straße, am Hang höher, soweit davor Platz für Stufen ist. */
        private int floorFor(Area area) {
            int floor = floorByGround(area);
            return site.curbed() ? reaching(area, floor) : floor;
        }

        /** So hoch, dass die Stufen bis zur Straße reichen, und nie tiefer als sie. */
        private int reaching(Area area, int floor) {
            int x = area.x1() + door;
            int z = area.z2() + 1 + (stilts && veranda ? 2 : 0);
            int most = Integer.MAX_VALUE;
            int least = Integer.MIN_VALUE;
            for (int column = x; column <= x + (wideDoor ? 1 : 0); column++) {
                int way = site.toStreet(column, z);
                int street = site.height(column, z + way);
                most = Math.min(most, street + way);
                least = Math.max(least, street + 1);
            }
            return Math.min(Math.max(floor, least), most);
        }

        private int floorByGround(Area area) {
            int x = area.x1() + door;
            int street = ground(x, area.z2() + 1);
            int highest = -99;
            if (stilts) {
                for (int up = habit.stilts; up > 0; up--) {
                    int floor = Math.max(street, site.walkway(x, area.z2() + 1)) + 1 + up;
                    int z = area.z2() + 1 + (veranda ? 2 : 0);
                    if (fitsStilts(area, floor) && stepsFit(x, z, floor) && (!wideDoor || stepsFit(x + 1, z, floor))) {
                        return floor;
                    }
                }
                stilts = false;
            }
            for (int z = area.z1(); z <= area.z2(); z++) {
                for (int column = area.x1(); column <= area.x2(); column++) {
                    highest = Math.max(highest, ground(column, z));
                }
            }
            for (int floor = street + 1 + Math.clamp((highest - street) / 2, 0, 2); floor > street + 1; floor--) {
                if (stepsFit(x, area.z2() + 1, floor) && (!wideDoor || stepsFit(x + 1, area.z2() + 1, floor))) {
                    return floor;
                }
            }
            return street + 1;
        }

        /** Unter dem ganzen Haus muss Luft bleiben. */
        private boolean fitsStilts(Area area, int floor) {
            Area around = area.grow(3);
            for (int z = around.z1(); z <= around.z2(); z++) {
                for (int x = around.x1(); x <= around.x2(); x++) {
                    if (site.owns(x, z) && ground(x, z) > floor - 2) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** Kommt eine gerade Treppe aus der Tür noch auf eigenem Grund unten an? */
        private boolean stepsFit(int x, int z, int floor) {
            if (site.curbed()) {
                int way = site.toStreet(x, z);
                return way > 0 && floor <= site.height(x, z + way) + way;
            }
            int y = floor;
            for (int at = z; site.owns(x, at); at++, y--) {
                if (Math.abs(ground(x, at) - ground(x, z)) > 1) {
                    return false;
                }
                if (ground(x, at) >= y - 1) {
                    return true;
                }
            }
            return false;
        }

        private void placeDoor(Area house) {
            Bays bays = bays(dice, 0, house, Side.SOUTH);
            Dice pick = dice.of("tür");
            boolean wide = order.purpose() != Purpose.WOHNHAUS && order.purpose() != Purpose.TURMHAUS;
            List<Bay> fields = bays.fields();
            Bay middle = bays.at(bays.length() / 2);
            Bay field = middle != null && pick.chance(order.purpose().isHall() ? 1 : 0.5) ? middle : pick.pick(fields);
            wideDoor = wide && field.width() % 2 == 0;
            door = field.from() + (field.width() - 1) / 2;
            int x = house.x1() + door;
            entrance = new Area(x - 1, house.z2() + 1, x + (wideDoor ? 2 : 1), house.z2() + 5);
        }

        // --------------------------------------------------------------- Wachsen

        /** Je Stufe eine Wunschliste, das Erste, was passt, wird gebaut. */
        private List<List<Growth>> growth(Dice pick) {
            List<Growth> raise = List.of(Growth.RAISE, Growth.WING, Growth.ANNEX, Growth.GABLE, Growth.DORMER);
            List<Growth> wing = List.of(Growth.WING, Growth.ANNEX, Growth.GABLE, Growth.RAISE, Growth.TOWER);
            List<Growth> annex = pick.chance(0.5) ? List.of(Growth.ANNEX, Growth.PORCH, Growth.WING, Growth.RAISE)
                : List.of(Growth.PORCH, Growth.ANNEX, Growth.WING, Growth.RAISE);
            List<Growth> tower = pick.chance(0.55)
                ? List.of(Growth.TOWER, Growth.GABLE, Growth.WING, Growth.ORIEL, Growth.ANNEX, Growth.DORMER, Growth.RAISE)
                : List.of(Growth.GABLE, Growth.ORIEL, Growth.WING_UP, Growth.TOWER, Growth.WING, Growth.DORMER, Growth.ANNEX, Growth.RAISE);
            return switch (order.purpose()) {
                case TURMHAUS -> List.of(List.of(Growth.TOWER, Growth.RAISE), raise, annex, wing);
                case LAGER -> List.of(raise, corner == null ? annex : wing, List.of(Growth.RAISE, Growth.WING, Growth.ANNEX), wing);
                case RATHAUS, KAPELLE -> List.of(annex, order.purpose() == Purpose.KAPELLE ? wing : raise,
                    List.of(Growth.TOWER, Growth.WING, Growth.RAISE), wing);
                case GASTHAUS -> List.of(raise, wing, List.of(Growth.WING_UP, Growth.GABLE, Growth.ORIEL, Growth.WING), tower);
                default -> switch (pick.next(3)) {
                    case 0 -> List.of(annex, raise, wing, tower);
                    case 1 -> List.of(wing, raise, annex, tower);
                    default -> List.of(raise, annex, wing, tower);
                };
            };
        }

        private boolean grow(Growth growth, Dice pick) {
            Body main = bodies.getFirst();
            return switch (growth) {
                case RAISE -> raise(main);
                case WING -> addWing(main, pick);
                case WING_UP -> raiseWing(main);
                case ANNEX -> addAnnex(main, pick);
                case TOWER -> addTower(main, pick);
                case PORCH -> addPorch(main);
                case ORIEL -> addOriel(main, pick);
                case GABLE -> addGable(main, pick);
                case DORMER -> addDormers(main);
            };
        }

        private boolean has(Kind kind) {
            return bodies.stream().anyMatch(body -> body.kind() == kind);
        }

        private boolean raise(Body main) {
            boolean decorated = has(Kind.GABLE) || has(Kind.DORMER) || has(Kind.ORIEL) || has(Kind.TOWER) && main.storeys() > 1;
            // Eine Treppe braucht sechs Blöcke Länge und zwei daneben
            boolean roomy = Math.max(main.ground().width(), main.ground().depth()) >= 8
                && Math.min(main.ground().width(), main.ground().depth()) >= 5;
            if (main.storeys() >= highest() || decorated || !roomy) {
                return false;
            }
            bodies.set(0, main.raised(jettied && main.storeys() == 1 && !has(Kind.PORCH) && southIsFree()));
            return true;
        }

        /** So viele Geschosse bekommt das Haupthaus höchstens. */
        private int highest() {
            int most = habit.graded && order.wealth() < 4 ? habit.most - 1 : habit.most;
            return order.purpose() == Purpose.KAPELLE || habit.low ? 1 : order.purpose() == Purpose.LAGER ? habit.stores
                : isRow() ? Math.max(2, dice.of("zeile").chance(0.5) ? 3 : 2) : tight ? most + 1 : most;
        }

        private boolean southIsFree() {
            return bodies.stream().noneMatch(body -> body.side() == Side.SOUTH);
        }

        private boolean raiseWing(Body main) {
            for (int i = 1; i < bodies.size(); i++) {
                Body wing = bodies.get(i);
                if (wing.kind() == Kind.WING && wing.storeys() < main.storeys()) {
                    bodies.set(i, wing.raised(false));
                    return true;
                }
            }
            return false;
        }

        private void add(Kind kind, Area area, int floor, int storeys, int top, boolean alongX, Form form, Side side) {
            bodies.add(new Body(bodies.size(), kind, area, floor, storeys, top, false, alongX, form, 0, side));
        }

        /** Rechteck an einer Seite des Haupthauses: from zählt entlang der Wand von links oder oben. */
        static Area beside(Area main, Side side, int from, int length, int depth) {
            return switch (side) {
                case NORTH -> new Area(main.x1() + from, main.z1() - depth, main.x1() + from + length - 1, main.z1());
                case SOUTH -> new Area(main.x1() + from, main.z2(), main.x1() + from + length - 1, main.z2() + depth);
                case WEST -> new Area(main.x1() - depth, main.z1() + from, main.x1(), main.z1() + from + length - 1);
                case EAST -> new Area(main.x2(), main.z1() + from, main.x2() + depth, main.z1() + from + length - 1);
            };
        }

        private boolean isFree(Area area, Side side) {
            if (area.touches(entrance) || isGardenWay(area.grow(1)) || !hasRoom(area) || side == Side.SOUTH && bodies.getFirst().jetty()) {
                return false;
            }
            for (int i = 1; i < bodies.size(); i++) {
                Body other = bodies.get(i);
                if (other.kind() == Kind.CELLAR) {
                    continue;
                }
                if (other.kind() != Kind.DORMER && other.kind() != Kind.GABLE && other.kind() != Kind.ORIEL
                    && other.ground().touches(area.grow(1))) {
                    return false;
                }
                // Über Eck schneiden sich sonst die Überstände
                if (other.kind() == Kind.GABLE || other.kind() == Kind.ORIEL) {
                    if (other.ground().grow(1).touches(area)) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** Käme man vom Haupthaus aus nicht hinein? */
        private boolean isCutOff(Body main, Area area, Side side, Kind kind) {
            return opening(main, new Body(0, kind, area, 0, 1, 0, false, false, Form.GABLED, 0, side), stairs, inner) == null;
        }

        private boolean addWing(Body main, Dice pick) {
            Area house = main.ground();
            double bestScore = -1;
            Body best = null;
            int widest = main.span() - (pick.chance(0.35) ? 0 : 2);
            for (Side side : Side.values()) {
                boolean gableEnd = main.isGable(side);
                for (int span = Math.max(5, widest); span >= 5; span--) {
                    for (int depth = 4; depth <= 8; depth++) {
                        for (int turned = 0; turned < 2; turned++) {
                            // An der Traufe steht der First quer, am Giebel kann er quer oder in der Flucht laufen
                            boolean across = turned == 1;
                            if (across && (!gableEnd || depth < 5)) {
                                continue;
                            }
                            int length = across ? Math.max(depth + 1, 6 + pick.next(3)) : span;
                            int wall = house.length(side);
                            for (int from = across ? wall - length : 0; from <= (across ? 0 : wall - length); from++) {
                                if (across && length > wall + 4) {
                                    continue;
                                }
                                Area area = beside(house, side, from, length, across ? span - 1 : depth);
                                if (!isFree(area, side) || isCutOff(main, area, side, Kind.WING)) {
                                    continue;
                                }
                                // Eckbündig oder in der Mitte sieht gewollt aus
                                boolean neat = from == 0 || from == wall - length || 2 * from == wall - length;
                                double score = pick.next() * 4 + (neat ? 1 : 0) + span * 0.35 + Math.min(depth, 6) * 0.3
                                    + (side == Side.SOUTH ? 0.8 : side == Side.NORTH ? -0.8 : 0) + (across ? 0.8 : 0)
                                    // An der Ecke wächst das Haus um die Ecke herum
                                    + (corner != null && side == Side.NORTH && (from == 0) == (corner == Side.WEST) ? 3 : 0)
                                    - unevenness(area) * 0.4;
                                if (score > bestScore) {
                                    bestScore = score;
                                    boolean alongX = across ? side.wallAlongX() : !side.wallAlongX();
                                    int storeys = main.storeys() > 1 && pick.chance(0.45) ? main.storeys() : 1;
                                    best = new Body(bodies.size(), Kind.WING, area, main.floor(), storeys,
                                        main.floor(storeys), false, alongX, Form.GABLED, 0, side);
                                }
                            }
                        }
                    }
                }
            }
            if (best == null) {
                return false;
            }
            bodies.add(best);
            return true;
        }

        private boolean addAnnex(Body main, Dice pick) {
            double bestScore = -1;
            Body best = null;
            for (Side side : Side.values()) {
                // Unter der Traufe eines niedrigen Hauses ist kein Platz für ein Pultdach
                if (!main.isGable(side) && main.storeys() < 2) {
                    continue;
                }
                int wall = main.ground().length(side);
                for (int length = 5; length <= wall; length++) {
                    for (int depth = 3; depth <= 5; depth++) {
                        for (int from = 0; from <= wall - length; from++) {
                            Area area = beside(main.ground(), side, from, length, depth);
                            if (!isFree(area, side) || isCutOff(main, area, side, Kind.ANNEX)) {
                                continue;
                            }
                            double score = pick.next() * 3 + (from == 0 || from == wall - length ? 0.8 : 0) + length * 0.12
                                - (side == Side.SOUTH ? 1.5 : 0) - unevenness(area) * 0.4;
                            if (score > bestScore) {
                                bestScore = score;
                                best = new Body(bodies.size(), Kind.ANNEX, area, main.floor(), 1, main.floor() + 3, false,
                                    side.wallAlongX(), Form.LEAN, 0, side);
                            }
                        }
                    }
                }
            }
            if (best == null) {
                return false;
            }
            bodies.add(best);
            return true;
        }

        private boolean addTower(Body main, Dice pick) {
            if (has(Kind.TOWER) || habit.low && order.purpose() != Purpose.TURMHAUS) {
                return false;
            }
            int storeys = habit.low ? 2 : Math.max(main.storeys(), 2) + 1;
            double bestScore = -1;
            Body best = null;
            for (Side side : Side.values()) {
                int wall = main.ground().length(side);
                for (int from = -2; from <= wall - 3; from++) {
                    Area area = beside(main.ground(), side, from, 5, 4);
                    if (!isFree(area, side) || isCutOff(main, area, side, Kind.TOWER)) {
                        continue;
                    }
                    double score = pick.next() * 2 + (from == 0 || from == wall - 5 || from == -2 || from == wall - 3 ? 1 : 0)
                        + (corner != null && (corner == Side.EAST ? area.x2() > main.ground().x2() - 2 : area.x1() < main.ground().x1() + 2) ? 2 : 0)
                        + (side == Side.SOUTH ? 0.7 : side == Side.NORTH ? -1 : 0) + (area.z2() >= main.ground().z2() ? 1 : 0)
                        - unevenness(area) * 0.3;
                    if (score > bestScore) {
                        bestScore = score;
                        best = new Body(bodies.size(), Kind.TOWER, area, main.floor(), storeys, main.floor(storeys), false,
                            true, Form.SPIRE, 0, side);
                    }
                }
            }
            if (best == null) {
                return false;
            }
            bodies.add(best);
            return true;
        }

        private boolean addPorch(Body main) {
            int x = main.ground().x1() + door;
            int right = x + (wideDoor ? 2 : 1);
            Area area = new Area(x - 1, main.ground().z2(), right, main.ground().z2() + 2);
            Area around = new Area(x - 2, main.ground().z2() + 1, right + 1, main.ground().z2() + 3);
            Dice pick = dice.of("vordach");
            boolean wanted = pick.chance(order.purpose().isHall() ? habit.porch + 0.3 : habit.porch);
            if (!wanted || isGardenWay(around) || main.jetty() || has(Kind.PORCH) || !owns(around) || !stilts && (water(around) || unevenness(around) > 0)
                || !stepsFit(x, around.z2(), main.floor()) || wideDoor && !stepsFit(x + 1, around.z2(), main.floor())
                || bodies.stream().skip(1).anyMatch(body -> body.kind() != Kind.CELLAR && body.ground().touches(around))) {
                return false;
            }
            add(Kind.PORCH, area, main.floor(), 1, main.floor() + 3, false, pick.chance(habit.porchGable) ? Form.GABLED : Form.LEAN, Side.SOUTH);
            return true;
        }

        private boolean water(Area area) {
            for (int z = area.z1(); z <= area.z2(); z++) {
                for (int x = area.x1(); x <= area.x2(); x++) {
                    if (site.water(x, z)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** Erker im Obergeschoss über der Straße mit eigenem Giebel. */
        private boolean addOriel(Body main, Dice pick) {
            if (main.storeys() < 2 || main.jetty() || !main.alongX() || has(Kind.GABLE) || has(Kind.ORIEL) || has(Kind.DORMER)) {
                return false;
            }
            Area spot = frontSpot(main, 2, pick);
            if (spot == null) {
                return false;
            }
            int floor = main.floor(main.storeys() - 1);
            add(Kind.ORIEL, spot.grow(Side.SOUTH, 1), floor, 1, main.top(), false, Form.GABLED, Side.SOUTH);
            return true;
        }

        /** Zwerchhaus: ein Giebel, der aus der Straßenwand in das Dach wächst. */
        private boolean addGable(Body main, Dice pick) {
            if (!main.alongX() || main.span() < 7 || has(Kind.GABLE) || has(Kind.ORIEL) || has(Kind.DORMER)) {
                return false;
            }
            // Füllt der Giebel die ganze Traufe, hängt deren Rest lose darunter. Häuser ohne Garten bleiben, wie sie immer waren
            Area spot = plot != null && main.roofed().width() < 8 ? null : frontSpot(main, 1, pick);
            if (spot == null) {
                return false;
            }
            add(Kind.GABLE, spot, main.top(), 0, main.top() + (main.span() >= 8 && pick.chance(0.6) ? 1 : 0), false,
                Form.GABLED, Side.SOUTH);
            return true;
        }

        /** Fünf Blöcke breite Stelle an der Straßenwand, wo oben nichts anderes anstößt. */
        private Area frontSpot(Body main, int reach, Dice pick) {
            Area roofed = main.roofed();
            List<Area> spots = new ArrayList<>();
            for (int x = roofed.x1() + 1; x + 4 <= roofed.x2() - 1; x++) {
                Area area = new Area(x, roofed.z2(), x + 4, roofed.z2());
                Area around = area.grow(1).grow(Side.SOUTH, reach);
                if (owns(new Area(around.x1(), area.z2() + 1, around.x2(), around.z2()))
                    && bodies.stream().skip(1).noneMatch(body -> body.side() == Side.SOUTH && body.kind() != Kind.VERANDA && body.ground().touches(around))) {
                    spots.add(area);
                }
            }
            if (spots.isEmpty()) {
                return null;
            }
            return pick.chance(0.5) ? spots.get(spots.size() / 2) : pick.pick(spots);
        }

        private boolean addDormers(Body main) {
            if (!main.alongX() || main.span() < 9 || has(Kind.DORMER) || has(Kind.GABLE) || has(Kind.ORIEL)) {
                return false;
            }
            Area roofed = main.roofed();
            int count = roofed.width() >= 13 ? 2 : 1;
            int start = roofed.x1() + (count == 1 ? roofed.width() / 2 : 3);
            for (int i = 0; i < count; i++) {
                int x = i == 0 ? start : roofed.x2() - 3;
                Area front = new Area(x - 1, roofed.z2() + 1, x + 1, roofed.z2() + 1);
                if (bodies.stream().skip(1).noneMatch(body -> body.side() == Side.SOUTH && !body.isOpen()
                    && body.kind() != Kind.DORMER && body.ground().touches(front.grow(1)))) {
                    add(Kind.DORMER, new Area(x - 1, roofed.z2(), x + 1, roofed.z2()), main.top(), 0, main.top() + 2, false,
                        Form.GABLED, Side.SOUTH);
                }
            }
            return has(Kind.DORMER);
        }

        // ---------------------------------------------------------------------- Garten

        /**
         * Entscheidet vor allem Wachstum, wie man in den Garten kommt, damit es auf jeder Stufe gleich bleibt. Liefert false, wenn es
         * nicht geht. Neben dem Haus hat der Garten ein Tor zur Straße, dahinter braucht er eine Hintertür oder einen Durchgang.
         */
        private boolean openGarden(Body main) {
            boolean behind = plot.side() == Side.NORTH;
            if (!stilts && (behind || dice.of("gartentür").chance(0.6))) {
                addGardenDoor(main);
            }
            if (behind && way == null) {
                findPassage(main.ground());
            }
            return !behind || way != null;
        }

        private boolean isGardenWay(Area area) {
            return way != null && way.touches(area);
        }

        private void addGardenDoor(Body main) {
            Area house = main.ground();
            Side side = plot.side();
            Dice pick = dice.of("gartentür", 1);
            double bestScore = -1e9;
            for (Bay bay : bays(dice, main, side).fields()) {
                for (int u = bay.from(); u <= bay.to(); u++) {
                    int x = house.wallX(side, u);
                    int z = house.wallZ(side, u);
                    int length = doorway(x, z, side, main.floor());
                    if (length < 0 || isCramped(x - side.dx, z - side.dz)) {
                        continue;
                    }
                    Area path = strip(x, z, side, length);
                    double score = pick.next() * 2 - Math.abs(2 * u - house.length(side) + 1) * 0.2
                        - (isTaken(x - side.dx, z - side.dz, stairs, null) || !isLanding(x - side.dx, z - side.dz) ? 4 : 0);
                    if (score > bestScore && bodies.stream().skip(1).noneMatch(body -> body.kind() != Kind.CELLAR && body.ground().grow(1).touches(path))) {
                        bestScore = score;
                        gardenDoor = new Exit(0, 0, side, u, null);
                        way = path;
                    }
                }
            }
        }

        /** Kann man hinter einer Tür an dieser Stelle nicht stehen? Unter dem oberen Teil der Treppe ist Platz, außer sie führt auch in den Keller. */
        private boolean isCramped(int x, int z) {
            if (x == inner.x() && z == inner.z()) {
                return true;
            }
            for (int i = 0; stairs != null && i < (has(Kind.CELLAR) ? Body.STOREY : 2); i++) {
                if (x == stairs.x() + i * stairs.up().dx && z == stairs.z() + i * stairs.up().dz) {
                    return true;
                }
            }
            return false;
        }

        /** So viele Blöcke sind es von der Wand bis auf den Boden des Gartens, erst über höchstens drei Stufen. -1, wenn es nicht geht. */
        private int doorway(int x, int z, Side side, int floor) {
            boolean down = false;
            for (int i = 1; i <= 2 * site.extent(); i++) {
                int atX = x + i * side.dx;
                int atZ = z + i * side.dz;
                int height = plot.whole().height(atX, atZ);
                if (!plot.whole().owns(atX, atZ) || plot.whole().water(atX, atZ)) {
                    return -1;
                }
                if (!down) {
                    int step = floor - i + 1;
                    if (height > step || i == 4 && height < step) {
                        return -1;
                    }
                    down = height == step;
                } else if (Math.abs(height - plot.whole().height(atX - side.dx, atZ - side.dz)) > 1) {
                    return -1;
                }
                if (down && plot.holds(atX, atZ)) {
                    return i;
                }
            }
            return -1;
        }

        /** Ein Durchgang neben dem Haus, von der Straße bis in den Garten dahinter. Ist Platz, liegt er nicht unter der Traufe. */
        private void findPassage(Area house) {
            double bestScore = -1e9;
            for (Side side : List.of(Side.EAST, Side.WEST)) {
                for (int off = 1; off <= site.extent(); off++) {
                    int x = (side == Side.EAST ? house.x2() : house.x1()) + off * side.dx;
                    int z = plot.strip().z2();
                    int last = z;
                    while (plot.whole().owns(x, last + 1) && !plot.whole().water(x, last + 1)
                        && Math.abs(plot.whole().height(x, last + 1) - plot.whole().height(x, last)) <= 1) {
                        last++;
                    }
                    Area path = new Area(x, z, x, last);
                    double score = (off == 2 ? 2 : -off) + dice.of("durchgang", off, side.ordinal()).next();
                    if (score > bestScore && plot.holds(x, z) && last > house.z2() && !plot.whole().owns(x, last + 1)
                        && bodies.stream().noneMatch(body -> body.ground().touches(path))) {
                        bestScore = score;
                        way = path;
                    }
                }
            }
        }

        // ----------------------------------------------- Keller, Laube und Hintertüren

        /** Fällt der Hang hinter dem Haus weit genug, passt unter die Stube ein Keller mit eigener Tür. Sonst nur auf Wunsch, ohne Tür. */
        private void addCellar(Body main) {
            if (stilts || stairs == null) {
                return;
            }
            Area house = main.ground();
            int floor = main.floor() - Body.STOREY;
            for (Side side : List.of(Side.NORTH, Side.EAST, Side.WEST)) {
                int low = 0;
                for (int u = 0; u < house.length(side); u++) {
                    int x = house.wallX(side, u) + side.dx;
                    int z = house.wallZ(side, u) + side.dz;
                    low += site.owns(x, z) && !site.water(x, z) && site.height(x, z) <= floor && site.height(x, z) >= floor - 2 ? 1 : 0;
                }
                if (low * 3 >= house.length(side) * 2) {
                    add(Kind.CELLAR, house, floor, 1, main.floor(), main.alongX(), Form.GABLED, side);
                    return;
                }
            }
            if (dig && !water(house.grow(1))) {
                add(Kind.CELLAR, house, floor, 1, main.floor(), main.alongX(), Form.GABLED, Side.NORTH);
            }
        }

        private void addVeranda(Body main) {
            if (!veranda) {
                return;
            }
            Area house = main.ground();
            for (int depth = main.ground().depth() > 7 ? 3 : 2; depth >= 2; depth--) {
                Area area = beside(house, Side.SOUTH, 0, house.width(), depth);
                Area around = new Area(area.x1() - 1, area.z1() + 1, area.x2() + 1, area.z2() + 1);
                int x = house.x1() + door;
                if (owns(around) && (stilts || !water(around) && unevenness(around) <= 1 && ground(x, area.z2()) < main.floor())
                    && stepsFit(x, area.z2() + 1, main.floor()) && (!wideDoor || stepsFit(x + 1, area.z2() + 1, main.floor()))) {
                    add(Kind.VERANDA, area, main.floor(), 1, main.floor() + 3, true, Form.LEAN, Side.SOUTH);
                    return;
                }
            }
        }

        /** Schmied, Tischler und Bäcker arbeiten auch draußen, der Unterstand steht von Anfang an. */
        private void addShed(Body main) {
            if (order.purpose() != Purpose.SCHMIEDE && order.purpose() != Purpose.WERKSTATT && order.purpose() != Purpose.BAECKEREI) {
                return;
            }
            Dice pick = dice.of("unterstand");
            Area house = main.ground();
            double bestScore = -1;
            Area best = null;
            Side at = null;
            for (Side side : Side.values()) {
                for (int length = 7; length >= 5; length--) {
                    for (int from = 0; from <= house.length(side) - length; from++) {
                        Area area = beside(house, side, from, length, 3);
                        if (!isFree(area, side) || !isLevel(area.grow(side.opposite(), -1), main.floor())) {
                            continue;
                        }
                        double score = pick.next() + length * 0.3 + (side == Side.SOUTH ? 1.5 : side == Side.NORTH ? 0 : 3)
                            + (side == corner ? 2 : 0) + (area.z2() == house.z2() ? 1 : 0);
                        if (score > bestScore) {
                            bestScore = score;
                            best = area;
                            at = side;
                        }
                    }
                }
            }
            if (best != null) {
                add(Kind.SHED, best, main.floor(), 1, main.floor() + 3, at.wallAlongX(), Form.LEAN, at);
            }
        }

        /** Kommt man vom Boden auf den Fußboden, ohne zu klettern? Auf Pfählen reicht es, dass nichts im Weg ist. */
        private boolean isLevel(Area area, int floor) {
            for (int z = area.z1(); z <= area.z2(); z++) {
                for (int x = area.x1(); x <= area.x2(); x++) {
                    int height = ground(x, z);
                    if (stilts ? height > floor - 2 : site.water(x, z) || height >= floor || height < floor - 3) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** Was erst am fertigen Haus feststeht: Kellertür, Steg am Wasser und Balkon. */
        private List<Exit> placeExits() {
            List<Exit> exits = new ArrayList<>();
            Body main = bodies.getFirst();
            for (Body body : bodies) {
                if (body.kind() == Kind.CELLAR) {
                    // Am liebsten hangabwärts, notfalls seitlich
                    for (Side side : List.of(body.side(), Side.NORTH, Side.EAST, Side.WEST)) {
                        if (exits.isEmpty()) {
                            cellarDoor(body, side, exits);
                        }
                    }
                }
            }
            Dice pick = dice.of("hintertür");
            boolean harbour = order.purpose() == Purpose.LAGER || order.purpose() == Purpose.HAFENHAUS;
            if (exits.isEmpty() && !stilts && pick.chance(harbour ? 1 : 0.75)) {
                for (Side side : List.of(Side.NORTH, Side.EAST, Side.WEST)) {
                    if (exits.isEmpty() && (gardenDoor == null || gardenDoor.side() != side)) {
                        platform(main, 0, side, 3, 4, 99, true, pick, exits);
                    }
                }
            }
            if (main.storeys() > 1 && !main.jetty() && pick.chance(harbour ? 0 : habit.balcony)) {
                int before = exits.size();
                for (Side side : List.of(Side.SOUTH, Side.EAST, Side.WEST)) {
                    if (exits.size() == before && (side == Side.SOUTH || main.isGable(side))) {
                        platform(main, 1, side, 2, 4, habit.gallery ? 99 : 5 + pick.next(5), false, pick, exits);
                    }
                }
            }
            if (gardenDoor != null) {
                exits.addFirst(gardenDoor);
            }
            return exits;
        }

        private void cellarDoor(Body cellar, Side side, List<Exit> exits) {
            Area area = cellar.ground();
            Bays bays = bays(dice, cellar, side);
            for (Bay bay : bays.fields()) {
                int u = bay.from() + (bay.width() - 1) / 2;
                int x = area.wallX(side, u);
                int z = area.wallZ(side, u);
                Area clear = strip(x, z, side, 2);
                if (owns(clear) && !isGardenWay(clear.grow(1)) && !water(clear) && !isTaken(x - side.dx, z - side.dz, stairs, null) && isLanding(x - side.dx, z - side.dz)
                    && isDownhill(x, z, side, cellar.floor())
                    && bodies.stream().skip(1).noneMatch(body -> body.kind() != Kind.CELLAR && body.ground().grow(1).touches(clear))) {
                    exits.add(new Exit(cellar.id(), 0, side, u, null));
                    return;
                }
            }
        }

        /** Kommt man von der Kellertür mit höchstens drei Stufen auf den Boden? */
        private boolean isDownhill(int x, int z, Side side, int floor) {
            for (int step = 1; step <= 4; step++) {
                int height = site.height(x + step * side.dx, z + step * side.dz);
                if (!site.owns(x + step * side.dx, z + step * side.dz) || height > floor - step + 1) {
                    return false;
                }
                if (height == floor - step + 1) {
                    return true;
                }
            }
            return false;
        }

        /** Nicht auf Antritt oder Austritt der Treppe, dort wird es eng. */
        private boolean isLanding(int x, int z) {
            return stairs == null || !(x == stairs.x() - stairs.up().dx && z == stairs.z() - stairs.up().dz)
                && !(x == stairs.x() + Body.STOREY * stairs.up().dx && z == stairs.z() + Body.STOREY * stairs.up().dz);
        }

        /** Plattform vor einer Wand mit Tür dahinter, so lang wie dort Platz ist. */
        private void platform(Body main, int storey, Side side, int depth, int shortest, int longest, boolean overWater,
                              Dice pick, List<Exit> exits) {
            Area house = main.ground();
            int wall = house.length(side);
            int floor = main.floor(storey);
            Bays bays = bays(dice, main, side);
            Area best = null;
            int bestDoor = -1;
            double bestScore = 0;
            for (int from = 0; from + shortest <= wall; from++) {
                for (int to = from + shortest - 1; to < Math.min(wall, from + longest); to++) {
                    Area strip = strip(house, side, from, to, depth);
                    if (!owns(strip) || storey == 0 && isGardenWay(strip.grow(1)) || bodies.stream().skip(1).anyMatch(body -> body.kind() != Kind.CELLAR && body.kind() != Kind.DORMER
                        && body.kind() != Kind.GABLE && body.ground().grow(1).touches(strip))) {
                        break;
                    }
                    if (highest(strip) >= floor - (overWater ? 0 : 2) || overWater && waterShare(strip) < 0.6) {
                        continue;
                    }
                    for (Bay bay : bays.fields()) {
                        int u = bay.from() + (bay.width() - 1) / 2;
                        int x = house.wallX(side, u) - side.dx;
                        int z = house.wallZ(side, u) - side.dz;
                        if (u <= from || u >= to || isTaken(x, z, stairs, inner) || !isLanding(x, z)) {
                            continue;
                        }
                        double score = to - from + pick.next() * 2 - Math.abs(2 * u - from - to) * 0.4;
                        if (score > bestScore) {
                            bestScore = score;
                            best = strip;
                            bestDoor = u;
                        }
                    }
                }
            }
            if (best != null) {
                exits.add(new Exit(0, storey, side, bestDoor, best));
            }
        }

        /** Ein Block breit von einer Stelle in der Wand nach draußen, ohne die Wand selbst. */
        private static Area strip(int x, int z, Side side, int length) {
            return new Area(Math.min(x + side.dx, x + length * side.dx), Math.min(z + side.dz, z + length * side.dz),
                Math.max(x + side.dx, x + length * side.dx), Math.max(z + side.dz, z + length * side.dz));
        }

        /** Streifen vor der Wand, ohne die Wand selbst. */
        private static Area strip(Area house, Side side, int from, int to, int depth) {
            int x1 = house.wallX(side, from) + side.dx;
            int z1 = house.wallZ(side, from) + side.dz;
            int x2 = house.wallX(side, to) + depth * side.dx;
            int z2 = house.wallZ(side, to) + depth * side.dz;
            return new Area(Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2));
        }

        private int highest(Area area) {
            int highest = -99;
            for (int z = area.z1(); z <= area.z2(); z++) {
                for (int x = area.x1(); x <= area.x2(); x++) {
                    highest = Math.max(highest, ground(x, z));
                }
            }
            return highest;
        }

        private double waterShare(Area area) {
            int count = 0;
            for (int z = area.z1(); z <= area.z2(); z++) {
                for (int x = area.x1(); x <= area.x2(); x++) {
                    count += site.water(x, z) ? 1 : 0;
                }
            }
            return count / (double) (area.width() * area.depth());
        }

        private static boolean touches(Exit exit, Area house, Area foot) {
            return exit.deck() != null ? exit.deck().grow(1).touches(foot)
                : new Area(house.wallX(exit.side(), exit.u()), house.wallZ(exit.side(), exit.u()),
                    house.wallX(exit.side(), exit.u()), house.wallZ(exit.side(), exit.u())).grow(2).touches(foot);
        }

        // ------------------------------------------------------- Kamin und Treppe

        private Chimney placeChimney(List<Exit> exits) {
            Body main = bodies.getFirst();
            Dice pick = dice.of("kamin");
            List<Chimney> outside = new ArrayList<>();
            for (Side side : Side.values()) {
                if (!main.isGable(side) || side == Side.SOUTH) {
                    continue;
                }
                int wall = main.ground().length(side);
                for (int u = 2; u < wall - 2; u++) {
                    int x = main.ground().wallX(side, u) + side.dx;
                    int z = main.ground().wallZ(side, u) + side.dz;
                    Area foot = side.wallAlongX() ? new Area(x - 1, z, x + 1, z) : new Area(x, z - 1, x, z + 1);
                    if (owns(foot) && !isGardenWay(foot) && !water(foot) && Math.abs(2 * u - wall + 1) <= 3
                        && bodies.stream().skip(1).noneMatch(body -> body.kind() != Kind.CELLAR && body.ground().touches(foot))
                        && exits.stream().noneMatch(exit -> exit.side() == side && touches(exit, main.ground(), foot))) {
                        outside.add(new Chimney(x, z, side));
                    }
                }
            }
            if (!outside.isEmpty() && pick.chance(0.7)) {
                return pick.pick(outside);
            }
            return inner;
        }

        /** In einer hinteren Ecke, der Treppe gegenüber. */
        private Chimney innerChimney(Area house) {
            boolean right = stairs == null ? dice.of("kaminecke").chance(0.5) : stairs.x() < house.x1() + house.width() / 2;
            return new Chimney(right ? house.x2() - 1 : house.x1() + 1, house.z1() + 1, null);
        }

        /** An der Rückwand oder längs einer Seitenwand, in einer hinteren Ecke. */
        private Stairs placeStairs(Area house) {
            boolean alongX = house.width() >= house.depth();
            if (Math.max(house.width(), house.depth()) < 8) {
                return null;
            }
            boolean left = dice.of("treppe").chance(0.5);
            if (alongX) {
                return left ? new Stairs(house.x1() + 2, house.z1() + 1, Side.EAST)
                    : new Stairs(house.x2() - 2, house.z1() + 1, Side.WEST);
            }
            return new Stairs(left ? house.x1() + 1 : house.x2() - 1, house.z1() + 5, Side.NORTH);
        }

        private boolean owns(Area area) {
            return site.owns(area);
        }
    }
}
