package io.github.trytobeatthemaster.serverplugin.siedlung.planer;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts.Plan;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Example;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.ExampleLand;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Land;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.ExampleDays;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Intent;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Plot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlanRulesTest {
    private static final String WHY = "Wir brauchen kurze Wege.";
    private static final String ADVANCE = step("vorziehen", "werft_halle");
    private static final String ADD = step("neu", "kleines_haus", "vogelhaus", "kaigasse", "stadt");
    private static final String DROP = step("streichen", "garten");

    @TempDir Path folder;
    private Plan plan;
    private static Land land;
    private ExampleDays world;
    private Settlement place;

    @BeforeEach
    void start() throws IOException {
        ExampleLand.write(folder);
        world = new ExampleDays();
        place = world.realm().state().places().getFirst();
        plan = read();
        Drafts.freeze(folder, plan);
        if (land == null) {
            land = ExampleLand.survey(plan);
        }
    }

    private Plan read() {
        return Drafts.load(folder, Catalog.standard(), place.begun(), Set.of()).plan().orElseThrow();
    }

    private Situation snapshot() {
        return Situation.capture(world.realm(), place, plan, land, Set.of("privatname"));
    }

    private static String step(String action, String id) {
        return step(action, id, "", "", "");
    }

    private static String step(String action, String id, String work, String where, String phase) {
        return """
            {"aktion":"%s","id":"%s","bau":"%s","wo":"%s","etappe":"%s"}""".formatted(action, id, work, where, phase);
    }

    private static String response(String... steps) {
        return """
            {"aenderung":%s,"grund":"%s","schritte":[%s]}""".formatted(steps.length > 0, WHY, String.join(",", steps));
    }

    private PlanRules.Result evaluate(String... steps) {
        return PlanRules.evaluate(snapshot(), response(steps), true);
    }

    private void adopt(PlanRules.Result result) throws IOException {
        assertNotNull(result.next(), result.status());
        Drafts.freeze(folder, result.encoded());
        plan = read();
        assertEquals(result.next().town().plan(), plan.town().plan());
        assertTrue(place.replan(plan.town().plan()));
    }

    @Test
    void listAndMap() throws IOException {
        place.ruin(place.buildings().getFirst(), "Privatname");
        Situation town = snapshot();
        String list = town.list();
        for (String expected : List.of("Dorftag", "Baustelle", "1 stube", "kaiplatz", "Freie Bauplätze", "zeile an kaigasse/ebene_mitte: 11×9 N 50",
            "kaigasse", "Nie bebauen hain", "garten", "Spielerfläche P1", "vogelhaus")) {
            assertTrue(list.contains(expected), expected + "\n" + list);
        }
        assertTrue(list.length() <= 12000);
        assertFalse(list.contains("Privatname") || list.contains(place.uuid().toString()) || list.contains("400,200"));
        Path image = Path.of("build/planer/beispiel.png");
        Files.createDirectories(image.getParent());
        Files.write(image, TownMap.png(town));
        var map = ImageIO.read(image.toFile());
        assertEquals(768, map.getWidth());
        assertEquals(768, map.getHeight());
        Set<Integer> colors = new HashSet<>();
        for (int y = 0; y < 708; y += 2) {
            for (int x = 0; x < 768; x += 2) {
                colors.add(map.getRGB(x, y) & 0xffffff);
            }
        }
        assertTrue(colors.containsAll(List.of(0x74b3d4, 0x874433, 0xe99640, 0x73518e, 0xffd044, 0xb9a488, 0xb6ddcb)), colors.toString());
    }

    @Test
    void acceptedAndSaved() throws IOException {
        adopt(evaluate(ADVANCE, ADD));
        assertEquals(1, intent("werft_halle").phase());
        assertEquals("vogelhaus", intent("kleines_haus").work());
        assertEquals(2, plan.history().latest().size());
        assertTrue(snapshot().list().contains(WHY));
        adopt(evaluate(step("aendern", "post", "", "kaigasse", "")));
        assertEquals(List.of("kaigasse"), intent("post").where());
        assertTrue(place.plan().lots().stream().noneMatch(lot -> lot.intent().equals("post")));
        adopt(evaluate(DROP));
        assertFalse(snapshot().open().stream().anyMatch(one -> one.id().equals("garten")));
        assertEquals(1, plan.base());
        assertEquals(3, plan.history().count());
    }

    private Intent intent(String id) {
        return place.plan().intents().stream().filter(one -> one.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void nothingChangesBeforeInstallationAndLateAnswersExpire() throws IOException {
        Situation morning = snapshot();
        PlanRules.Result result = PlanRules.evaluate(morning, response(DROP), true);
        assertNotNull(result.next());
        Drafts.prepare(folder, result.encoded());
        assertEquals(plan.town().plan(), read().town().plan());
        assertTrue(morning.current(world.realm(), place, plan, morning.players()));
        assertFalse(morning.current(world.realm(), place, result.next(), morning.players()));
        place.begin("feldhof", new Plot(39, -18, 1), "garten", 5, 0);
        assertFalse(morning.current(world.realm(), place, plan, morning.players()));
        assertNull(evaluate(DROP).next());
        assertEquals(plan.town().plan(), read().town().plan());
    }

    @Test
    void replacedPlanInvalidatesTheSnapshotEvenWithTheSameBuildings() {
        Situation morning = snapshot();
        PlanRules.Result other = evaluate(ADVANCE);
        assertNotNull(other.next());
        assertTrue(place.replan(other.next().town().plan()));
        assertEquals(morning.begun(), place.begun());
        assertFalse(morning.current(world.realm(), place, plan, morning.players()));
    }

    @Test
    void onlyTheBuildingWithoutRoomIsLost() throws IOException {
        String noRoom = step("neu", "weitere_mole", "mole", "ufer_mitte", "stadt");
        assertNull(evaluate(noRoom).next());
        adopt(evaluate(noRoom, ADVANCE));
        assertEquals(1, intent("werft_halle").phase());
        assertEquals(1, plan.history().latest().size());
    }

    @Test
    void protectedAndMalformed() {
        for (String id : List.of("erste_zeile", "uferhaeuser", "kaigasse", "kaiplatz", "gasse_kies", "buden", "privatname", "P1")) {
            for (String action : List.of("streichen", "vorziehen", "aendern")) {
                assertNull(evaluate(step(action, id), ADD).next(), id);
            }
        }
        for (String bad : List.of(step("streichen", "werft_halle"), step("aendern", "werft_halle", "", "kaigasse", ""),
            step("vorziehen", "werft_halle", "haus", "", ""), step("neu", "weg_zwei", "weg", "uferweg", "dorf"),
            step("neu", "neubau", "haus", "hain", "stadt"), step("neu", "ungewiss", "unbekannt", "kaigasse", "dorf"),
            step("aendern", "garten", "weg", "", ""), step("aendern", "post", "", "grundstueck", ""))) {
            assertNull(evaluate(bad, ADD).next(), bad);
        }
        assertNull(evaluate(ADD, ADVANCE, DROP).next());
        assertNull(evaluate(DROP, DROP).next());
        assertNull(evaluate().next());
        for (String bad : List.of("Privatname", "System", "KI", "42", " ", "x".repeat(161), "Wort – Wort")) {
            assertNull(PlanRules.evaluate(snapshot(), response(ADVANCE).replace(WHY, bad), true).next(), bad);
        }
        String good = response(ADVANCE);
        assertNull(PlanRules.evaluate(snapshot(), good, false).next());
        for (String broken : List.of("", "{", "null", "{}", good.substring(0, good.length() - 1), good + "!", good.replace("true", "false"),
            good.replace("true", "1"), good.replace("bau", "strassen"), good.replace("true", "true,\"extra\":0"))) {
            assertNull(PlanRules.evaluate(snapshot(), broken, true).next(), broken);
        }
    }

    @Test
    void sevenDaysAcrossRestarts() throws IOException {
        for (String id : List.of("garten", "weide", "hofhaus", "kontor", "kaihaeuser", "werft_dock")) {
            adopt(evaluate(step("streichen", id)));
        }
        assertTrue(evaluate(step("streichen", "holzplatz")).status().contains("Streichgrenze"));
        for (int i = 0; i < 7; i++) {
            world.next();
        }
        assertFalse(evaluate(step("streichen", "holzplatz")).status().contains("Streichgrenze"));
    }

    @Test
    void oldFrozenPlanWithoutHistory() throws Exception {
        var file = folder.resolve("plan.json");
        var old = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        old.remove("nachtraege");
        String contents = old.get("entwurf") + "\n" + old.get("zielplan");
        var sha = java.security.MessageDigest.getInstance("SHA-256");
        old.addProperty("pruefsumme", java.util.HexFormat.of().formatHex(sha.digest(contents.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        Files.writeString(file, old.toString());
        Files.delete(folder.resolve("stadtentwurf.json"));
        Plan loaded = read();
        assertTrue(loaded.frozen());
        assertEquals(1, loaded.base());
        assertEquals(0, loaded.history().count());
    }

    @Test
    void newBaseWinsAndStartedWorkRemains() throws IOException {
        adopt(evaluate(ADD, DROP));
        adopt(evaluate(step("neu", "zweites_haus", "bank", "uferweg", "stadt")));
        place.begin("vogelhaus", new Plot(21, 9, 1), "kleines_haus", 4, 0);
        assertNull(evaluate(step("streichen", "kleines_haus")).next());
        for (String name : List.of("stadtentwurf.json", "zielplan.json")) {
            var file = JsonParser.parseString(Example.text(name)).getAsJsonObject();
            file.addProperty("fassung", 2);
            Files.writeString(folder.resolve(name), file.toString());
        }
        plan = read();
        assertEquals(2, plan.base());
        assertEquals(0, plan.history().count());
        assertTrue(place.replan(plan.town().plan()));
        assertEquals("vogelhaus", intent("kleines_haus").work());
        assertNotNull(intent("garten"));
        assertFalse(place.plan().intents().stream().anyMatch(one -> one.id().equals("zweites_haus")));
    }

    @Test
    void sixtyDaysOfBadAdvice() throws IOException {
        List<String> core = place.plan().intents().stream().filter(one -> one.weight() == Intent.Weight.KERN).map(Intent::id).toList();
        int before = place.buildings().size();
        int accepted = 0;
        for (int day = 0; day < 60; day++) {
            world.next();
            Situation town = snapshot();
            String fake = switch (day % 4) {
                case 0 -> "{";
                case 1 -> response(step("streichen", "werft_halle"), DROP);
                case 2 -> response(ADD, ADVANCE, DROP);
                default -> response(town.open().reversed().stream().filter(one -> one.weight() != Intent.Weight.KERN)
                    .limit(2).map(one -> step("streichen", one.id())).toArray(String[]::new));
            };
            var result = PlanRules.evaluate(town, fake, true);
            if (result.next() != null) {
                adopt(result);
                accepted++;
            }
            core.forEach(id -> assertEquals(Intent.Weight.KERN, intent(id).weight()));
        }
        assertTrue(accepted > 0);
        assertTrue(place.buildings().size() > before + 3);
    }
}
