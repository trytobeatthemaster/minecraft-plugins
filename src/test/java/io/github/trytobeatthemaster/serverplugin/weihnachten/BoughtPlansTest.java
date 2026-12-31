package io.github.trytobeatthemaster.serverplugin.weihnachten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BoughtPlansTest {

    private final UUID anna = UUID.randomUUID();
    private final Logger logger = Logger.getAnonymousLogger();
    @TempDir
    private Path folder;
    private Path file;

    @BeforeEach
    void setUp() {
        logger.setLevel(Level.OFF);
        file = folder.resolve("neu").resolve("plaene.txt");
    }

    private BoughtPlans open() {
        return new BoughtPlans(file, logger);
    }

    @Test
    void everyPurchaseIsOneUse() {
        BoughtPlans plans = open();
        var first = plans.add("schlitten", anna);
        var second = plans.add("schlitten", anna);
        plans.remove(first.serial());

        BoughtPlans later = open();
        assertNull(later.get(first.serial()));
        assertEquals("schlitten", later.get(second.serial()).building());
        assertEquals(1, later.of(anna).size());
        assertTrue(later.of(UUID.randomUUID()).isEmpty());
    }

    @Test
    void brokenLinesSurviveTheNextSave() throws IOException {
        var permit = open().add("schlitten", anna);
        Files.writeString(file, Files.readString(file) + "kaputt\n");
        open().add("krippe", anna);
        assertNotNull(open().get(permit.serial()));
        assertEquals(2, open().of(anna).size());
        assertTrue(Files.readString(file).contains("kaputt"));
    }

    @Test
    void purchaseFailsWhenItCannotBeSaved() throws IOException {
        Files.writeString(folder.resolve("neu"), "Hier steht eine Datei im Weg");
        BoughtPlans plans = open();
        assertNull(plans.add("schlitten", anna));
        assertTrue(plans.of(anna).isEmpty());
    }
}
