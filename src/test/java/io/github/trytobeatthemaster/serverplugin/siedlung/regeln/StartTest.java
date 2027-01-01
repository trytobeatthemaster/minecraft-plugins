package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Der Startort wird in 10 bis 15 Abenden ein Städtchen. Den vollen Umfang rechnet {@link StartSimulation}. */
class StartTest {

    private static final int WORLDS = 40;

    private static StartReport plain;
    private static StartReport planned;

    @BeforeAll
    static void run() {
        plain = StartSimulation.many(StartSimulation.SETTINGS.get(0), WORLDS, null);
        planned = StartSimulation.many(StartSimulation.SETTINGS.get(1), WORLDS, null);
    }

    private static List<String> missed(StartReport report) {
        return report.lines().stream().filter(line -> line.duty() && !line.reached())
            .map(line -> line.name() + ": " + line.value() + ", Ziel " + line.target()).toList();
    }

    private static Settlement start(World world) {
        return world.realm.state().places().getFirst();
    }

    private static World world(int seed, boolean planned) {
        return new World(seed, Player.ABWESEND, new Start(true, planned));
    }

    @Test
    void becomesATownWithoutAnyPlan() {
        assertEquals(List.of(), missed(plain));
    }

    @Test
    void becomesATownJustAsFastWithAPlan() {
        assertEquals(List.of(), missed(planned));
        double days = planned.mean(run -> run.townDay) - plain.mean(run -> run.townDay);
        double houses = planned.mean(run -> run.houses[15]) - plain.mean(run -> run.houses[15]);
        assertTrue(Math.abs(days) <= Numbers.EVENING, "Unterschied in Tagen: " + days);
        assertTrue(Math.abs(houses) <= 2, "Unterschied in Bauten: " + houses);
    }

    @Test
    void troublemakersDoNotStopIt() {
        // Dass dabei auch einmal ein Abend ohne Neuigkeit vergeht, ist in Ordnung
        List<String> missed = missed(StartSimulation.many(StartSimulation.SETTINGS.get(5), WORLDS, null));
        assertEquals(List.of(), missed.stream().filter(line -> !line.contains("etwas Neuem")).toList());
    }

    @Test
    void buildsWhatOnlyExistsThere() {
        Set<String> works = Catalog.standard().all().stream()
            .filter(work -> work.natures().contains(Growth.ONLY_THERE)).map(Work::id)
            .collect(Collectors.toSet());
        assertFalse(works.isEmpty());
        works.removeIf(work -> plain.mean(run -> run.built.getOrDefault(work, 0)) > 0);
        assertEquals(Set.of(), works);
    }

    /** Die Nachbarn merken davon nichts: Dort gilt weiter ein Vorhaben nach dem anderen. */
    @Test
    void otherPlacesKeepTheirPace() {
        World world = new World(3, Player.ABWESEND, new Start(false, false));
        for (int day = 0; day < 180; day++) {
            world.step(Nudges.NONE);
            for (Settlement place : world.realm.state().places().stream().skip(1).toList()) {
                assertEquals(Growth.RUHIG, place.growth());
                assertTrue(place.underway().size() <= 1);
                assertTrue(place.buildings().stream()
                    .noneMatch(building -> world.realm.work(building).natures().contains(Growth.ONLY_THERE)));
            }
        }
    }

    @Test
    void ruinsAreOfNoUseUntilMended() {
        World world = world(5, false);
        Settlement place = start(world);
        List<Building> ruins = place.buildings().stream().filter(building -> building.ruin).toList();
        assertEquals(6, ruins.size());
        ruins.forEach(ruin -> assertEquals(Gives.NOTHING, world.realm.gives(place, ruin)));
        StateTest.advance(world, 180);
        List<Building> mended = ruins.stream().filter(building -> !building.ruin).toList();
        assertTrue(mended.size() >= 3, "hergerichtet: " + mended.size());
        mended.forEach(building -> assertFalse(world.realm.gives(place, building).equals(Gives.NOTHING)));
    }

