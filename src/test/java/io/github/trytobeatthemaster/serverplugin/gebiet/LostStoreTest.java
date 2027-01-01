package io.github.trytobeatthemaster.serverplugin.gebiet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LostStoreTest {

    private static final UUID TOM = new UUID(0, 1);
    private static final UUID ANNA = new UUID(0, 2);

    @TempDir
    Path folder;

    private LostStore store() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setLevel(Level.OFF);
        return new LostStore(folder.resolve("fundsachen"), logger);
    }

    @Test
    void bundlesSurviveARestartAndBelongToOnePerson() {
        LostStore store = store();
        assertTrue(store.isEmpty());
        assertTrue(store.add(new LostStore.Bundle(TOM, -8, 24, 7, new byte[] {1, 2, 3})));
        assertTrue(store.add(new LostStore.Bundle(TOM, 0, 0, 5, new byte[0])));
        LostStore again = store();
        assertTrue(again.of(ANNA).isEmpty());
        assertEquals(2, again.of(TOM).size());
        LostStore.Bundle full = again.of(TOM).values().stream().filter(bundle -> bundle.experience() == 7).findFirst().orElseThrow();
        assertEquals(-8, full.x());
        assertEquals(24, full.z());
        assertArrayEquals(new byte[] {1, 2, 3}, full.items());
    }

    @Test
    void handedOutBundlesNeverComeBack() {
        LostStore store = store();
        store.add(new LostStore.Bundle(TOM, 0, 0, 0, new byte[] {1}));
        assertTrue(store.remove(store.of(TOM).keySet().iterator().next()));
        assertTrue(store.isEmpty());
        assertTrue(store().isEmpty());
    }

    @Test
    void aBrokenFileStaysAndDoesNotHideTheOthers() throws IOException {
        store().add(new LostStore.Bundle(TOM, 0, 0, 0, new byte[] {1}));
        Path broken = folder.resolve("fundsachen/1-x.fund");
        Files.writeString(broken, "kaputt");
        assertEquals(1, store().of(TOM).size());
        assertTrue(Files.exists(broken));
    }
}
