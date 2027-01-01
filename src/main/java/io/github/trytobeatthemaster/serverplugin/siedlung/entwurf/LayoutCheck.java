package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.DraftCheck.Finding;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.DraftCheck.Kind;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Place;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Street;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Craft;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Intent;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.TownPlan;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Prüft den Zielplan, also ob Straßen, Bauplätze und Anlagen zueinander passen. {@link DraftCheck} prüft die Vorhaben dazu. Was das Gelände
 * hergibt, zeigt erst die Karte.
 */
public final class LayoutCheck {

    /** So weit von der Platzkante gilt ein Haus noch als seine Wand */
    private static final int WALL = 3;
    /** So viel von einer Seite muss bebaut sein, damit sie geschlossen wirkt */
    private static final double FRAMED = 0.6;
    /** So weit darf die Straße neben der Mitte eines Tors liegen */
    private static final int OFF_CENTRE = 1;

    private final TownLayout layout;
    private final TownPlan plan;
    private final Map<Integer, Work> works = new LinkedHashMap<>();
    private final Map<String, Set<Point>> ways = new LinkedHashMap<>();
    private final List<Finding> findings = new ArrayList<>();

    private LayoutCheck(TownLayout layout, TownPlan plan, Catalog catalog) {
        this.layout = layout;
        this.plan = plan;
        layout.streets().forEach(street -> ways.put(street.id(), street.cells()));
        for (Place place : layout.places()) {
            intent(place).flatMap(intent -> catalog.find(intent.work())).ifPresent(work -> works.put(place.id(), work));
        }
    }

    /** Abgelehnt ist er, sobald ein Befund das sagt. Alles andere sind Hinweise, damit baut der Ort trotzdem. */
    public static List<Finding> check(TownLayout layout, TownPlan plan, Catalog catalog) {
        LayoutCheck check = new LayoutCheck(layout, plan, catalog);
        check.numbers();
        check.ground();
        check.streets();
        check.intents();
        check.gates();
        check.walls();
        check.squares();
        return List.copyOf(check.findings);
    }

    public static boolean accepts(List<Finding> findings) {
        return findings.stream().noneMatch(finding -> finding.kind() == Kind.ABGELEHNT);
    }

    private Optional<Intent> intent(Place place) {
        return plan.intents().stream().filter(intent -> intent.id().equals(place.intent())).findFirst();
    }

    private void numbers() {
        doubles(layout.places(), Place::id).forEach(id -> no("Bauplatz " + id + " gibt es zweimal"));
        doubles(layout.streets(), Street::id).forEach(id -> no("Straße " + id + " gibt es zweimal"));
    }

    private static <T, K> Set<K> doubles(Collection<T> all, Function<T, K> key) {
        Set<K> seen = new HashSet<>();
        return all.stream().map(key).filter(id -> !seen.add(id)).collect(Collectors.toSet());
    }

    /** Jeder Fleck gehört höchstens einem. */
    private void ground() {
        List<Place> places = layout.places();
        for (int i = 0; i < places.size(); i++) {
            Place place = places.get(i);
            places.subList(i + 1, places.size()).stream().filter(other -> other.area().meets(place.area()))
                .forEach(other -> no("Bauplatz " + place.id() + " und " + other.id() + " überschneiden sich"));
            if (layout.reserved().stream().anyMatch(place.area()::meets)) {
                no("Bauplatz " + place.id() + " liegt auf dem Bauland für Spieler");
            }
            if (place.area().has(layout.bellX(), layout.bellZ())) {
                no("Bauplatz " + place.id() + " liegt auf der Glocke");
            }
            if (place.spot() != Spot.ANLAGE && !isBefore(place)) {
                hint("Bauplatz " + place.id() + ": Die Tür liegt nicht an der Straßenseite");
            }
        }
    }