    @Test
    void savingAndLoadingChangesNothing() {
        World whole = StateTest.advance(world(7, true), 150);
        World broken = world(7, true);
        for (int part = 0; part < 15; part++) {
            broken = StateTest.reload(StateTest.advance(broken, 10));
        }
        assertEquals(StateTest.chronicle(whole), StateTest.chronicle(broken));
    }

    private static Intent intent(String id, int phase, String work, List<String> where) {
        return new Intent(id, phase, work, 1, "", where, List.of(), Intent.Weight.KERN, Intent.When.IMMER, "Das fehlt hier noch.");
    }

    /** Ein Plan mit mehr Vorhaben, sonst wie der echte. */
    private static TownPlan with(TownPlan plan, int version, Intent... more) {
        List<Intent> intents = new ArrayList<>(plan.intents());
        intents.addAll(List.of(more));
        return new TownPlan(version, intents, plan.lots());
    }

    private static Today today(World world, Settlement place) {
        return new Today(world.day, world.realm, place, world, Nudges.NONE, new ArrayList<>());
    }

    private static Lot lot(Settlement place, Building building) {
        return place.plan().lots().stream().filter(lot -> lot.id() == building.lot).findFirst().orElse(null);
    }

    private static List<String> standing(Settlement place) {
        return place.buildings().stream().map(building -> building.number() + building.work() + building.x() + "," + building.z()
            + "," + building.lot + building.intents).toList();
    }

    /** Am achten Abend kommt eine Gebäudeart dazu, die es vorher nirgends gab. Stehendes bleibt, wo es ist. */
    @Test
    void aNewKindOfBuildingJoinsThePlanLater() {
        for (int seed = 0; seed < 4; seed++) {
            World world = StateTest.advance(world(seed, true), 96);
            Work pattern = Catalog.standard().find("buecherstube").orElseThrow();
            Work observatory = new Work("sternwarte", Noun.of("die Sternwarte"), pattern.craft(), 9, 1, 2, pattern.natures(),
                pattern.needs(), pattern.stages(), new Portrait("Sterne ansehen.", Spot.HOEHE, "turmhaus"));
            world = StateTest.reload(world, Catalog.standard().with(observatory));
            Settlement place = start(world);
            List<String> before = standing(place);
            assertFalse(place.replan(place.plan()), "dieselbe Fassung noch einmal");
            assertTrue(place.replan(with(place.plan(), 2, intent("sternwarte", 2, "sternwarte", List.of("huegelhof", "huegel")),
                intent("badehaus", 2, "badehaus", List.of("kaiplatz", "ebene_mitte")))));
            assertEquals(before, standing(place));
            StateTest.advance(world, 180);
            assertEquals(before.stream().map(line -> line.replaceAll("\\[.*", "")).toList(),
                standing(place).stream().map(line -> line.replaceAll("\\[.*", "")).limit(before.size()).toList());
            for (String fresh : List.of("sternwarte", "badehaus")) {
                Building building = place.buildings().stream().filter(each -> each.intents.contains(fresh)).findFirst().orElse(null);
                assertNotNull(building, "Welt " + seed + " ohne " + fresh);
                assertNotNull(lot(place, building), "Welt " + seed + ": " + fresh + " steht abseits der Bauplätze");
            }
        }
    }

    /** Auch ohne KI findet eine neue Art ihren Platz: Der Ort hebt dafür Bauplätze nach Lage auf. */
    @Test
    void aNewKindFitsInWithoutBeingPlanned() {
        World world = world(2, true);
        Settlement place = start(world);
        Work bath = Catalog.standard().find("badehaus").orElseThrow();
        List<Plot> plots = new Sites(today(world, place)).best(bath, null);
        assertFalse(plots.isEmpty());
        Lot lot = place.plan().lots().stream().filter(each -> each.id() == plots.getFirst().lot()).findFirst().orElseThrow();
        assertEquals("", lot.intent());
        assertEquals(bath.spot(), lot.spot());
        assertTrue(Math.min(lot.width(), lot.depth()) >= bath.size() - 1);
    }

