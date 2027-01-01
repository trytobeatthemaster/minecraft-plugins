package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Street;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Deed.Doing;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Deed.State;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Was sich die Welt über einen Bau merkt. */
class DeedTest {

    private static final Pos DOOR = new Pos(0, 1, 4);
    private static final Pos BED = new Pos(1, 5, 0);
    private static final State SMALL = new State(new Look(1, false), new Furnishing(DOOR, List.of(BED), List.of(new Pos(2, 1, 0)), List.of()),
        new Street.Front(9, "dark_oak", "cobblestone", true, 1, false));
    private static final State LARGE = new State(new Look(2, false), new Furnishing(DOOR, List.of(BED, new Pos(1, 9, 0)), List.of(), List.of()), null);

    private static Deed deed() {
        return new Deed(7, "haus", Places.parcel(9, 10, Side.EAST), 5284201512079634980L, "", List.of(), null, Doing.BAUT, false).next(SMALL);
    }

    private static Goal goal(int stage, int next, double share) {
        return new Goal(7, "haus", 0, 0, 0, stage, false, next, share);
    }

    private static Project project(Deed deed, Goal goal) {
        Project project = new Project(Places.town(Style.RAUREIFHAFEN), 7);
        project.deed = deed;
        project.goal = goal;
        return project;
    }

    @Test
    void theFileKeepsEverything(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("bau/7.json");
        Deed deed = deed().doing(Doing.STEHT).next(LARGE);
        deed.write(file);
        assertEquals(deed, Deed.read(file));
        Den den = new Den(new Pos(1, -4, 1), new Pos(5, -2, 5), List.of(new Pos(3, -4, 3)), List.of(new Pos(2, -4, 3)));
        Deed rich = new Deed(7, "haus", deed.parcel(), 1, "", List.of(new State(new Look(1, false), Furnishing.NONE, null, den, List.of(DOOR))), null,
            Doing.STEHT, true);
        rich.write(file);
        assertEquals(rich, Deed.read(file));
        // So sahen die Dateien früher aus
        String old = Files.readString(file).replace(",\"den\":true", "").replaceAll(",\"den\":\\{.*\"garden\":\\[[^]]*]", "");
        assertFalse(old.contains("\"den\""), old);
        Files.writeString(file, old);
        assertFalse(Deed.read(file).den());
        assertEquals(List.of(), Deed.read(file).states().getFirst().garden());
        Files.writeString(file, "{\"building\": 7}");
        assertThrows(IOException.class, () -> Deed.read(file));
        Files.writeString(file, "kaputt");
        assertThrows(IOException.class, () -> Deed.read(file));
    }

    @Test
    void whileRebuildingOnlyWhatStaysIsUsed() {
        assertEquals(Furnishing.NONE, deed().rooms(), "Im Rohbau wohnt niemand");
        assertEquals(SMALL.rooms(), deed().doing(Doing.STEHT).rooms());
        Furnishing between = deed().doing(Doing.STEHT).next(LARGE).rooms();
        assertEquals(DOOR, between.door());
        assertEquals(List.of(BED), between.beds());
        assertTrue(between.workplaces().isEmpty());
        assertEquals(Furnishing.NONE, deed().doing(Doing.KOMMT_WEG).rooms());
    }

    @Test
    void theShareFollowsTheRules() {
        assertEquals(0.4, deed().share(goal(0, 1, 0.4)));
        assertEquals(1, deed().share(goal(1, 0, 0)));
        assertEquals(1, deed().share(goal(1, 2, 0.1)), "Erst wird fertig, was schon stehen müsste");
        Deed rebuilding = deed().doing(Doing.STEHT).next(LARGE);
        assertEquals(new Look(1, false), rebuilding.standing());
        assertEquals(0.1, rebuilding.share(goal(1, 2, 0.1)));
        assertEquals(1, rebuilding.share(goal(2, 3, 0.2)));
        assertEquals(0, rebuilding.share(goal(1, 0, 0)), "Fällt die Rechnung zurück, wartet die Baustelle");
    }

