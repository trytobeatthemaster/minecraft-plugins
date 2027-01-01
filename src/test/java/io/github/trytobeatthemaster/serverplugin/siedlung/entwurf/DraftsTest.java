package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts.Loaded;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts.Plan;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DraftsTest {

    @TempDir
    private Path folder;

    @BeforeEach
    void bring() throws IOException {
        for (String name : new String[] {Drafts.DRAFT, Drafts.TARGET, Drafts.SHEET}) {
            write(name, Example.object(name));
        }
    }

    private void write(String name, JsonObject content) throws IOException {
        Files.writeString(folder.resolve(name), content.toString());
    }

    private Loaded load() {
        return Drafts.load(folder, Catalog.standard(), Set.of(), Set.of());
    }

    private void version(int version) throws IOException {
        for (String name : new String[] {Drafts.DRAFT, Drafts.TARGET}) {
            JsonObject content = Example.object(name);
            content.addProperty("fassung", version);
            write(name, content);
        }
    }

    private Plan found() throws IOException {
        Plan plan = load().plan().orElseThrow();
        assertFalse(plan.frozen());
        Drafts.freeze(folder, plan);
        return plan;
    }

    @Test
    void readsNameStyleAndLooks() {
        Plan plan = load().plan().orElseThrow();
        assertEquals("Beispielhafen", plan.name());
        assertEquals("raureifhafen", plan.style());
        assertEquals("hafenhaus", plan.look("uferhaeuser").orElseThrow());
        assertTrue(plan.look("brunnen").isEmpty());
        assertEquals(5, plan.layout().streets().size());
        assertEquals(plan.town().plan().lots().size(), plan.layout().places().size());
    }

    @Test
    void nothingThereIsNoPlan() throws IOException {
        Files.delete(folder.resolve(Drafts.TARGET));
        assertTrue(load().plan().isEmpty());
    }

    /** Nach der Gründung zählt nur die Kopie, bis eine höhere Fassung kommt. */
    @Test
    void theFrozenPlanStays() throws IOException {
        found();
        JsonObject same = Example.object(Drafts.DRAFT);
        same.addProperty("lage", "Etwas anderes.");
        write(Drafts.DRAFT, same);
        assertEquals("Ein erfundener Ort am Wasser, nur für Tests.", load().plan().orElseThrow().draft().get("lage").getAsString());
        Files.writeString(folder.resolve(Drafts.DRAFT), "{ kaputt");
        Loaded broken = load();
        assertEquals(1, broken.plan().orElseThrow().version());
        assertFalse(broken.notes().isEmpty());
        version(3);
        assertEquals(3, load().plan().orElseThrow().version());
        version(2);
        assertEquals(3, load().plan().orElseThrow().version());
    }

    @Test
    void aRefusedVersionChangesNothing() throws IOException {
        found();
        version(2);
        JsonObject bad = Example.object(Drafts.DRAFT);
        bad.addProperty("fassung", 2);
        bad.add("frei", new com.google.gson.JsonArray());
        write(Drafts.DRAFT, bad);
        Loaded loaded = load();
        assertEquals(1, loaded.plan().orElseThrow().version());
        assertTrue(loaded.notes().getFirst().contains("Abgelehnt"));
    }

    @Test
    void aDamagedCopyFallsBackOneVersion() throws IOException {
        found();
        version(2);
        load();
        String text = Files.readString(folder.resolve(Drafts.FROZEN));
        Files.writeString(folder.resolve(Drafts.FROZEN), text.replace("Kaigasse", "Kargasse"));
        version(1);
        assertEquals(1, load().plan().orElseThrow().version());
        // Ohne beide Kopien weiß niemand, was schon wo steht
        Files.delete(folder.resolve(Drafts.BEFORE));
        assertTrue(load().plan().isEmpty());
    }

    @Test
    void anAmendmentIsTakenOnce() throws IOException {
        found();
        write(Drafts.AMENDMENT, com.google.gson.JsonParser.parseString("""
            {"format":2,"ort":"beispiel","stand":"Beispiel","zu_fassung":1,"grund":"Es wird voll.","streichen":["garten"],
            "neu":[{"id":"sternwarte","etappe":"staedtchen","art":"neubau","bau":"sternwarte","wo":["huegelhof"],"warum":"Dort ist es dunkel."}]}
            """).getAsJsonObject());
        Plan plan = load().plan().orElseThrow();
        assertEquals(2, plan.version());
        assertEquals(2, plan.town().plan().version());
        assertTrue(plan.town().plan().intents().stream().anyMatch(intent -> intent.work().equals("sternwarte")));
        assertTrue(plan.town().plan().intents().stream().noneMatch(intent -> intent.id().equals("garten")));
        assertEquals(plan.layout(), load().plan().orElseThrow().layout());
        assertEquals(2, load().plan().orElseThrow().version());
    }

    /** So kommt ein Ort, der schon steht, zu Kai und Tor: mit einer höheren Fassung beider Dateien. */
    @Test
    void aNewVersionBringsQuaysAndWalls() throws IOException {
        found();
        HarbourTown town = new HarbourTown();
        write(Drafts.DRAFT, town.draft());
        write(Drafts.TARGET, town.target());
        Loaded next = load();
        assertEquals(2, next.plan().orElseThrow().version(), next.notes().toString());
        assertTrue(next.plan().orElseThrow().layout().place(110).isPresent());
    }

    private static JsonObject shipped(String name, int version, String stand) {
        JsonObject content = Example.object(name);
        content.addProperty("fassung", version);
        content.addProperty("stand", stand);
        return content;
    }

    private int shipped(int version, String stand) {
        return Drafts.load(folder, name -> shipped(name, version, stand), Catalog.standard(), Set.of(), Set.of()).plan().orElseThrow().version();
    }

    /** So kommen neue Stadtpläne mit dem Plugin, ohne dass jemand Dateien auf den Server legt. */
    @Test
    void thePluginBringsNewerPlans() throws IOException {
        assertEquals(2, shipped(2, "Beispiel"));
        found();
        assertEquals(1, shipped(2, "andere Karte"));
        assertEquals(2, shipped(2, "Beispiel"));
        assertEquals(2, load().plan().orElseThrow().version(), "übernommen heißt auch eingefroren");
        version(4);
        assertEquals(4, shipped(3, "Beispiel"));
    }

    @Test
    void aBadShippedPlanLeavesTheOneFromTheMap() {
        Loaded loaded = Drafts.load(folder, name -> {
            JsonObject content = shipped(name, 2, "Beispiel");
            content.add("frei", new com.google.gson.JsonArray());
            return content;
        }, Catalog.standard(), Set.of(), Set.of());
        assertEquals(1, loaded.plan().orElseThrow().version());
        assertTrue(loaded.notes().stream().anyMatch(note -> note.startsWith("stadtentwurf.json aus dem Plugin: Abgelehnt")), loaded.notes().toString());
    }

    /** Ohne Ortsblatt, das liegt nur bei der Karte und nennt auch, wie viele Bauten der Ort haben darf. Der Rest muss hier schon stimmen. */
    @Test
    void shippedPlansAreSound() throws Exception {
        Path places = Path.of(Drafts.class.getResource("/siedlung/orte").toURI());
        try (Stream<Path> found = Files.list(places)) {
            for (Path place : found.toList()) {
                JsonObject draft = object(place.resolve(Drafts.DRAFT));
                JsonObject target = object(place.resolve(Drafts.TARGET));
                assertEquals(place.getFileName().toString(), draft.get("ort").getAsString());
                for (String same : new String[] {"ort", "stand", "fassung"}) {
                    assertEquals(draft.get(same), target.get(same), same);
                }
                List<String> refused = DraftCheck.check(draft, new DraftCheck.Setting(null, Catalog.standard(), Set.of(), Set.of())).lines().stream()
                    .filter(line -> line.startsWith("Abgelehnt") && !line.contains("der Ort darf höchstens")).toList();
                assertEquals(List.of(), refused);
                assertTrue(LayoutCheck.accepts(LayoutCheck.check(TownLayout.read(target.toString()),
                    TownDraft.read(draft.toString(), target.toString()).plan(), Catalog.standard())));
                try (Stream<Path> files = Files.list(place)) {
                    assertEquals(Set.of(Drafts.DRAFT, Drafts.TARGET), files.map(file -> file.getFileName().toString())
                        .collect(Collectors.toSet()), "Mehr gehört nicht ins öffentliche Repo");
                }
            }
        }
    }

    private static JsonObject object(Path file) throws IOException {
        return com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    @Test
    void aPlanWithOverlappingLotsIsNotTaken() throws IOException {
        found();
        HarbourTown town = new HarbourTown();
        town.lot(199, 517, 80, 7, 7, "west", "osttuerme");
        write(Drafts.DRAFT, town.draft());
        write(Drafts.TARGET, town.target());
        Loaded next = load();
        assertEquals(1, next.plan().orElseThrow().version());
        assertTrue(next.notes().contains("zielplan.json: Abgelehnt: Bauplatz 110 und 199 überschneiden sich"), next.notes().toString());
    }
}
