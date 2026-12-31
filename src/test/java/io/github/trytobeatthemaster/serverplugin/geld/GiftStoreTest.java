package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GiftStoreTest {

    private final UUID anna = UUID.randomUUID();
    private final UUID tom = UUID.randomUUID();
    private final Logger logger = Logger.getAnonymousLogger();
    @TempDir
    private Path folder;

    @BeforeEach
    void setUp() {
        logger.setLevel(Level.OFF);
    }

    private GiftStore open() {
        return new GiftStore(folder.resolve("geschenke"), logger);
    }

    @Test
    void giftsWaitForTheirReceiverAcrossRestarts() {
        assertTrue(open().add(new GiftStore.Parcel(anna, "Tom", "", new byte[] {1, 2, 3})));
        assertTrue(open().add(new GiftStore.Parcel(tom, "Anna", "Für dich ❄", new byte[] {4})));

        var parcel = List.copyOf(open().of(anna).values()).getFirst();
        assertEquals("Tom", parcel.from());
        assertEquals("", parcel.text());
        assertArrayEquals(new byte[] {1, 2, 3}, parcel.item());
        assertEquals("Für dich ❄", List.copyOf(open().of(tom).values()).getFirst().text());
    }

    @Test
    void deliveredGiftsAreGoneForGood() {
        GiftStore store = open();
        store.add(new GiftStore.Parcel(anna, "Tom", "", new byte[] {1}));
        store.of(anna).keySet().forEach(store::remove);
        assertTrue(store.of(anna).isEmpty());
        assertTrue(open().of(anna).isEmpty());
    }

    @Test
    void brokenGiftStaysOnDiskAndDoesNotStopTheOthers() throws IOException {
        open().add(new GiftStore.Parcel(anna, "Tom", "", new byte[] {1}));
        Path broken = folder.resolve("geschenke").resolve("1-kaputt.geschenk");
        Files.writeString(broken, "kein Geschenk");
        assertEquals(1, open().of(anna).size());
        assertTrue(Files.exists(broken));
    }

    @Test
    void failedSaveKeepsTheGiftWithItsOwner() throws IOException {
        Files.writeString(folder.resolve("geschenke"), "Hier steht eine Datei im Weg");
        GiftStore store = open();
        assertFalse(store.add(new GiftStore.Parcel(anna, "Tom", "", new byte[] {1})));
        assertTrue(store.of(anna).isEmpty());
    }
}