    @Test
    void chunksRememberWhatTheyShow() {
        assertEquals(1, deed().mark());
        assertEquals(2, deed().doing(Doing.STEHT).next(LARGE).mark());
        assertEquals(Deed.GONE, deed().doing(Doing.WEG).mark());
        assertFalse(deed().doing(Doing.WEG).isOurs());
        assertFalse(deed().doing(Doing.SPIELER).isOurs());
        assertNull(deed().whole());
    }

    @Test
    void aTornBuildingIsFinishedWithoutWaiting() {
        Project standing = project(deed().doing(Doing.STEHT), goal(1, 0, 0));
        assertTrue(standing.wish().isEmpty());
        standing.torn = true;
        assertEquals(1, standing.wish().orElseThrow().share());
        Project gone = project(deed().doing(Doing.WEG), goal(1, 2, 0.5));
        assertTrue(gone.wish().isEmpty(), "Zurückgenommenes kommt nicht wieder");
        assertEquals(0, project(deed(), null).wish().orElseThrow().share(), "Ohne Soll wird nichts mehr angefasst");
    }

    // --------------------------------------------------------------- Instandhalten

    private static Upkeep.Survey survey(Map<Pos, Material> world) {
        return survey(world, Map.of());
    }

    private static Upkeep.Survey survey(Map<Pos, Material> world, Map<Pos, Material> own) {
        Map<Pos, String> plan = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            plan.put(new Pos(i, 1, 0), "oak_planks");
        }
        plan.put(new Pos(0, 2, 0), "snow[layers=1]");
        return Upkeep.survey(plan, Map.of("oak_planks", Material.OAK_PLANKS, "snow[layers=1]", Material.SNOW), own,
            pos -> world.getOrDefault(pos, Material.OAK_PLANKS), material -> material == Material.SNOW, material -> material == Material.AIR);
    }

    @Test
    void holesAreMendedButNothingOfAPlayer() {
        Upkeep.Survey survey = survey(Map.of(new Pos(3, 1, 0), Material.AIR, new Pos(4, 1, 0), Material.GOLD_BLOCK, new Pos(0, 2, 0), Material.AIR));
        assertEquals(Set.of(new Pos(3, 1, 0)), survey.missing());
        assertEquals(10, survey.counted(), "Schnee zählt nicht");
        assertFalse(survey.belongsToPlayers());
    }

    @Test
    void whoRebuildsAThirdOwnsIt() {
        assertTrue(survey(Map.of(new Pos(1, 1, 0), Material.AIR, new Pos(2, 1, 0), Material.AIR, new Pos(3, 1, 0), Material.STONE,
            new Pos(4, 1, 0), Material.STONE)).belongsToPlayers());
    }

    @Test
    void whatTheTownMeantToReplaceIsReplacedLater() {
        Map<Pos, Material> trodden = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            trodden.put(new Pos(i, 1, 0), Material.GRAVEL);
        }
        Upkeep.Survey survey = survey(trodden, trodden);
        assertEquals(10, survey.missing().size());
        assertFalse(survey.belongsToPlayers(), "Den Weg unter dem Pflaster hat kein Spieler gelegt");
    }

    @Test
    void aTownMendsAFewBlocksADay() {
        Set<Pos> missing = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            missing.add(new Pos(i % 5, 1 + i / 5, 0));
        }
        Upkeep.Survey survey = new Upkeep.Survey(missing, 40, 400);
        assertTrue(survey.isMore());
        assertEquals(Upkeep.PER_DAY, survey.today().size());
        assertTrue(survey.today().stream().allMatch(pos -> pos.y() <= 4), "Von unten nach oben");
    }

    @Test
    void aYoungCropNeedsNoRepair() {
        Pos crop = new Pos(1, 1, 1);
        for (Material type : java.util.List.of(Material.WHEAT, Material.CARROTS)) {
            Upkeep.Survey survey = Upkeep.survey(Map.of(crop, "reif"), Map.of("reif", type), Map.of(), pos -> type,
                Upkeep::isFleeting, material -> material == Material.AIR);
            assertEquals(0, survey.counted());
            assertTrue(survey.missing().isEmpty());
        }
    }
}
