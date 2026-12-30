package io.github.trytobeatthemaster.serverplugin.punkte;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.trytobeatthemaster.serverplugin.punkte.CheckpointStore.Checkpoint;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CheckpointStoreTest {

    @TempDir
    Path folder;

    @Test
    void pointsSurviveSaving() throws IOException {
        CheckpointStore store = new CheckpointStore(folder);
        UUID player = UUID.randomUUID();
        List<Checkpoint> points = List.of(
            new Checkpoint("Weihnachtsmarkt: Süd", "BELL", UUID.randomUUID(), "world", 1.5, 64, -20.25, 90, -10),
            new Checkpoint("Punkt 1", "COMPASS", UUID.randomUUID(), "kreativ", 0, 100, 0, 0, 0));
        assertEquals(List.of(), store.load(player));
        store.save(player, points);
        assertEquals(points, store.load(player));
        assertNotNull(CheckpointStore.find(points, "weihnachtsmarkt: süd"));
        assertEquals("Punkt 2", CheckpointStore.freeName(points));
    }

    @Test
    void brokenFileIsReportedInsteadOfLookingEmpty() throws IOException {
        UUID player = UUID.randomUUID();
        Files.writeString(folder.resolve(player + ".yml"), "punkte:\n- name: Haus\n");
        assertThrows(IOException.class, () -> new CheckpointStore(folder).load(player));
    }
}