    @Test
    void whatNobodyKnowsRestsAndBlocksNothing() {
        World world = world(3, true);
        Settlement place = start(world);
        assertTrue(place.replan(with(place.plan(), 2, intent("windmuehle", 1, "windmuehle", List.of("oberer_platz")),
            new Intent("nach_muehle", 1, "glockenhaus", 1, "", List.of("huegelhof"), List.of("windmuehle"), Intent.Weight.KERN,
                Intent.When.IMMER, "Die Glocke soll man auch bei Nebel hören."))));
        StateTest.advance(world, 240);
        assertTrue(place.buildings().stream().anyMatch(building -> building.intents.contains("nach_muehle")));
        assertTrue(place.buildings().stream().noneMatch(building -> building.work().equals("windmuehle")));
    }

    /** Am Anfang fehlen noch Bauanleitungen. Der Ort wächst trotzdem, nur eben ohne diese Bauten. */
    @Test
    void growsWithoutTheWorksNobodyCanBuildYet() {
        Set<String> missing = Set.of("steinbruch", "stollen", "schaeferei", "badehaus", "laternenturm", "kraeutergarten", "bank");
        World world = StateTest.reload(world(9, true), Catalog.standard().only(work -> !missing.contains(work.id())));
        Settlement place = start(world);
        StateTest.advance(world, 180);
        assertTrue(place.buildings().stream().noneMatch(building -> missing.contains(building.work())));
        assertTrue(place.buildings().size() >= StartReport.TOWN_FROM, "nur " + place.buildings().size() + " Bauten");
    }

    /** Steckt ein Spieler dort ab, wo der Entwurf etwas vorhat, geht es am Ausweichort weiter. */
    @Test
    void movesOnWhenAPlayerLivesThere() {
        World world = world(4, true);
        Settlement place = start(world);
        Intent rope = place.plan().intents().stream().filter(intent -> intent.id().equals("seilerei")).findFirst().orElseThrow();
        Lot promised = place.plan().lots().stream().filter(lot -> lot.intent().equals("seilerei")).findFirst().orElseThrow();
        Work work = Catalog.standard().find("seilerei").orElseThrow();
        assertEquals(promised.id(), new Sites(today(world, place)).best(work, rope).getFirst().lot());
        world.claim(place, new MapTerrain((x, z) -> promised.meets(x, z, 8, 8) ? 1 : 0));
        int other = new Sites(today(world, place)).best(work, rope).getFirst().lot();
        Lot instead = place.plan().lots().stream().filter(lot -> lot.id() == other).findFirst().orElseThrow();
        assertNotEquals(promised.id(), instead.id());
        assertTrue(rope.where().stream().anyMatch(instead.near()::contains), instead + " statt " + rope.where());
    }

    /** Der Holzplatz kommt nur bei Bedarf. Wer auf ihn wartet, wartet nicht. */
    @Test
    void nothingWaitsForWhatMayNeverCome() {
        World world = world(6, true);
        Settlement place = start(world);
        place.replan(with(place.plan(), 2, new Intent("spaeter", 1, "brunnen", 1, "", List.of(), List.of("holzplatz"),
            Intent.Weight.KERN, Intent.When.IMMER, "")));
        assertTrue(new Intents(today(world, place)).open().stream().anyMatch(intent -> intent.id().equals("spaeter")));
    }

    /** Baut der Ort aus eigenem Antrieb, was der Entwurf vorsieht, ist das Vorhaben damit erledigt und steht am richtigen Ort. */
    @Test
    void ownIdeasFulfilThePlan() {
        World world = world(8, true);
        Settlement place = start(world);
        Work house = Catalog.standard().find("haus").orElseThrow();
        Intent intent = new Intents(today(world, place)).fulfilledBy(new Options.Pick(house, 0, 1)).orElseThrow();
        assertEquals("gassenhaeuser", intent.id());
        int lot = new Sites(today(world, place)).best(house, intent).getFirst().lot();
        assertEquals("gassenhaeuser", place.plan().lots().stream().filter(each -> each.id() == lot).findFirst().orElseThrow().intent());
    }