    /** Liegt die Tür vor der Seite, die der Plan nennt, oder auf ihrer Kante? */
    private static boolean isBefore(Place place) {
        Side side = place.side();
        int ahead = side.dx == 0 ? side.dz > 0 ? place.door().z() - place.area().maxZ() : place.area().minZ() - place.door().z()
            : side.dx > 0 ? place.door().x() - place.area().maxX() : place.area().minX() - place.door().x();
        return ahead == 0 || ahead == 1;
    }

    /** Durch ein Haus führt keine Straße, durch ein Tor schon. Ein Markt darf mitten auf der Kreuzung liegen. */
    private void streets() {
        for (Street street : layout.streets()) {
            List<Point> middle = street.middle();
            for (Place place : layout.places()) {
                if (place.spot() == Spot.ANLAGE) {
                    continue;
                }
                boolean market = works.containsKey(place.id()) && works.get(place.id()).craft() == Craft.MARKT;
                if (!market && middle.stream().anyMatch(node -> place.area().has(node.x(), node.z()))) {
                    no(street.name() + " führt mitten durch Bauplatz " + place.id());
                } else if (ways.get(street.id()).stream().anyMatch(cell -> place.area().has(cell.x(), cell.z()))) {
                    hint(street.name() + " wird an Bauplatz " + place.id() + " schmaler");
                }
            }
        }
    }

    /** Was von Anfang an steht, braucht seinen Platz. Für alles andere findet der Ort notfalls selbst einen, nur nicht für Anlagen. */
    private void intents() {
        for (Intent intent : plan.intents()) {
            List<Place> lots = layout.places().stream().filter(place -> place.intent().equals(intent.id())).toList();
            Work work = lots.stream().map(lot -> works.get(lot.id())).filter(found -> found != null).findFirst().orElse(null);
            boolean staked = work != null && work.staked();
            if (intent.phase() == 0 && lots.size() < intent.count()) {
                no(intent.id() + ": " + lots.size() + " statt " + intent.count() + " Bauplätze, und das soll von Anfang an stehen");
            } else if (staked && lots.size() < intent.count()) {
                hint(intent.id() + ": nur " + lots.size() + " von " + intent.count() + " Stellen im Plan, der Rest ruht");
            }
            lots.stream().filter(lot -> staked && lot.spot() != Spot.ANLAGE)
                .forEach(lot -> no("Bauplatz " + lot.id() + ": " + work.id() + " braucht die Lage anlage"));
        }
        layout.places().stream().filter(place -> !place.intent().isEmpty() && intent(place).isEmpty())
            .forEach(place -> hint("Bauplatz " + place.id() + ": Vorhaben " + place.intent() + " gibt es nicht"));
    }

    /** Ein Tor steht über einer Straße, sie geht gerade und in der Mitte hindurch. */
    private void gates() {
        for (Place place : layout.places()) {
            Work work = works.get(place.id());
            if (work == null || !work.id().equals("landtor")) {
                continue;
            }
            Area area = place.area();
            boolean north = place.side().dx == 0;
            Street through = layout.streets().stream().filter(street -> passes(ways.get(street.id()), area, north)).findFirst().orElse(null);
            if (through == null) {
                no("Tor " + place.id() + ": Keine Straße führt hindurch");
                continue;
            }
            int middle = north ? (area.minX() + area.maxX()) / 2 : (area.minZ() + area.maxZ()) / 2;
            if (through.middle().stream().filter(node -> area.has(node.x(), node.z()))
                .anyMatch(node -> Math.abs((north ? node.x() : node.z()) - middle) > OFF_CENTRE)) {
                hint("Tor " + place.id() + ": " + through.name() + " geht nicht gerade durch die Mitte");
            }
        }
    }

    /** Kommt die Straße auf der einen Seite hinein und auf der anderen wieder heraus? */
    private static boolean passes(Set<Point> way, Area area, boolean north) {
        boolean in = false;
        boolean out = false;
        for (Point cell : way) {
            if (area.has(cell.x(), cell.z())) {
                in |= north ? cell.z() == area.minZ() : cell.x() == area.minX();
                out |= north ? cell.z() == area.maxZ() : cell.x() == area.maxX();
            }
        }
        return in && out;
    }

