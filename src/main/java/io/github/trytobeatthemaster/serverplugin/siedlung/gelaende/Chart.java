package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Place;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Street;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Piece.Tile;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Der Stadtplan auf dem echten Gelände: Straßen mit Höhen, Bauplätze, was gesperrt ist. Entsteht im Hintergrund jedes Mal neu aus denselben
 * Angaben, gleiche Angaben ergeben immer dasselbe. Was schon gebaut oder vergeben ist, geht als feste Größe ein.
 */
final class Chart {

    /**
     * @param homes  Spielerland
     * @param laid   Wegstücke, die schon vergeben sind
     * @param given  Bauplätze, die schon vergeben sind
     * @param spoilt hier ging es schon einmal nicht
     */
    record Survey(TownLayout layout, Field field, Homes homes, List<Piece> laid, List<Fit> given, List<Area> spoilt) {

        Survey {
            laid = List.copyOf(laid);
            given = List.copyOf(given);
            spoilt = List.copyOf(spoilt);
        }

        Survey(TownLayout layout, Field field, Homes homes, List<Piece> laid, List<Fit> given) {
            this(layout, field, homes, laid, given, List.of());
        }
    }

    /** So weit darf ein Bauplatz an der Straße entlang rücken, das Nächste zuerst */
    private static final int[] SHIFTS = {0, 1, -1, 2, -2, 3, -3};
    /** So viel Höhenunterschied gleicht ein Haus noch aus */
    private static final int STEEPEST = 6;
    /** Schmaler und flacher baut niemand ein Haus */
    private static final int HOUSE_FRONT = 7;
    private static final int HOUSE_DEPTH = 9;
    /** So viel vom Bauplatz darf aus Löchern bestehen, die der Ort zuschüttet: ein Drittel */
    private static final int CRACKS = 3;
    /** So weit darf eine Tür von der Straße weg sein */
    private static final int DOOR = 28;
    /** So weit holt ein Umweg um ein Spielerhaus aus */
    private static final int DETOUR = 48;
    private static final int APPROACH_WIDTH = 2;
    /** Ein Vorplatz endet, wo das Gelände stärker abweicht */
    private static final int FORECOURT_SLOPE = 3;
    /** So viele Blöcke gleicht ein Platz aus */
    private static final int MOST_UNEVEN = 4;
    /** Ab einem Zehntel Wasser gehört ein Stück zum Hafen */
    private static final int WADING = 10;
    /** Der Platz um die Glocke */
    static final int SQUARE = 5;
    static final String SQUARE_ID = "glockenplatz";

    private final Survey survey;
    private final Field field;
    private final Area area;
    /** Hier baut der Ort nicht: Spielerland mit Abstand und alles Unbekannte */
    private final Mask closed;
    /** Bauplätze, in denen kein Weg verlaufen darf */
    private final Mask lots;
    /** Hier steht oder kommt ein Stück einer Anlage. Nur Straßen führen hindurch */
    private final Mask stakes;
    /** Alle Felder, die Weg sind oder werden */
    private final Mask roads;
    /** Dasselbe für die Zugänge zu den Häusern. Ein neuer Zugang führt nie nur zu einem anderen, den es noch nicht gibt */
    private final Mask approaches;
    /** Felder der Wegstücke, die schon vergeben sind */
    private final Mask laid;
    private final List<Line> lines = new ArrayList<>();
    /** Zu jedem Vorplatz der Bauplatz dahinter */
    private final Map<Line, Fit> forecourts = new LinkedHashMap<>();
    private final List<Piece> drafted = new ArrayList<>();
    private final Map<Integer, Fit> fits = new LinkedHashMap<>();
    /** Wo der Plan eine Straße wollte und es keinen Weg gibt */
    private final List<String> gaps = new ArrayList<>();
    /** Zu jeder späteren Straße die, über die man von ihr aus zum Anfang des Orts kommt */
    private Map<String, String> toward;

    static Chart draw(Survey survey) {
        Chart chart = new Chart(survey);
        chart.markLots();
        chart.drawStreets();
        chart.fitLots();
        chart.drawApproaches();
        chart.level();
        chart.toward = chart.toward();
        return chart;
    }