    /** Das Licht gehört ans Ende der Mole. Vorher baut es niemand, auch nicht aus eigenem Antrieb oder im vollen Ort. */
    @Test
    void theBeaconWaitsForTheMole() {
        int beacons = 0;
        for (int seed = 0; seed < 6; seed++) {
            World world = world(seed, true);
            Settlement place = start(world);
            List<Intent> intents = new ArrayList<>(place.plan().intents());
            intents.removeIf(intent -> intent.work().equals("laternenturm"));
            intents.add(new Intent("mole", 1, "mole", 2, "", List.of(), List.of(), Intent.Weight.GUT, Intent.When.IMMER, ""));
            intents.add(new Intent("molenfeuer", 1, "laternenturm", 1, "", List.of(), List.of("mole"), Intent.Weight.GUT,
                Intent.When.IMMER, ""));
            List<Lot> lots = new ArrayList<>(place.plan().lots());
            lots.add(new Lot(901, 0, 90, 4, 10, Spot.ANLAGE, List.of(), "mole", false));
            lots.add(new Lot(902, 0, 101, 4, 10, Spot.ANLAGE, List.of(), "mole", false));
            lots.add(new Lot(903, 0, 112, 8, 8, Spot.ANLAGE, List.of(), "molenfeuer", false));
            assertTrue(place.replan(new TownPlan(2, intents, lots)));
            for (int day = 0; day < 420; day++) {
                StateTest.advance(world, 1);
                boolean lit = place.buildings().stream().anyMatch(building -> building.work().equals("laternenturm"));
                if (lit) {
                    assertEquals(2, place.buildings().stream().filter(building -> building.intents.contains("mole")).count(),
                        "Welt " + seed + ", Tag " + day + ": ein Leuchtfeuer allein im Wasser");
                }
            }
            beacons += place.buildings().stream().anyMatch(building -> building.lot == 903) ? 1 : 0;
        }
        assertTrue(beacons >= 4, "nur in " + beacons + " von 6 Welten steht es am Ende");
    }

    /** Ein Wall besteht aus vielen gleichen Stücken. Fehlt sonst nichts mehr, wird er trotzdem fertig. */
    @Test
    void aWallIsFinishedEvenWhenNothingElseIsLeft() {
        for (int seed = 0; seed < 4; seed++) {
            World world = StateTest.advance(world(seed, true), 300);
            Settlement place = start(world);
            List<Intent> intents = new ArrayList<>(place.plan().intents());
            intents.add(new Intent("letztes", 1, "wallstueck", 5, "", List.of(), List.of(), Intent.Weight.KERN, Intent.When.IMMER, ""));
            List<Lot> lots = new ArrayList<>(place.plan().lots());
            for (int i = 0; i < 5; i++) {
                lots.add(new Lot(910 + i, -60 + 24 * i, -92, 24, 4, Spot.ANLAGE, List.of(), "letztes", false));
            }
            assertTrue(place.replan(new TownPlan(2, intents, lots)));
            // Liegt dort schon ein anderer Bauplatz, entfällt das Stück
            long pieces = place.plan().lots().stream().filter(lot -> lot.intent().equals("letztes")).count();
            assertTrue(pieces >= 4);
            StateTest.advance(world, 360);
            assertEquals(pieces, place.buildings().stream().filter(building -> building.intents.contains("letztes")).count(), "Welt " + seed);
        }
    }

    /** Alles, was der Zielplan versprochen hat, liegt in Reichweite, auch der obere Platz. */
    @Test
    void reachesEveryLotOfThePlan() {
        Settlement place = start(world(1, true));
        assertTrue(place.plan().lots().stream().allMatch(lot -> lot.reach() <= place.reach()));
        assertTrue(place.plan().lots().stream().anyMatch(lot -> lot.reach() > Growth.STARTORT.reach()));
    }
}
