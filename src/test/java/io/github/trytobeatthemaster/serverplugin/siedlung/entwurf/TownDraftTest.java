package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Intent;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Lot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TownDraftTest {

    private static String file(String name) {
        try (var in = TownDraftTest.class.getResourceAsStream("/siedlung/beispiel/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static TownDraft read() {
        return TownDraft.read(file("stadtentwurf.json"), file("zielplan.json"));
    }

    @Test
    void beginsWithTwelveOldHousesAndThreeSites() {
        List<TownDraft.Old> beginning = read().beginning();
        for (TownDraft.Beginning kind : TownDraft.Beginning.values()) {
            assertEquals(kind == TownDraft.Beginning.BAUSTELLE ? 3 : 6,
                beginning.stream().filter(old -> old.beginning() == kind).mapToInt(TownDraft.Old::count).sum());
        }
    }

    /** Alles mit eigener Grundfläche hat im Zielplan so viele Bauplätze, wie der Entwurf davon will. */
    @Test
    void everyIntentHasItsLots() {
        Catalog catalog = Catalog.standard();
        List<Lot> lots = read().plan().lots();
        for (Intent intent : read().plan().intents()) {
            boolean land = catalog.find(intent.work()).orElseThrow().size() > 0;
            long own = lots.stream().filter(lot -> lot.intent().equals(intent.id())).count();
            assertEquals(land && intent.raises().isEmpty() ? intent.count() : 0, own, intent.id());
        }
        Set<Integer> numbers = new HashSet<>();
        assertTrue(lots.stream().allMatch(lot -> numbers.add(lot.id())));
        assertTrue(lots.stream().anyMatch(lot -> lot.kept() && lot.spot() == Spot.HOEHE));
    }

    @Test
    void whatIsLeftOutHasASensibleMeaning() {
        JsonObject draft = JsonParser.parseString(file("stadtentwurf.json")).getAsJsonObject();
        JsonObject bare = JsonParser.parseString("{\"id\":\"muehle_am_bach\",\"etappe\":\"dorf\",\"art\":\"neubau\","
            + "\"bau\":\"wassermuehle\",\"wo\":[\"oberer_platz\"],\"warum\":\"\"}").getAsJsonObject();
        draft.getAsJsonArray("vorhaben").add(bare);
        Intent intent = TownDraft.read(draft.toString(), file("zielplan.json")).plan().intents().getLast();
        assertEquals(new Intent("muehle_am_bach", 1, "wassermuehle", 1, "", List.of("oberer_platz"), List.of(), Intent.Weight.GUT,
            Intent.When.IMMER, ""), intent);
    }

    @Test
    void draftAndLotsMustBelongTogether() {
        JsonObject draft = JsonParser.parseString(file("stadtentwurf.json")).getAsJsonObject();
        draft.addProperty("fassung", 2);
        assertThrows(JsonParseException.class, () -> TownDraft.read(draft.toString(), file("zielplan.json")));
        assertThrows(JsonParseException.class, () -> TownDraft.read("{}", "{}"));
    }

    @Test
    void theSheetNamesEveryWork() {
        JsonObject sheet = JsonParser.parseString(CatalogSheet.json(Catalog.standard())).getAsJsonObject();
        Catalog.standard().all().forEach(work -> {
            JsonObject one = sheet.getAsJsonObject(work.id());
            assertFalse(one.get("zweck").getAsString().isBlank(), work.id());
            assertTrue(Spot.find(one.get("lage").getAsString()).isPresent(), work.id());
        });
    }
}
