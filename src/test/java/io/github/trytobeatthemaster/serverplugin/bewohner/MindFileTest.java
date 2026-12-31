package io.github.trytobeatthemaster.serverplugin.bewohner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.BondReason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Errand;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Incident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Needs;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MindFileTest {

    private static final UUID ID = new UUID(1, 2);

    @TempDir
    private Path folder;

    private static Mind lived() {
        Actor tom = TestActors.named("Tom");
        Mind mind = new Mind(ID, "berta", "Berta", true, Traits.of(ID));
        Chronicle chronicle = new Chronicle(new VillageClock(5000), 1, List.of());
        mind.pass(5000, Needs.Lodging.OUTDOORS);
        mind.planDay(3);
        mind.observe("farmer", true, null);
        mind.favour(new Point(1, 64, -3));
        mind.intend(new Errand("plaudern", new UUID(3, 3), 5000, 60_000, "Gerda grüßen"));
        chronicle.witnessed(Incident.by(tom, Topic.HILFE, ID), new Point(0, 64, 0), mind, List.of());
        chronicle.bond(mind, tom, 4, BondReason.ALLTAG);
        return mind;
    }

    @Test
    void savingAndLoadingKeepsEverything() {
        String json = MindFile.write(lived());
        assertEquals(json, MindFile.write(MindFile.mind(json).orElseThrow()));
        assertTrue(json.length() < 9000);
    }

    @Test
    void olderAndNewerFilesStillLoad() {
        // Nur das Nötigste, ein unbekanntes Feld, ein Thema und eine Handlung, die es nicht mehr gibt
        Mind mind = MindFile.mind("""
            {"version":7,"id":"%s","name":"Berta","fluegel":true,"needs":{"values":[10,20]},
             "memories":{"list":[{"incident":4,"topic":"ZAUBEREI","time":3,"weight":50}],"known":[4]},
             "errands":[{"deed":"fliegen","since":0,"until":9}],"plan":{"day":2,"deeds":{"MORGEN":"fliegen"}}}
            """.formatted(ID)).orElseThrow();
        assertEquals("Berta", mind.name());
        assertEquals(10, mind.needs().get(Need.SATT));
        assertEquals(70, mind.needs().get(Need.SICHERHEIT));
        assertTrue(mind.memories().all().isEmpty() && mind.errands().isEmpty());
        mind.pass(100, Needs.Lodging.INDOORS);
        mind.planDay(3);
        assertEquals(MindFile.write(mind), MindFile.write(MindFile.mind(MindFile.write(mind)).orElseThrow()));
    }

    @Test
    void brokenFileIsSetAside() throws IOException {
        Files.writeString(folder.resolve(ID + ".json"), "{\"id\":\"" + ID + "\",\"name\":\"Ber");
        MindStore store = new MindStore(folder, Logger.getAnonymousLogger());
        assertTrue(store.load(ID).join().isEmpty());
        assertTrue(Files.exists(folder.resolve(ID + ".json.defekt")));
        store.save(lived());
        assertEquals("Berta", store.load(ID).join().orElseThrow().name());
        store.close();
    }

    @Test
    void theDeadCanComeBack() {
        MindStore store = new MindStore(folder, Logger.getAnonymousLogger());
        store.save(lived());
        store.bury(lived(), "{id:\"minecraft:villager\"}", true);
        assertEquals(List.of(new MindStore.Lost(ID, "{id:\"minecraft:villager\"}", true)), store.graves().join());
        store.recall(ID);
        assertEquals("Berta", store.load(ID).join().orElseThrow().name());
        assertTrue(store.graves().join().isEmpty());
        store.bury(lived(), "{}", false);
        assertEquals(List.of(new MindStore.Lost(ID, "{}", false)), store.graves().join());
        store.close();
    }

    /** Die Welt war noch nicht gespeichert, als der Server abstürzte: Der Villager steht wieder da, die Datei ist im Archiv. */
    @Test
    void afterACrashTheMindComesFromTheArchive() {
        MindStore store = new MindStore(folder, Logger.getAnonymousLogger());
        store.bury(lived(), "{}", true);
        assertEquals("Berta", store.load(ID).join().orElseThrow().name());
        assertTrue(store.graves().join().isEmpty(), "sonst gäbe es ihn nach dem Zurückholen doppelt");
        store.close();
    }

    @Test
    void recallingNeverOverwritesTheLiving() {
        MindStore store = new MindStore(folder, Logger.getAnonymousLogger());
        store.bury(lived(), "{}", true);
        store.save(new Mind(ID, "berta", "Klara", true, Traits.of(ID)));
        store.recall(ID);
        assertEquals("Klara", store.load(ID).join().orElseThrow().name());
        store.close();
    }

    @Test
    void namesOfTheLongDeadAreFreeAgain() throws IOException {
        UUID other = new UUID(7, 7);
        Files.writeString(folder.resolve("dorf.json"), """
            {"time":5,"keys":{"berta":"%s","otto":"%s"},"dead":{"%s":1000,"%s":%d}}
            """.formatted(ID, other, ID, other, System.currentTimeMillis()));
        MindStore store = new MindStore(folder, Logger.getAnonymousLogger());
        MindStore.World world = store.world();
        assertEquals(Set.of("otto"), world.keys.keySet());
        assertEquals(Set.of(other), world.dead.keySet());
        store.close();
    }
}
