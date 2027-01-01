package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonParseException;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung.Instructions;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Example;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.HarbourTown;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownDraft;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Chart.Survey;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.TownPlan;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PlotsTest {

    private static final TownPlan PLAN = TownDraft.read(Example.text("stadtentwurf.json"), Example.text("zielplan.json")).plan();

    private final Plots plots = plots(new Allotment());

    private static Plots plots(Allotment allotment) {
        return new Plots(Sample.LAYOUT.bellX(), Sample.LAYOUT.bellZ(), Catalog.standard(), PLAN, allotment);
    }

    /** So wie im Spiel: zeichnen, Wege festlegen, noch einmal zeichnen, bis nichts mehr dazukommt. */
    private static void survey(Plots plots, Homes homes) {
        int rounds = 0;
        while (plots.use(Chart.draw(new Survey(Sample.LAYOUT, Sample.FIELD, homes, plots.allotment().paths, List.copyOf(plots.allotment().fits.values()),
            plots.spoilt())))) {
            assertTrue(++rounds < 4, "Es kommen immer wieder neue Wege dazu");
        }
    }

    private static Goal goal(int number, String work, int lot) {
        return new Goal(number, work, lot, 0, 0, 0, false, 1, 0.5);
    }

    private static List<Goal> town() {
        List<Goal> goals = new ArrayList<>();
        Sample.LAYOUT.places().forEach(place -> goals.add(goal(place.id(), "haus", place.id())));
        for (int i = 0; i < 8; i++) {
            goals.add(goal(500 + i, "weg", 0));
            goals.add(goal(520 + i, "laternen", 0));
        }
        goals.add(goal(540, "bank", 0));
        goals.add(goal(541, "lichterbaum", 0));
        return goals;
    }

    @Test
    void theGateHasRoomForItsPalisade() {
        assumeTrue(!Sample.LAYOUT.gates().isEmpty(), "Dieser Plan kennt nur Tore mit eigenem Bauplatz");
        survey(plots, Sample.nobody(Sample.FIELD));
        Parcel parcel = plots.parcel(goal(1, "palisade", 0)).orElseThrow();
        boolean alongX = parcel.street().dx == 0;
        Instructions.Entry palisade = Instructions.find("palisade").orElseThrow();
        assertEquals(palisade.width(), alongX ? parcel.width() : parcel.depth());
        assertEquals(palisade.depth(), alongX ? parcel.depth() : parcel.width());
    }

    @Test
    void everythingGetsAPlaceOrAReason() {
        survey(plots, Sample.nobody(Sample.FIELD));
        int paths = plots.allotment().paths.size();
        assertTrue(paths > 0);
        List<Goal> town = town();
        int placed = 0;
        for (Goal goal : town) {
            Optional<Parcel> parcel = plots.parcel(goal);
            assertEquals(parcel.isEmpty(), plots.why().containsKey(goal.number()));
            placed += parcel.isPresent() ? 1 : 0;
        }
        System.out.println("ZAHL " + placed + " von " + town.size() + ", Wege " + paths + " " + plots.why());
        assertTrue(placed * 10 >= town.size() * 9, plots.why().toString());
        survey(plots, Sample.nobody(Sample.FIELD));
        assertTrue(plots.allotment().paths.size() > paths, "Zu späteren Häusern gehören spätere Wege");
        ChartTest.assertGentle(plots.allotment().paths);
        // Was vergeben ist, bleibt
        List<Optional<Parcel>> before = town.stream().map(plots::parcel).toList();
        Plots read = plots(Allotment.read(plots.allotment().write()));
        assertEquals(before, town.stream().map(read::parcel).toList());
        survey(read, Sample.nobody(Sample.FIELD));
        assertEquals(before, town.stream().map(read::parcel).toList());
        assertEquals(plots.allotment().write(), read.allotment().write());
    }

    @Test
    void everyHouseIsReachedByARoad() {
        survey(plots, Sample.nobody(Sample.FIELD));
        town().forEach(plots::parcel);
        survey(plots, Sample.nobody(Sample.FIELD));
        Mask ways = new Mask(Sample.FIELD.area());
        plots.allotment().paths.forEach(piece -> piece.cells().forEach(cell -> ways.set(cell.x(), cell.z())));
        List<Fit> houses = plots.allotment().fits.values().stream().filter(fit -> !plots.chart().orElseThrow().isStaked(fit.lot())).toList();
        houses.forEach(fit -> assertTrue(ways.any(fit.area().grown(2)), "Kein Weg an Bauplatz " + fit.lot()));
        plots.allotment().paths.forEach(piece -> piece.cells().forEach(cell -> houses
            .forEach(fit -> assertFalse(fit.area().has(cell.x(), cell.z()), "Weg durch Bauplatz " + fit.lot()))));
    }

    /** Auch im vollen Ort ist noch Platz für Bänke, Vogelhäuser und was den Leuten sonst einfällt. */
    @Test
    void aFullTownStillFindsRoomForSmallThings() {
        survey(plots, Sample.nobody(Sample.FIELD));
        town().forEach(plots::parcel);
        survey(plots, Sample.nobody(Sample.FIELD));
        long placed = IntStream.range(0, 12).filter(i -> plots.parcel(goal(600 + i, "bank", 0)).isPresent()).count();
        System.out.println("ZAHL " + placed + " von 12 Kleinigkeiten im vollen Ort");
        assertTrue(placed >= 10, placed + " von 12");
    }

    /** Die Haustür sitzt selten genau am Zugang. Deshalb muss man vor der ganzen Straßenseite stehen und weitergehen können. */
    @Test
    void theWholeFrontIsOpen() {
        survey(plots, Sample.nobody(Sample.FIELD));
        List<Parcel> houses = town().stream().filter(goal -> goal.lot() > 0).map(plots::parcel).flatMap(Optional::stream)
            .filter(parcel -> !parcel.curb().isEmpty()).toList();
        survey(plots, Sample.nobody(Sample.FIELD));
        Map<Cell, Integer> ways = new HashMap<>();
        plots.allotment().paths.forEach(piece -> piece.cells().forEach(cell -> ways.put(new Cell(cell.x(), cell.z()), cell.y())));
        assertTrue(houses.size() > 20);
        int cells = 0;
        int closed = 0;
        int moved = 0;
        for (Parcel parcel : houses) {
            boolean alongX = parcel.street().dx == 0;
            Integer last = null;
            assertEquals(alongX ? parcel.width() : parcel.depth(), parcel.curb().size());
            for (int i = 0; i < parcel.curb().size(); i++) {
                int x = alongX ? parcel.minX() + i : parcel.street().dx < 0 ? parcel.minX() - 1 : parcel.maxX() + 1;
                int z = !alongX ? parcel.minZ() + i : parcel.street().dz < 0 ? parcel.minZ() - 1 : parcel.maxZ() + 1;
                Integer way = ways.get(new Cell(x, z));
                cells++;
                if (way == null) {
                    closed++;
                    last = null;
                    continue;
                }
                // Am Hang legen spätere Nachbarn die Straße manchmal noch eine Stufe anders. Das Haus hört auf der alten Höhe auf
                int off = Math.abs(way - parcel.curb(x, z));
                moved += off > 0 ? 1 : 0;
                assertTrue(off <= 1, "Bauplatz " + parcel.building() + " bei " + x + " " + z + ": " + parcel.curb(x, z) + " statt " + way);
                assertTrue(last == null || Math.abs(last - way) <= 1, "Stufe vor Bauplatz " + parcel.building() + " bei " + x + " " + z);
                last = way;
            }
        }
        System.out.println("ZAHL " + closed + " von " + cells + " Feldern vor der Tür ohne Weg, " + moved + " eine Stufe anders");
        assertTrue(closed * 50 <= cells, closed + " von " + cells + " Feldern vor der Tür sind zu");
    }

    private record Cell(int x, int z) {
    }

    @Test
    void aPavedRoadIsNoLongerAPath() {
        survey(plots, Sample.nobody(Sample.FIELD));
        int before = plots.withPaths(List.of()).size();
        Goal road = goal(9, Plots.ROAD, 0);
        Parcel parcel = plots.parcel(road).orElseThrow();
        assertEquals(before - 1, plots.withPaths(List.of()).size());
        Piece piece = plots.piece(9).orElseThrow();
        RoadPlan plan = RoadPlan.paved(parcel, piece, Sample.FIELD, Style.RAUREIFHAFEN);
        assertEquals(piece.cells().size(), plan.floorOrder().size());
        plan.floorOrder().forEach(entry -> {
            assertTrue(plan.usesColumn(entry.getKey().x(), entry.getKey().z()));
            assertEquals(entry.getKey().y(), plan.level(entry.getKey().x(), entry.getKey().z()));
            assertTrue(parcel.owns(parcel.x() + entry.getKey().x(), parcel.z() + entry.getKey().z()));
            assertTrue(Math.max(Math.abs(entry.getKey().x()), Math.abs(entry.getKey().z())) <= plan.extent());
        });
        assertFalse(plan.routes().spots().isEmpty());
    }

    @Test
    void aSpotThatFailedIsNotOfferedAgain() {
        survey(plots, Sample.nobody(Sample.FIELD));
        int lot = Sample.LAYOUT.places().getFirst().id();
        Goal first = goal(3, "haus", lot);
        Area area = Plots.area(plots.parcel(first).orElseThrow());
        plots.giveUp(3);
        assertTrue(plots.parcel(first).isEmpty());
        survey(plots, Sample.nobody(Sample.FIELD));
        assertTrue(plots.parcel(first).isEmpty());
        assertTrue(plots.parcel(goal(4, "haus", lot)).isEmpty(), "Auch der nächste Bau bekommt ihn nicht");
        assertFalse(plots.allotment().fits.containsKey(3));
        // Nach einem Neustart darf es wieder jemand versuchen
        Plots later = plots(plots.allotment());
        survey(later, Sample.nobody(Sample.FIELD));
        assertEquals(area, Plots.area(later.parcel(first).orElseThrow()));
    }

    @Test
    void aBlockedRoadIsPavedSomewhereElse() {
        survey(plots, Sample.nobody(Sample.FIELD));
        plots.parcel(goal(9, Plots.ROAD, 0)).orElseThrow();
        Piece blocked = plots.piece(9).orElseThrow();
        int paths = plots.withPaths(List.of()).size();
        plots.giveUp(9);
        assertEquals(paths, plots.withPaths(List.of()).size(), "Auch ein ausgetretener Weg entsteht dort nicht");
        plots.parcel(goal(9, Plots.ROAD, 0)).orElseThrow();
        assertFalse(plots.piece(9).orElseThrow().equals(blocked));
        Piece whole = plots.piece(9).orElseThrow();
        Piece.Tile torch = whole.cells().getFirst();
        assertEquals(whole.cells().size() - 1, whole.without(torch::equals).cells().size());
    }

    @Test
    void onlyAHomeKeepsARoadAway() {
        survey(plots, Sample.nobody(Sample.FIELD));
        plots.parcel(goal(9, Plots.ROAD, 0)).orElseThrow();
        Piece.Tile tile = plots.piece(9).orElseThrow().cells().getFirst();
        Mask none = new Mask(Sample.FIELD.area());
        Mask torch = new Mask(Sample.FIELD.area());
        torch.set(tile.x(), tile.z());
        survey(plots, Homes.find(torch, none, none));
        assertFalse(plots.isTaken(9), "Eine Fackel");
        // So kommt ein Haus von /haus an: alles auf einmal und mit Möbeln
        Mask house = new Mask(Sample.FIELD.area());
        house.set(Area.of(tile.x() + 3, tile.z() + 3, 8, 8));
        survey(plots, Homes.find(house, none, house));
        assertTrue(plots.isTaken(9));
    }

    @Test
    void lampsStandBesideTheRoad() {
        survey(plots, Sample.nobody(Sample.FIELD));
        Parcel parcel = plots.parcel(goal(9, Plots.LAMPS, 0)).orElseThrow();
        List<Piece.Tile> posts = plots.allotment().lamps.get(9);
        posts.forEach(post -> assertFalse(plots.chart().orElseThrow().isWay(post.x(), post.z())));
        RoadPlan plan = RoadPlan.lamps(parcel, posts);
        assertEquals(posts.size() * 4, plan.parts().getFirst().blocks.size());
    }

    @Test
    void aSiteRestsWhileSomeoneLivesThere() {
        survey(plots, Sample.nobody(Sample.FIELD));
        int lot = Sample.LAYOUT.places().getFirst().id();
        Goal building = goal(3, "haus", lot);
        Area area = Plots.area(plots.parcel(building).orElseThrow());
        Mask placed = new Mask(Sample.FIELD.area());
        placed.set(area);
        Homes homes = Homes.find(placed, new Mask(placed.area()), placed);
        survey(plots, homes);
        assertTrue(plots.parcel(building).isEmpty());
        assertEquals("Hier wohnt jetzt jemand", plots.why().get(3));
        // Was schon steht, bleibt
        assertTrue(plots.parcel(new Goal(3, "haus", lot, 0, 0, 1, false, 0, 0)).isPresent());
    }

    @Test
    void aTownWithoutAPlanFindsItsOwnPlaces() {
        Field field = Sample.field(Area.of(-100, -100, 200, 200), (x, z) -> Sample.meadow(64 + Math.floorDiv(x, 30)));
        TownLayout bare = TownLayout.bare(0, 0);
        Plots own = new Plots(0, 0, Catalog.standard(), TownPlan.NONE, new Allotment());
        own.use(Chart.draw(new Survey(bare, field, Sample.nobody(field), own.allotment().paths, List.of())));
        own.use(Chart.draw(new Survey(bare, field, Sample.nobody(field), own.allotment().paths, List.of())));
        Parcel parcel = own.parcel(new Goal(1, "haus", 0, 18, -4, 0, false, 1, 0.2)).orElseThrow();
        assertEquals(Side.WEST, parcel.street());
        assertTrue(own.use(Chart.draw(new Survey(bare, field, Sample.nobody(field), own.allotment().paths, List.copyOf(own.allotment().fits.values())))));
        ChartTest.assertGentle(own.allotment().paths);
    }

    /** Früher ruhte der zweite Bau auf einem abgesagten Platz für immer. */
    @Test
    void aCancelledBuildingPassesItsPlaceOn() {
        survey(plots, Sample.nobody(Sample.FIELD));
        int lot = Sample.LAYOUT.places().getFirst().id();
        Goal first = goal(1, "haus", lot);
        Goal second = goal(2, "haus", lot);
        plots.withPaths(List.of(first));
        Parcel parcel = plots.parcel(first).orElseThrow();
        survey(plots, Sample.nobody(Sample.FIELD));
        plots.withPaths(List.of(first, second));
        assertTrue(plots.parcel(second).isEmpty());
        plots.withPaths(List.of(second));
        Parcel next = plots.parcel(second).orElseThrow();
        assertEquals(List.of(parcel.x(), parcel.z(), parcel.width(), parcel.depth(), parcel.street(), parcel.floor()),
            List.of(next.x(), next.z(), next.width(), next.depth(), next.street(), next.floor()));
        assertFalse(plots.allotment().fits.containsKey(1));
    }

    /** Die Rechnung sieht einzelne Steine nicht. Früher ruhte so ein Bau für immer. */
    @Test
    void aBoulderOnlyShiftsAHouse() {
        Plots own = withBoulder(2);
        Parcel parcel = own.parcel(new Goal(1, "haus", 0, 18, -4, 0, false, 1, 0.2)).orElseThrow();
        assertFalse(Plots.area(parcel).has(18, -4));
        assertTrue(Math.hypot(parcel.x() - 18, parcel.z() + 4) < 18);
    }

    @Test
    void withoutAnyRoomNearbyTheHouseRests() {
        Plots own = withBoulder(40);
        Goal goal = new Goal(1, "haus", 0, 18, -4, 0, false, 1, 0.2);
        assertTrue(own.parcel(goal).isEmpty());
        assertTrue(own.parcel(goal).isEmpty());
        assertEquals("Hier steht schon etwas", own.why().get(1));
    }

    private static Plots withBoulder(int size) {
        Field field = Sample.field(Area.of(-100, -100, 200, 200), (x, z) -> new Patch.Column(64, Patch.DRY, Terrain.Ground.WIESE,
            Patch.Surface.GEWACHSEN, Math.abs(x - 18) <= size && Math.abs(z + 4) <= size && x > 8, false));
        Plots own = new Plots(0, 0, Catalog.standard(), TownPlan.NONE, new Allotment());
        for (int i = 0; i < 2; i++) {
            own.use(Chart.draw(new Survey(TownLayout.bare(0, 0), field, Sample.nobody(field), own.allotment().paths, List.of())));
        }
        return own;
    }

    /** Ein Wall auf der Wiese, nur weil der Entwurf keine Stelle nennt, wäre Unsinn. */
    @Test
    void aPartOfAWallNeedsItsSpotInThePlan() {
        survey(plots, Sample.nobody(Sample.FIELD));
        for (String work : List.of("wallstueck", "landtor", "kaimauer", "innenhof")) {
            assertTrue(plots.parcel(goal(7, work, 0)).isEmpty());
            assertEquals("Dafür sieht der Stadtplan keine Stelle vor", plots.why().get(7));
        }
    }

    @Test
    void theGateStandsOverItsRoadAndTheWallOpensNone() {
        assumeTrue(Sample.isInvented());
        HarbourTown town = new HarbourTown();
        Plots own = new Plots(Sample.LAYOUT.bellX(), Sample.LAYOUT.bellZ(), Catalog.standard(), town.town().plan(), new Allotment());
        for (int i = 0; i < 2; i++) {
            own.use(Chart.draw(new Survey(town.layout(), Sample.FIELD, Sample.nobody(Sample.FIELD), own.allotment().paths, List.of())));
        }
        Parcel gate = own.parcel(goal(1, "landtor", 110)).orElseThrow();
        assertEquals(7 * 5, gate.ways().size());
        assertTrue(own.parcel(goal(2, "wallstueck", 111)).orElseThrow().ways().isEmpty());
        assertEquals(Set.of("landstrasse"), own.allotment().opened);
        // Laternen stehen nie dort, wo später Tor oder Kai hinkommen
        for (int i = 0; i < 12; i++) {
            own.parcel(goal(20 + i, Plots.LAMPS, 0));
        }
        assertFalse(own.allotment().lamps.isEmpty());
        own.allotment().lamps.values().forEach(posts -> posts.forEach(post -> town.layout().places().forEach(place ->
            assertFalse(place.area().has(post.x(), post.z()), "Laterne auf Bauplatz " + place.id()))));
    }

    @Test
    void aBrokenFileIsNoticed() {
        assertThrows(JsonParseException.class, () -> Allotment.read("{}{"));
        assertThrows(JsonParseException.class, () -> Allotment.read(""));
        assertThrows(JsonParseException.class, () -> Allotment.read("{\"nextPath\":1000003}"));
    }
}