    /** Ein Stück Wall schließt an beiden Enden an. Am Wasser darf es enden, das steht hier nicht, deshalb nur ein Hinweis. */
    private void walls() {
        List<Place> ring = layout.places().stream().filter(place -> works.containsKey(place.id()) && works.get(place.id()).staked()
            && works.get(place.id()).craft() == Craft.MAUER).toList();
        List<Integer> loose = ring.stream().filter(place -> works.get(place.id()).id().equals("wallstueck")).filter(place -> ends(place.area())
            .anyMatch(end -> ring.stream().noneMatch(other -> other != place && other.area().meets(end)))).map(Place::id).toList();
        if (!loose.isEmpty()) {
            hint("Der Wall ist offen bei Bauplatz " + loose.stream().map(String::valueOf).collect(Collectors.joining(", ")));
        }
        ring.stream().filter(place -> works.get(place.id()).id().equals("wallstueck")).forEach(place -> layout.streets().stream()
            .filter(street -> street.middle().stream().anyMatch(node -> place.area().has(node.x(), node.z())))
            .forEach(street -> hint(street.name() + " führt ohne Tor durch den Wall bei Bauplatz " + place.id())));
    }

    /** Die Felder gleich hinter den beiden schmalen Seiten. */
    private static Stream<Area> ends(Area area) {
        return area.width() >= area.depth()
            ? Stream.of(new Area(area.minX() - 1, area.minZ(), area.minX() - 1, area.maxZ()),
                new Area(area.maxX() + 1, area.minZ(), area.maxX() + 1, area.maxZ()))
            : Stream.of(new Area(area.minX(), area.minZ() - 1, area.maxX(), area.minZ() - 1),
                new Area(area.minX(), area.maxZ() + 1, area.maxX(), area.maxZ() + 1));
    }

    private void squares() {
        layout.streets().stream().filter(Street::closes).forEach(square -> {
            Set<Side> framed = framed(layout, square);
            if (framed.size() < 3) {
                hint(square.name() + ": nur auf " + framed.size() + " von 4 Seiten stehen Häuser");
            }
        });
    }

    /** Auf welchen Seiten eines Platzes, um den eine Straße herumführt, schließen Häuser ihn ab? */
    static Set<Side> framed(TownLayout layout, Street square) {
        Set<Point> way = square.cells();
        Area all = new Area(way.stream().mapToInt(Point::x).min().orElseThrow(), way.stream().mapToInt(Point::z).min().orElseThrow(),
            way.stream().mapToInt(Point::x).max().orElseThrow(), way.stream().mapToInt(Point::z).max().orElseThrow());
        List<Area> houses = layout.places().stream().filter(place -> place.spot() != Spot.ANLAGE).map(Place::area).toList();
        Set<Side> framed = EnumSet.noneOf(Side.class);
        for (Side side : Side.values()) {
            boolean alongX = side.dx == 0;
            int length = alongX ? all.width() : all.depth();
            int closed = 0;
            for (int i = 0; i < length; i++) {
                int x = alongX ? all.minX() + i : side.dx > 0 ? all.maxX() + 1 : all.minX() - WALL;
                int z = alongX ? side.dz > 0 ? all.maxZ() + 1 : all.minZ() - WALL : all.minZ() + i;
                Area beside = Area.of(x, z, alongX ? 1 : WALL, alongX ? WALL : 1);
                closed += houses.stream().anyMatch(beside::meets) ? 1 : 0;
            }
            if (closed >= FRAMED * length) {
                framed.add(side);
            }
        }
        return framed;
    }

    private void no(String text) {
        findings.add(new Finding(Kind.ABGELEHNT, text));
    }

    private void hint(String text) {
        findings.add(new Finding(Kind.HINWEIS, text));
    }
}