    private Chart(Survey survey) {
        this.survey = survey;
        field = survey.field;
        area = field.area();
        closed = survey.homes.closed().copy();
        for (int z = area.minZ(); z <= area.maxZ(); z += 16) {
            for (int x = area.minX(); x <= area.maxX(); x += 16) {
                if (!field.knows(x, z)) {
                    closed.set(Area.of(x, z, 16, 16));
                }
            }
        }
        lots = new Mask(area);
        stakes = new Mask(area);
        roads = new Mask(area);
        approaches = new Mask(area);
        laid = new Mask(area);
        survey.laid.forEach(piece -> piece.cells().forEach(cell -> {
            laid.set(cell.x(), cell.z());
            roads.set(cell.x(), cell.z());
        }));
    }

    // ----------------------------------------------------------------- Straßen

    private void markLots() {
        survey.given.forEach(fit -> (isStaked(fit.lot()) ? stakes : lots).set(fit.area()));
        survey.layout.places().stream().filter(place -> !closed.any(place.area()))
            .forEach(place -> (place.spot() == Spot.ANLAGE ? stakes : lots).set(place.area()));
    }

    private void drawStreets() {
        TownLayout layout = survey.layout;
        lines.add(new Line(SQUARE_ID, 2 * SQUARE + 1, 0, List.of(new Point(layout.bellX(), layout.bellZ()))));
        // Was früher dran ist, gibt den Ton an: Spätere Straßen schließen daran an
        layout.streets().stream().sorted(Comparator.comparingInt(Street::phase)).forEach(street -> {
            List<Point> nodes = street.middle().stream().filter(node -> area.has(node.x(), node.z())).toList();
            repair(street, nodes).stream().filter(part -> part.size() > 1)
                .forEach(part -> lines.add(new Line(street.id(), street.width(), street.phase(), part)));
        });
        lines.forEach(line -> line.nodes().forEach(node -> brush(line.width(), node, (cell, away) -> {
            if (paves(cell.x(), cell.z())) {
                roads.set(cell.x(), cell.z());
            }
        })));
    }

