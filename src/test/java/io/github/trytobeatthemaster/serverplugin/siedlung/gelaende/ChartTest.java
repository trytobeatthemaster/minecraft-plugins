package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.trytobeatthemaster.serverplugin.hausbau.Garden;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Place;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Street;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Chart.Survey;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Patch.Column;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Piece.Tile;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Sample.Ground;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ChartTest {

    private static final Chart UNTOUCHED = Chart.draw(Sample.untouched());

    @Test
    void everyLotFitsOrSaysWhyNot() {
        assertEquals(Sample.LAYOUT.places().size(), UNTOUCHED.fits().size());
        long works = UNTOUCHED.fits().stream().filter(Fit::works).count();
        UNTOUCHED.fits().stream().filter(fit -> !fit.works())
            .forEach(fit -> System.out.println("Bauplatz " + fit.lot() + ": " + fit.why() + " " + fit.area()));
        assertTrue(works * 10 >= UNTOUCHED.fits().size() * 9, works + " von " + UNTOUCHED.fits().size());
    }

    @Test
    void lotsNeverOverlapOrLieOnTheRoad() {
        List<Fit> fits = UNTOUCHED.fits().stream().filter(Fit::works).toList();
        for (Fit fit : fits) {
            assertTrue(UNTOUCHED.isStaked(fit.lot()) || !UNTOUCHED.crossesWay(fit.area()), "Straße durch Bauplatz " + fit.lot());
            fits.stream().filter(other -> other != fit)
                .forEach(other -> assertFalse(fit.area().meets(other.area()), fit.lot() + " und " + other.lot()));
        }
    }

    @Test
    void sameSurveySameChart() {
        Chart again = Chart.draw(Sample.untouched());
        assertEquals(UNTOUCHED.fits(), again.fits());
        assertEquals(UNTOUCHED.drafted(), again.drafted());
        assertEquals(UNTOUCHED.gaps(), again.gaps());
    }

    @Test
    void roadsClimbGently() {
        assertGentle(UNTOUCHED.drafted());
        assertTrue(UNTOUCHED.drafted().stream().allMatch(piece -> piece.middle().size() <= Piece.LONGEST));
        assertEquals(List.of(), UNTOUCHED.gaps());
    }

    /** Kein Feld doppelt, nie mehr als eine Stufe zum nächsten Feld und in der Mitte höchstens eine Stufe auf zwei Schritte. */
    static void assertGentle(List<Piece> pieces) {
        Map<Point, Integer> heights = new HashMap<>();
        for (Piece piece : pieces) {
            for (Tile cell : piece.cells()) {
                assertEquals(null, heights.put(new Point(cell.x(), cell.z()), cell.y()), "Doppelt: " + cell);
            }
            for (int i = 2; i < piece.middle().size(); i++) {
                int climb = Math.abs(piece.middle().get(i).y() - piece.middle().get(i - 2).y());
                assertTrue(climb <= 1, piece.line() + " zu steil bei " + piece.middle().get(i));
            }
        }
        heights.forEach((at, height) -> {
            for (int[] step : new int[][] {{1, 0}, {0, 1}}) {
                Integer beside = heights.get(new Point(at.x() + step[0], at.z() + step[1]));
                assertTrue(beside == null || Math.abs(beside - height) <= 1, "Kante bei " + at + ": " + height + " neben " + beside);
            }
        });
    }

    @Test
    void theTownNeverBuildsWhereSomeoneLives() {
        Area area = Sample.FIELD.area();
        Random random = new Random(7);
        for (int round = 0; round < 5; round++) {
            Mask placed = new Mask(area);
            Mask furnished = new Mask(area);
            for (int i = 0; i < 30; i++) {
                Area house = Area.of(random.nextInt(area.minX(), area.maxX() - 16), random.nextInt(area.minZ(), area.maxZ() - 16),
                    random.nextInt(4, 16), random.nextInt(4, 16));
                placed.set(house);
                furnished.set(house.minX(), house.minZ());
            }
            Homes homes = Homes.find(placed, new Mask(area), furnished);
            Chart chart = Chart.draw(new Survey(Sample.LAYOUT, Sample.FIELD, homes, List.of(), List.of()));
            assertEquals(Sample.LAYOUT.places().size(), chart.fits().size());
            chart.fits().stream().filter(Fit::works).forEach(fit -> assertFalse(homes.closed().any(fit.area()), "Bauplatz " + fit.lot()));
            chart.drafted().forEach(piece -> piece.cells()
                .forEach(cell -> assertFalse(homes.closed().get(cell.x(), cell.z()), piece.line() + " bei " + cell)));
            assertGentle(chart.drafted());
        }
    }

    @Test
    void aRoadLeadsAroundAHouse() {
        TownLayout layout = straight();
        Field field = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> Sample.meadow(64));
        Mask placed = new Mask(field.area());
        placed.set(Area.of(90, 44, 8, 8));
        Homes homes = Homes.find(placed, new Mask(field.area()), placed);
        Chart chart = Chart.draw(new Survey(layout, field, homes, List.of(), List.of()));
        assertEquals(List.of(), chart.gaps());
        assertConnected(chart.drafted());
        assertTrue(chart.isWay(150, 48));
        assertFalse(chart.isWay(94, 48));
    }

    @Test
    void aFinishedRoadStaysUntilSomeoneBuildsOnIt() {
        TownLayout layout = straight();
        Field field = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> Sample.meadow(64));
        Chart first = Chart.draw(new Survey(layout, field, Sample.nobody(field), List.of(), List.of()));
        List<Piece> laid = first.drafted();
        Mask beside = new Mask(field.area());
        beside.set(Area.of(90, 52, 8, 8));
        Chart second = Chart.draw(new Survey(layout, field, Homes.find(beside, new Mask(field.area()), beside), laid, List.of()));
        assertEquals(List.of(), second.drafted(), "Das Haus steht nur daneben");
        Mask on = new Mask(field.area());
        on.set(Area.of(90, 44, 8, 8));
        Chart third = Chart.draw(new Survey(layout, field, Homes.find(on, new Mask(field.area()), on), laid, List.of()));
        assertFalse(third.drafted().isEmpty(), "Jetzt braucht es einen Umweg");
        assertEquals(List.of(), third.gaps());
    }

    /** Solange dort eine Fackel stand, führte ein Umweg über den Bauplatz. */
    @Test
    void aLotNeverSwallowsARoad() {
        Fit fit = UNTOUCHED.fits().stream().filter(Fit::works).findFirst().orElseThrow();
        Area lot = fit.area();
        List<Tile> across = IntStream.rangeClosed(lot.minX(), lot.maxX())
            .mapToObj(x -> new Tile(x, fit.floor(), (lot.minZ() + lot.maxZ()) / 2)).toList();
        Piece piece = new Piece(Allotment.FIRST_PATH, "umweg", 1, 0, across, across);
        Chart chart = Chart.draw(new Survey(Sample.LAYOUT, Sample.FIELD, Sample.nobody(Sample.FIELD), List.of(piece), List.of()));
        assertEquals("Hier führt schon ein Weg durch", chart.fit(fit.lot()).orElseThrow().why());
    }

    /** Steiler als sonst erlaubt, aber es ist nun einmal schon da. */
    @Test
    void aRoadFromTheMapStaysAsItIs() {
        Field field = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> new Column(64 + Math.clamp(x - 80, 0, 6), Patch.DRY, Terrain.Ground.WIESE,
            Math.abs(z - 48) <= 2 ? Patch.Surface.BELAG : Patch.Surface.GEWACHSEN, false, false));
        Chart chart = Chart.draw(new Survey(straight(), field, Sample.nobody(field), List.of(), List.of()));
        chart.drafted().stream().filter(piece -> !piece.line().equals(Chart.SQUARE_ID)).flatMap(piece -> piece.middle().stream())
            .forEach(cell -> assertEquals(field.ground(cell.x(), cell.z()), cell.y()));
    }

    @Test
    void anUnknownPlaceIsClosed() {
        Field field = Field.around(Area.of(0, 0, 160, 96));
        Chart chart = Chart.draw(new Survey(straight(), field, Sample.nobody(field), List.of(), List.of()));
        assertEquals(List.of(), chart.drafted());
        assertTrue(chart.closed().get(50, 50));
        assertEquals("Das Gelände ist noch unbekannt", chart.obstacle(Area.of(10, 10, 5, 5), false));
    }

    private static String lot(Area area, Ground ground) {
        TownLayout street = straight();
        Place place = new Place(1, area, Side.SOUTH, new Point(area.minX() + area.width() / 2, area.maxZ() + 1), Spot.ZEILE, "");
        TownLayout layout = new TownLayout(street.bellX(), street.bellZ(), street.streets(), List.of(place), List.of(), List.of());
        Field field = Sample.field(Area.of(0, 0, 160, 96), ground);
        Fit fit = Chart.draw(new Survey(layout, field, Sample.nobody(field), List.of(), List.of())).fit(1).orElseThrow();
        return fit.works() ? fit.area().width() + "x" + fit.area().depth() : fit.why();
    }

    /** In 6 Blöcken Breite hat kein Haus Platz, für einen Brunnen reichen 5. */
    @Test
    void aNarrowLotGrowsUntilAHouseFits() {
        assertEquals("7x10", lot(Area.of(60, 36, 6, 10), (x, z) -> Sample.meadow(64)));
        assertEquals("8x10", lot(Area.of(60, 36, 8, 10), (x, z) -> Sample.meadow(64)));
        assertEquals("5x5", lot(Area.of(60, 41, 5, 5), (x, z) -> Sample.meadow(64)));
    }

    @Test
    void aCrackIsClosedButNobodyBuildsOnACliff() {
        Area area = Area.of(60, 36, 9, 10);
        assertEquals("9x10", lot(area, (x, z) -> Sample.meadow(x + z > 101 && x + z < 105 ? 53 : 64)));
        assertEquals("Hier ist eine Schlucht", lot(area, (x, z) -> Sample.meadow(z < 42 && z > 35 ? 53 : 64)));
        assertEquals("Zu steil", lot(area, (x, z) -> Sample.meadow(z < 42 ? 53 : 64)));
    }

    /** Ein Wall quer über die Straße und ins Wasser: Die Straße bleibt, und niemand braucht einen Weg zu ihm. */
    @Test
    void aStakedPartNeverMovesOrBlocksARoad() {
        TownLayout street = straight();
        Area wall = Area.of(90, 30, 5, 30);
        Place place = new Place(1, wall, Side.WEST, new Point(89, 45), Spot.ANLAGE, "");
        TownLayout layout = new TownLayout(street.bellX(), street.bellZ(), street.streets(), List.of(place), List.of(), List.of());
        Field field = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> Sample.meadow(z < 40 && z > 36 ? 53 : 64));
        Chart chart = Chart.draw(new Survey(layout, field, Sample.nobody(field), List.of(), List.of()));
        Fit fit = chart.fit(1).orElseThrow();
        assertEquals("", fit.why());
        assertEquals(wall, fit.area());
        assertEquals(List.of(), chart.gaps());
        assertTrue(chart.isWay(92, 48));
        assertEquals(15, chart.ways(wall).size());
        Chart later = Chart.draw(new Survey(layout, field, Sample.nobody(field), chart.drafted(), List.of(fit)));
        assertTrue(later.isWay(92, 48));
        Mask home = new Mask(field.area());
        home.set(Area.of(92, 34, 2, 2));
        Chart taken = Chart.draw(new Survey(layout, field, Homes.find(home, new Mask(field.area()), home), List.of(), List.of()));
        assertFalse(taken.fit(1).orElseThrow().works());
    }

    @Test
    void theGardenStaysWithTheLot() {
        TownLayout street = straight();
        Place place = new Place(1, Area.of(60, 30, 9, 16), Side.SOUTH, new Point(64, 46), Spot.ZEILE, "", Garden.behind(6));
        TownLayout layout = new TownLayout(street.bellX(), street.bellZ(), street.streets(), List.of(place), List.of(), List.of());
        Field field = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> Sample.meadow(64));
        Fit fit = Chart.draw(new Survey(layout, field, Sample.nobody(field), List.of(), List.of())).fit(1).orElseThrow();
        assertEquals("", fit.why());
        assertEquals(Garden.behind(6), fit.garden());
        assertThrows(IllegalArgumentException.class,
            () -> new Place(1, Area.of(60, 30, 9, 12), Side.SOUTH, new Point(64, 42), Spot.ZEILE, "", Garden.behind(6)));
    }

    /** Der Kai liegt an Stufen und die Mole im Tiefen. Trotzdem kommt man trockenen Fußes von einem zum anderen. */
    @Test
    void quaysAndMolesMeetAtOneHeight() {
        assumeTrue(Sample.isInvented());
        Chart chart = Chart.draw(Sample.harbour());
        chart.fits().stream().filter(fit -> chart.isStaked(fit.lot())).forEach(fit -> assertEquals("", fit.why(), "Bauplatz " + fit.lot()));
        Set<Integer> floors = new HashSet<>();
        for (int lot : new int[] {102, 103, 104, 105}) {
            floors.add(chart.fit(lot).orElseThrow().floor());
        }
        // 103 und 102 trennt ein alter Steg
        assertTrue(floors.size() <= 2, floors.toString());
        assertEquals(chart.fit(102).orElseThrow().floor(), chart.fit(104).orElseThrow().floor());
        assertEquals(chart.fit(104).orElseThrow().floor(), chart.fit(105).orElseThrow().floor());
    }

    @Test
    void joinedPartsTakeTheHeightOfWhatStands() {
        Field field = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> z < 52 ? Sample.meadow(64)
            : new Column(58, 62, Terrain.Ground.WASSER, Patch.Surface.GEWACHSEN, false, false));
        TownLayout street = straight();
        Place quay = new Place(1, Area.of(60, 50, 20, 8), Side.NORTH, new Point(70, 49), Spot.ANLAGE, "");
        Place mole = new Place(2, Area.of(70, 58, 5, 20), Side.NORTH, new Point(72, 57), Spot.ANLAGE, "");
        TownLayout layout = new TownLayout(street.bellX(), street.bellZ(), street.streets(), List.of(quay, mole), List.of(), List.of());
        Chart chart = Chart.draw(new Survey(layout, field, Sample.nobody(field), List.of(), List.of()));
        assertEquals(64, chart.fit(1).orElseThrow().floor());
        assertEquals(64, chart.fit(2).orElseThrow().floor(), "Nicht 63 wie das Wasser dort");
        Fit standing = new Fit(1, quay.area(), quay.side(), quay.door(), 65, "");
        Chart later = Chart.draw(new Survey(layout, field, Sample.nobody(field), chart.drafted(), List.of(standing)));
        assertEquals(65, later.fit(2).orElseThrow().floor());
    }

    /** Das Gelände steigt unter dem Markt um zwei Blöcke. Gepflastert wird er eben. */
    @Test
    void aSquareIsLevel() {
        List<Point> around = List.of(new Point(60, 40), new Point(90, 40), new Point(90, 60), new Point(60, 60), new Point(60, 40));
        TownLayout layout = new TownLayout(20, 48, List.of(new Street("markt", "Markt", 3, 0, around),
            new Street("gasse", "Gasse", 3, 0, List.of(new Point(20, 48), new Point(60, 48)))), List.of(), List.of(), List.of());
        Field sloping = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> Sample.meadow(64 + Math.clamp((x - 60) / 12, 0, 2)));
        List<Piece> level = Chart.draw(new Survey(layout, sloping, Sample.nobody(sloping), List.of(), List.of())).drafted();
        assertEquals(Set.of(65), level.stream().filter(piece -> piece.line().equals("markt")).flatMap(piece -> piece.cells().stream()).map(Tile::y)
            .collect(Collectors.toSet()));
        assertGentle(level);
        Field hill = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> Sample.meadow(64 + Math.clamp((x - 60) / 3, 0, 10)));
        List<Piece> steep = Chart.draw(new Survey(layout, hill, Sample.nobody(hill), List.of(), List.of())).drafted();
        assertTrue(steep.stream().filter(piece -> piece.line().equals("markt")).flatMap(piece -> piece.cells().stream()).map(Tile::y).distinct()
            .count() > 5, "Am Hang folgt er dem Boden");
        assertGentle(steep);
    }

    /** Stünde der Zugang eines Hauses dort, wo der Wall hinkommt, hätte der ein Loch. */
    @Test
    void noPathCrossesAPlannedWall() {
        TownLayout street = straight();
        Place wall = new Place(1, Area.of(50, 40, 20, 5), Side.SOUTH, new Point(60, 45), Spot.ANLAGE, "");
        Place house = new Place(2, Area.of(55, 24, 9, 10), Side.SOUTH, new Point(59, 34), Spot.ZEILE, "");
        TownLayout layout = new TownLayout(street.bellX(), street.bellZ(), street.streets(), List.of(wall, house), List.of(), List.of());
        Field field = Sample.field(Area.of(0, 0, 160, 96), (x, z) -> Sample.meadow(64));
        Chart chart = Chart.draw(new Survey(layout, field, Sample.nobody(field), List.of(), List.of()));
        assertEquals("", chart.fit(2).orElseThrow().why());
        assertFalse(chart.crossesWay(wall.area()));
        assertTrue(chart.isPlanned(wall.area()));
        assertTrue(chart.free(Area.of(62, 30, 9, 12)).isEmpty(), "Auch sonst baut dort niemand");
    }

    private static TownLayout straight() {
        return new TownLayout(20, 48, List.of(new Street("lang", "Langer Weg", 3, 0, List.of(new Point(20, 48), new Point(150, 48)))),
            List.of(), List.of(), List.of());
    }

    private static void assertConnected(List<Piece> pieces) {
        Set<Point> open = new HashSet<>();
        pieces.forEach(piece -> piece.cells().forEach(cell -> open.add(new Point(cell.x(), cell.z()))));
        List<Point> queue = new ArrayList<>(List.of(open.iterator().next()));
        open.remove(queue.getFirst());
        for (int i = 0; i < queue.size(); i++) {
            Point at = queue.get(i);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Point next = new Point(at.x() + dx, at.z() + dz);
                    if (open.remove(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        assertEquals(Set.of(), open);
    }
}