    /** Wohnt inzwischen jemand auf der Straße, führt sie um ihn herum. Findet sich kein Weg, bleibt eine Lücke. */
    private List<List<Point>> repair(Street street, List<Point> nodes) {
        List<List<Point>> parts = new ArrayList<>();
        List<Point> part = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            int next = i;
            while (next < nodes.size() && isNearHome(nodes.get(next))) {
                next++;
            }
            if (nodes.subList(i, next).stream().allMatch(this::isStillOpen)) {
                part.addAll(nodes.subList(i, Math.min(next + 1, nodes.size())));
                i = next;
                continue;
            }
            if (part.isEmpty() || next == nodes.size()) {
                // Das Ende der Straße ist weg, davor hört sie einfach auf
                if (next < nodes.size()) {
                    gaps.add(street.name());
                }
            } else {
                List<Point> around = detour(part.getLast(), nodes.get(next));
                if (around.isEmpty()) {
                    gaps.add(street.name());
                    parts.add(part);
                    part = new ArrayList<>();
                } else {
                    part.addAll(around.subList(1, around.size() - 1));
                }
            }
            i = next - 1;
        }
        parts.add(part);
        return parts;
    }

    private List<Point> detour(Point from, Point to) {
        Area frame = new Area(Math.min(from.x(), to.x()), Math.min(from.z(), to.z()), Math.max(from.x(), to.x()), Math.max(from.z(), to.z()))
            .grown(DETOUR);
        Area inside = new Area(Math.max(frame.minX(), area.minX()), Math.max(frame.minZ(), area.minZ()), Math.min(frame.maxX(), area.maxX()),
            Math.min(frame.maxZ(), area.maxZ()));
        return Router.find(field, inside, from, (x, z) -> x == to.x() && z == to.z(), (x, z) -> {
            Area around = new Area(x, z, x, z).grown(1);
            return !closed.any(around) && !lots.any(around) && !field.wet(x, z) && !isStanding(x, z);
        });
    }

    /** Eine einzelne Fackel versperrt nichts, dort bleibt nur ihr Feld frei. */
    private boolean isNearHome(Point node) {
        return survey.homes.around().any(new Area(node.x(), node.z(), node.x(), node.z()).grown(1)) || !field.knows(node.x(), node.z());
    }

    /** Ein fertiger Weg neben einem Haus bleibt, bis jemand daraufbaut. Ein neuer hält Abstand. */
    private boolean isStillOpen(Point node) {
        return laid.get(node.x(), node.z()) && !survey.homes.built().get(node.x(), node.z());
    }

    /** Hier stand schon etwas, bevor der Ort kam, und es ist kein Weg. */
    private boolean isStanding(int x, int z) {
        return field.built(x, z);
    }

    /** Darf auf diesem Feld ein neuer Weg liegen? */
    private boolean paves(int x, int z) {
        return area.has(x, z) && !laid.get(x, z) && !closed.get(x, z) && !lots.get(x, z) && !isStanding(x, z)
            && (x != survey.layout.bellX() || z != survey.layout.bellZ());
    }

    private interface Brush {
        void cell(Point cell, double away);
    }

    private static void brush(int width, Point node, Brush brush) {
        int reach = width / 2 + 1;
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                if (Street.covers(width, dx, dz)) {
                    brush.cell(new Point(node.x() + dx, node.z() + dz), Street.away(width, dx, dz));
                }
            }
        }
    }

    // --------------------------------------------------------------- Bauplätze

    private void fitLots() {
        Set<Integer> given = new HashSet<>();
        survey.given.forEach(fit -> given.add(fit.lot()));
        for (Place place : survey.layout.places()) {
            if (!given.contains(place.id())) {
                fits.put(place.id(), fit(place));
            }
        }
    }

    /** Teil einer Anlage: Er steht genau dort, auch im Wasser und über einer Straße, und rückt nicht. */
    private Fit staked(Place place) {
        Fit fit = new Fit(place.id(), place.area(), place.side(), place.door(), 0, "");
        String why = refusal(place.area());
        return why.isEmpty() ? fit : fit.refused(why);
    }

    boolean isStaked(int lot) {
        return survey.layout.places().stream().anyMatch(place -> place.id() == lot && place.spot() == Spot.ANLAGE);
    }

    private Fit fit(Place place) {
        if (place.spot() == Spot.ANLAGE) {
            return staked(place);
        }
        Fit best = null;
        int missing = missing(place);
        for (int shift : SHIFTS) {
            int dx = place.side().dx == 0 ? shift : 0;
            int dz = place.side().dx == 0 ? 0 : shift;
            Fit fit = new Fit(place.id(), widened(place, missing).moved(dx, dz), place.side(),
                new Point(place.door().x() + dx, place.door().z() + dz), 0, "", place.garden());
            String why = obstacle(fit.area(), place.spot() == Spot.WASSERKANTE);
            if (why.isEmpty() && laid.any(fit.area())) {
                why = "Hier führt schon ein Weg durch";
            }
            if (why.isEmpty() && (shift != 0 || missing > 0) && (roads.any(fit.area()) || isPromised(fit))) {
                why = "Daneben ist kein Platz";
            }
            if (why.isEmpty()) {
                if (shift != 0 || missing > 0) {
                    lots.set(fit.area());
                }
                return fit;
            }
            best = best == null ? fit.refused(why) : best;
        }
        return best;
    }

    /** So viel fehlt einem Platz, der wie für ein Haus geschnitten ist, an der Straße. */
    private static int missing(Place place) {
        boolean alongX = place.side().dx == 0;
        int front = alongX ? place.area().width() : place.area().depth();
        int depth = alongX ? place.area().depth() : place.area().width();
        return place.spot() != Spot.WASSERKANTE && depth >= HOUSE_DEPTH ? Math.max(0, HOUSE_FRONT - front) : 0;
    }

    private static Area widened(Place place, int missing) {
        Area area = place.area();
        return place.side().dx == 0 ? new Area(area.minX(), area.minZ(), area.maxX() + missing, area.maxZ())
            : new Area(area.minX(), area.minZ(), area.maxX(), area.maxZ() + missing);
    }

    /** Überschneidet er sich mit einem anderen Bauplatz? */
    private boolean isPromised(Fit fit) {
        return survey.layout.places().stream().anyMatch(other -> other.id() != fit.lot() && other.area().meets(fit.area()))
            || fits.values().stream().anyMatch(other -> other.works() && other.area().meets(fit.area()))
            || survey.given.stream().anyMatch(other -> other.area().meets(fit.area()));
    }

    /** Warum der Ort hier nicht darf, egal wie das Gelände ist. */
    private String refusal(Area place) {
        if (place.minX() < area.minX() || place.minZ() < area.minZ() || place.maxX() > area.maxX() || place.maxZ() > area.maxZ()) {
            return "Der Platz liegt außerhalb des Orts";
        }
        if (survey.homes.closed().any(place)) {
            return survey.homes.built().any(place) ? "Hier hat jemand etwas gebaut" : "Hier wohnt jetzt jemand nebenan";
        }
        if (survey.spoilt.stream().anyMatch(place::meets)) {
            return "Hier ging es schon einmal nicht";
        }
        return place.cells().anyMatch(cell -> !field.knows(cell.x(), cell.z())) ? "Das Gelände ist noch unbekannt"
            : place.cells().anyMatch(cell -> isStanding(cell.x(), cell.z())) ? "Hier steht schon etwas" : "";
    }

    /** Warum hier nichts gebaut werden kann, leer wenn es geht. */
    String obstacle(Area place, boolean shore) {
        String refusal = refusal(place);
        if (!refusal.isEmpty()) {
            return refusal;
        }
        List<Integer> heights = new ArrayList<>();
        int wet = 0;
        int cracks = 0;
        for (int z = place.minZ(); z <= place.maxZ(); z++) {
            for (int x = place.minX(); x <= place.maxX(); x++) {
                if (field.wet(x, z)) {
                    wet++;
                } else if (field.cracked(x, z)) {
                    cracks++;
                } else {
                    heights.add(field.ground(x, z));
                }
            }
        }
        if (!shore && wet * 5 > place.width() * place.depth()) {
            return "Zu viel Wasser";
        }
        if (cracks * CRACKS > place.width() * place.depth()) {
            return "Hier ist eine Schlucht";
        }
        // Ein einzelner Stein macht noch keinen Hang
        heights.sort(null);
        int outliers = heights.size() / 20;
        return !heights.isEmpty() && heights.get(heights.size() - 1 - outliers) - heights.get(outliers) > STEEPEST ? "Zu steil" : "";
    }

    /** Von jeder Haustür zur nächsten Straße. */
    private void drawApproaches() {
        survey.given.stream().filter(fit -> !isStaked(fit.lot())).forEach(this::approach);
        for (Fit fit : List.copyOf(fits.values())) {
            if (fit.works() && !isStaked(fit.lot()) && !approach(fit)) {
                fits.put(fit.lot(), fit.refused("Kein Weg zur Tür"));
            }
        }
        Stream.concat(survey.given.stream(), List.copyOf(fits.values()).stream()).filter(fit -> fit.works() && !isStaked(fit.lot()))
            .forEach(this::forecourt);
    }

    /**
     * Der Zugang endet vor der Mitte des Platzes, die Haustür sitzt aber oft weiter links oder rechts. Wo keine Straße am Platz entlangführt,
     * bleibt deshalb ein Streifen vor ihm frei, sonst versperrt ein Baum oder eine Kante den Eingang.
     */
    private void forecourt(Fit fit) {
        List<Point> front = front(fit);
        int middle = Math.max(0, front.indexOf(outside(fit)));
        List<Point> open = new ArrayList<>();
        for (int turn : new int[] {-1, 1}) {
            for (int i = middle; i >= 0 && i < front.size(); i += turn) {
                Point cell = front.get(i);
                if (isWay(cell.x(), cell.z())) {
                    continue;
                }
                if (!paves(cell.x(), cell.z()) || stakes.get(cell.x(), cell.z()) || Math.abs(field.walk(cell.x(), cell.z())
                    - field.walk(front.get(middle).x(), front.get(middle).z())) > FORECOURT_SLOPE) {
                    break;
                }
                open.add(cell);
                approaches.set(cell.x(), cell.z());
            }
        }
        if (!open.isEmpty()) {
            Line line = new Line(forecourtId(fit), 1, 0, open);
            lines.add(line);
            forecourts.put(line, fit);
        }
    }

    /** Die Felder direkt vor der Straßenseite, entlang x oder z aufsteigend. */
    private static List<Point> front(Fit fit) {
        Area area = fit.area();
        return area.cells().filter(cell -> !area.has(cell.x() + fit.side().dx, cell.z() + fit.side().dz))
            .map(cell -> new Point(cell.x() + fit.side().dx, cell.z() + fit.side().dz))
            .sorted(Comparator.comparingInt((Point cell) -> cell.x()).thenComparingInt(Point::z)).toList();
    }

    /** Wie hoch man vor jedem Feld der Straßenseite steht. Wo noch kein Weg liegt, kommt ein Vorplatz hin, so hoch wie der Zugang. */
    List<Integer> curb(Fit fit) {
        return front(fit).stream().map(cell -> floor(cell).orElse(fit.floor())).toList();
    }

    private boolean approach(Fit fit) {
        Point door = outside(fit);
        if (roads.get(door.x(), door.z())) {
            return true;
        }
        List<Point> path = path(fit, door);
        if (path.isEmpty()) {
            return false;
        }
        lines.add(new Line(approachId(fit), APPROACH_WIDTH, 0, path));
        path.forEach(node -> brush(APPROACH_WIDTH, node, (cell, away) -> {
            if (paves(cell.x(), cell.z()) && !stakes.get(cell.x(), cell.z())) {
                approaches.set(cell.x(), cell.z());
            }
        }));
        return true;
    }

    private List<Point> path(Fit fit, Point door) {
        Area frame = new Area(Math.max(door.x() - DOOR, area.minX()), Math.max(door.z() - DOOR, area.minZ()),
            Math.min(door.x() + DOOR, area.maxX()), Math.min(door.z() + DOOR, area.maxZ()));
        if (!frame.has(door.x(), door.z()) || !field.knows(door.x(), door.z())) {
            return List.of();
        }
        return Router.find(field, frame, door, roads::get, (x, z) -> !closed.get(x, z) && !lots.get(x, z) && !stakes.get(x, z)
            && !field.wet(x, z) && !isStanding(x, z) && !fit.area().has(x, z));
    }

    /** Manche Plätze nennen als Tür die eigene Kante. Gemeint ist das Feld davor. */
    private static Point outside(Fit fit) {
        Point door = fit.door();
        while (fit.area().has(door.x(), door.z())) {
            door = new Point(door.x() + fit.side().dx, door.z() + fit.side().dz);
        }
        return door;
    }

    /** Für einen Platz, den der Ort selbst gefunden hat: die Seite, von der es am kürzesten zur Straße ist. */
    Optional<Fit> free(Area place) {
        if (isPlanned(place) || crossesWay(place)) {
            return Optional.empty();
        }
        Fit best = null;
        int least = Integer.MAX_VALUE;
        for (Side side : Side.values()) {
            Point door = new Point((place.minX() + place.maxX()) / 2, (place.minZ() + place.maxZ()) / 2);
            Fit fit = new Fit(0, place, side, door, 0, "");
            Point front = outside(fit);
            List<Point> path = path(fit, front);
            if (!path.isEmpty() && path.size() < least) {
                least = path.size();
                // Vom Weg bis zur Tür darf es nur so weit steigen, wie der Zugang lang ist
                Point end = path.getLast();
                int street = floor(end).orElse(field.walk(end.x(), end.z()));
                int climb = (path.size() - 1) / 2;
                best = new Fit(0, place, side, front, Math.clamp(field.walk(front.x(), front.z()), street - climb, street + climb), "");
            }
        }
        return Optional.ofNullable(best);
    }

    // ------------------------------------------------------------------- Höhen

    /** Ein Feld gehört zu dem Weg, dessen Mitte am nächsten ist. */
    private record Owner(int line, int node, double away) {
    }

    private void level() {
        Set<Point> nodes = new LinkedHashSet<>();
        lines.stream().filter(line -> !line.isForecourt()).forEach(line -> nodes.addAll(line.nodes()));
        Map<Point, Integer> fixed = new LinkedHashMap<>();
        survey.laid.forEach(piece -> piece.middle().forEach(spot -> fixed.put(new Point(spot.x(), spot.z()), spot.y())));
        survey.given.forEach(fit -> fixed.putIfAbsent(outside(fit), fit.floor()));
        // Eine Straße, die schon auf der Karte liegt, bleibt, wie sie ist
        nodes.stream().filter(node -> field.knows(node.x(), node.z()) && field.paved(node.x(), node.z()) && !field.wet(node.x(), node.z())
            && !field.built(node.x(), node.z())).forEach(node -> fixed.putIfAbsent(node, field.ground(node.x(), node.z())));
        Point bell = new Point(survey.layout.bellX(), survey.layout.bellZ());
        int square = fixed.getOrDefault(bell, wanted(bell));
        if (square != Slopes.UNKNOWN) {
            // Der Platz ist eben, auch wo Straßen einmünden
            nodes.stream().filter(node -> Math.hypot(node.x() - bell.x(), node.z() - bell.z()) <= SQUARE + 1)
                .forEach(node -> fixed.putIfAbsent(node, square));
        }
        lines.stream().filter(Line::closes).forEach(line -> flatten(line.nodes(), fixed));
        nodes.addAll(fixed.keySet());
        List<Point> all = List.copyOf(nodes);
        int[] solved = new Slopes(all).solve(all.stream().mapToInt(this::wanted).toArray(),
            all.stream().mapToInt(point -> fixed.getOrDefault(point, Slopes.UNKNOWN)).toArray());
        Map<Point, Integer> heights = new LinkedHashMap<>();
        for (int i = 0; i < solved.length; i++) {
            heights.put(all.get(i), solved[i]);
        }
        Map<Point, Owner> owners = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            for (int j = 0; j < line.nodes().size() && !line.isForecourt(); j++) {
                Owner owner = new Owner(i, j, 0);
                brush(line.width(), line.nodes().get(j), (cell, away) -> {
                    if (paves(cell.x(), cell.z()) && !(line.isApproach() && stakes.get(cell.x(), cell.z()))
                        && heights.get(line.nodes().get(owner.node)) != Slopes.UNKNOWN) {
                        owners.merge(cell, new Owner(owner.line, owner.node, away), (old, now) -> now.away < old.away ? now : old);
                    }
                });
            }
        }
        forecourts.forEach((line, fit) -> level(line, fit, heights, owners));
        cut(owners, heights);
        fits.replaceAll((lot, fit) -> !fit.works() ? fit
            : fit.onFloor(isStaked(lot) ? stakedFloor(fit, heights, owners) : floor(outside(fit), heights, owners)));
        joinAtTheWater();
    }

    /** Ein Vorplatz liegt so hoch wie das Stück Weg, an das er anschließt. */
    private void level(Line forecourt, Fit fit, Map<Point, Integer> heights, Map<Point, Owner> owners) {
        List<Point> front = front(fit);
        int middle = Math.max(0, front.indexOf(outside(fit)));
        for (int turn : new int[] {-1, 1}) {
            int height = floor(front.get(middle), heights, owners);
            for (int i = middle; i >= 0 && i < front.size(); i += turn) {
                Point cell = front.get(i);
                int node = forecourt.nodes().indexOf(cell);
                if (node < 0) {
                    height = isWay(cell.x(), cell.z()) ? floor(cell, heights, owners) : height;
                } else if (!owners.containsKey(cell)) {
                    heights.put(cell, height);
                    owners.put(cell, new Owner(lines.indexOf(forecourt), node, 0));
                }
            }
        }
    }

    /**
     * Ein Platz ist eben, wenn das Gelände es hergibt. Sonst bekäme jede Seite ihre eigene Höhe, und der Markt in der Mitte läge zu keiner
     * richtig.
     */
    private void flatten(List<Point> ring, Map<Point, Integer> fixed) {
        int[] ground = ring.stream().mapToInt(this::wanted).filter(height -> height != Slopes.UNKNOWN).sorted().toArray();
        if (ground.length == 0 || ground[ground.length - 1] - ground[0] > MOST_UNEVEN) {
            return;
        }
        int height = ground[ground.length / 2];
        // Liegt daneben schon ein Weg in anderer Höhe, gäbe es dort eine Kante
        boolean reachable = fixed.entrySet().stream().allMatch(entry -> ring.stream().allMatch(node ->
            Math.hypot(node.x() - entry.getKey().x(), node.z() - entry.getKey().z()) >= 2 * Math.abs(entry.getValue() - height)));
        if (reachable) {
            ring.forEach(node -> fixed.putIfAbsent(node, height));
        }
    }

    /** Die Straße, die hindurchführt oder davor liegt, gibt die Höhe vor. Ohne Straße zählt der Boden. */
    private int stakedFloor(Fit fit, Map<Point, Integer> heights, Map<Point, Owner> owners) {
        List<Integer> crossing = new ArrayList<>();
        fit.area().cells().filter(cell -> roads.get(cell.x(), cell.z())).forEach(cell -> crossing.add(floor(cell, heights, owners)));
        Point front = outside(fit);
        if (crossing.isEmpty() && roads.get(front.x(), front.z())) {
            return floor(front, heights, owners);
        }
        int[] levels = crossing.isEmpty() ? fit.area().cells().mapToInt(cell -> field.walk(cell.x(), cell.z())).toArray()
            : crossing.stream().mapToInt(Integer::intValue).toArray();
        Arrays.sort(levels);
        return levels[levels.length / 2];
    }

    /** Kai, Anleger und Mole gehen ineinander über, also liegt alles, was sich im Wasser berührt, auf einer Höhe. */
    private void joinAtTheWater() {
        List<Fit> open = new ArrayList<>(Stream.concat(survey.given.stream(), fits.values().stream())
            .filter(fit -> fit.works() && isStaked(fit.lot()) && isInTheWater(fit.area())).toList());
        while (!open.isEmpty()) {
            List<Fit> group = new ArrayList<>(List.of(open.removeFirst()));
            for (int i = 0; i < group.size(); i++) {
                Area near = group.get(i).area().grown(1);
                List<Fit> joined = open.stream().filter(fit -> fit.area().meets(near)).toList();
                open.removeAll(joined);
                group.addAll(joined);
            }
            // Was schon steht, gilt, sonst die Straße am Kai
            List<Fit> leading = Stream.<Predicate<Fit>>of(fit -> !fits.containsKey(fit.lot()), fit -> isWay(outside(fit).x(), outside(fit).z()),
                fit -> true).map(rule -> group.stream().filter(rule).toList()).filter(some -> !some.isEmpty()).findFirst().orElseThrow();
            int[] floors = leading.stream().mapToInt(Fit::floor).sorted().toArray();
            int floor = floors[(floors.length - 1) / 2];
            group.stream().filter(fit -> fits.containsKey(fit.lot())).forEach(fit -> fits.put(fit.lot(), fit.onFloor(floor)));
        }
    }

    private boolean isInTheWater(Area place) {
        return place.cells().filter(cell -> field.wet(cell.x(), cell.z())).count() * WADING >= place.width() * place.depth();
    }

    /** Der Boden rund um eine Stelle, ohne Ausreißer. */
    private int wanted(Point node) {
        int[] ground = new int[25];
        int count = 0;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (area.has(node.x() + dx, node.z() + dz) && field.knows(node.x() + dx, node.z() + dz)
                    && !field.built(node.x() + dx, node.z() + dz)) {
                    ground[count++] = field.walk(node.x() + dx, node.z() + dz);
                }
            }
        }
        Arrays.sort(ground, 0, count);
        return count == 0 ? Slopes.UNKNOWN : ground[count / 2];
    }

    /** Teilt alles Neue in Stücke. */
    private void cut(Map<Point, Owner> owners, Map<Point, Integer> heights) {
        Map<Integer, Map<Integer, List<Tile>>> cells = new LinkedHashMap<>();
        owners.forEach((cell, owner) -> cells.computeIfAbsent(owner.line, any -> new LinkedHashMap<>())
            .computeIfAbsent(owner.node, any -> new ArrayList<>())
            .add(new Tile(cell.x(), heights.get(lines.get(owner.line).nodes().get(owner.node)), cell.z())));
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            Map<Integer, List<Tile>> own = cells.getOrDefault(i, Map.of());
            List<Tile> middle = new ArrayList<>();
            List<Tile> all = new ArrayList<>();
            for (int j = 0; j < line.nodes().size(); j++) {
                Point node = line.nodes().get(j);
                List<Tile> here = own.getOrDefault(j, List.of());
                if (!here.isEmpty()) {
                    middle.add(new Tile(node.x(), heights.get(node), node.z()));
                    all.addAll(here);
                }
                boolean full = middle.size() >= Piece.LONGEST || here.isEmpty() || j == line.nodes().size() - 1;
                if (full && !all.isEmpty()) {
                    drafted.add(new Piece(0, line.id(), line.width(), line.phase(), middle, all));
                    middle = new ArrayList<>();
                    all = new ArrayList<>();
                }
            }
        }
    }

    private int floor(Point door, Map<Point, Integer> heights, Map<Point, Owner> owners) {
        Owner owner = owners.get(door);
        if (owner != null) {
            return heights.get(lines.get(owner.line).nodes().get(owner.node));
        }
        return floor(door).orElse(field.walk(door.x(), door.z()));
    }

    /** Höhe des Wegs an dieser Stelle, leer wenn dort keiner ist. */
    private Optional<Integer> floor(Point door) {
        return Stream.concat(survey.laid.stream(), drafted.stream()).flatMap(piece -> piece.cells().stream())
            .filter(cell -> cell.x() == door.x() && cell.z() == door.z()).map(Tile::y).findFirst();
    }

    // --------------------------------------------------------------- Ergebnisse

    Survey survey() {
        return survey;
    }

    Field field() {
        return field;
    }

    Mask closed() {
        return closed;
    }

    /** Ist hier etwas Bestimmtes vorgesehen, ein Haus oder ein Stück einer Anlage? */
    boolean isPlanned(Area place) {
        return lots.any(place) || stakes.any(place);
    }

    /** Liegt hier ein Weg, oder kommt einer hin? */
    boolean isWay(int x, int z) {
        return roads.get(x, z) || approaches.get(x, z);
    }

    /** Alle Wege samt den Zugängen, auch die, die erst noch kommen. */
    Mask ways() {
        Mask ways = roads.copy();
        ways.set(approaches);
        return ways;
    }

    /** Die Straßen darauf, auch die, die erst noch kommen. */
    List<Parcel.Way> ways(Area place) {
        return place.cells().filter(cell -> roads.get(cell.x(), cell.z())).map(cell -> new Parcel.Way(cell.x(), cell.z())).toList();
    }

    boolean crossesWay(Area place) {
        return roads.any(place) || approaches.any(place);
    }

    /** Höchstens eine Stufe. */
    boolean isEven(Area place) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int z = place.minZ(); z <= place.maxZ(); z++) {
            for (int x = place.minX(); x <= place.maxX(); x++) {
                low = Math.min(low, field.walk(x, z));
                high = Math.max(high, field.walk(x, z));
            }
        }
        return high - low <= 1;
    }

    /** Noch nicht vergebene Stücke in der Reihenfolge, in der sie entstehen sollen. */
    List<Piece> drafted() {
        return List.copyOf(drafted);
    }

    Optional<Fit> fit(int lot) {
        return Optional.ofNullable(fits.get(lot));
    }

    List<Fit> fits() {
        return List.copyOf(fits.values());
    }

    List<String> gaps() {
        return List.copyOf(gaps);
    }

    /** Die Straße, an der dieser Platz liegt, und alle, die es braucht, um von dort zum Anfang des Orts zu kommen. */
    Set<String> streets(Fit fit) {
        if (isStaked(fit.lot())) {
            // Ein Stück Wall macht noch keine Gasse auf, ein Tor schon
            Area near = fit.area().grown(1);
            return lines.stream().filter(line -> !line.isApproach() && line.nodes().stream().anyMatch(node -> near.has(node.x(), node.z())))
                .flatMap(line -> home(line.id()).stream()).collect(Collectors.toCollection(LinkedHashSet::new));
        }
        Point end = lines.stream().filter(line -> line.id().equals(approachId(fit))).findFirst().map(line -> line.nodes().getLast())
            .orElseGet(() -> outside(fit));
        return lines.stream().filter(line -> !line.isApproach()).min(Comparator.comparingDouble(line -> distance(line, List.of(end))))
            .map(line -> home(line.id())).orElse(Set.of());
    }

    private Set<String> home(String street) {
        Set<String> found = new LinkedHashSet<>();
        for (String at = street; at != null && found.add(at); at = toward.get(at)) {
            // Jede führt zur nächsten
        }
        return found;
    }

    private Map<String, String> toward() {
        List<Line> known = new ArrayList<>(lines.stream().filter(line -> !line.isApproach() && line.phase() == 0).toList());
        List<Line> open = new ArrayList<>(lines.stream().filter(line -> !line.isApproach() && line.phase() > 0).toList());
        Map<String, String> toward = new LinkedHashMap<>();
        for (int i = 0; i < known.size(); i++) {
            Line from = known.get(i);
            List<Line> joined = open.stream()
                .filter(line -> distance(line, from.nodes()) <= (line.width() + from.width()) / 2.0 + 2).toList();
            open.removeAll(joined);
            known.addAll(joined);
            joined.stream().filter(line -> !line.id().equals(from.id())).forEach(line -> toward.putIfAbsent(line.id(), from.id()));
        }
        return toward;
    }

    private static double distance(Line line, List<Point> to) {
        double best = Double.MAX_VALUE;
        for (Point node : line.nodes()) {
            for (Point point : to) {
                best = Math.min(best, Math.hypot(node.x() - point.x(), node.z() - point.z()));
            }
        }
        return best;
    }

    static String approachId(Fit fit) {
        return Line.APPROACH + name(fit);
    }

    static String forecourtId(Fit fit) {
        return Line.FORECOURT + name(fit);
    }

    private static String name(Fit fit) {
        return fit.lot() == 0 ? fit.area().minX() + "_" + fit.area().minZ() : String.valueOf(fit.lot());
    }
}
