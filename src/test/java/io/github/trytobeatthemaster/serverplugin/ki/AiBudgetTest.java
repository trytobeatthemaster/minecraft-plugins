package io.github.trytobeatthemaster.serverplugin.ki;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AiBudgetTest {

    private static final UUID ALEX = new UUID(1, 1);
    private static final UUID SAM = new UUID(2, 2);

    @TempDir
    private Path folder;
    private LocalDate today = LocalDate.of(2026, 12, 31);

    private AiBudget budget(int perPlayer, int perServer, double dollars) {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return new AiBudget(folder.resolve("ki/verbrauch.json"), new AiBudget.Limits(perPlayer, perServer, dollars), () -> today, logger);
    }

    @Test
    void stopsAtEachLimitAndStartsAgainTheNextDay() {
        AiBudget budget = budget(2, 3, 1);
        budget.spend(ALEX, 0.1);
        assertTrue(budget.allows(ALEX));
        budget.spend(ALEX, 0.1);
        assertFalse(budget.allows(ALEX));
        assertTrue(budget.allows(SAM));
        budget.spend(SAM, 0.1);
        assertFalse(budget.allows(SAM), "Grenze des Servers");
        today = today.plusDays(1);
        assertTrue(budget.allows(ALEX));
        assertEquals(0, budget.dollars());
        budget.spend(SAM, 1);
        assertFalse(budget.allows(ALEX), "Geld ist alle");
    }

    @Test
    void countsRefusedAnswersByReason() {
        AiBudget budget = budget(80, 300, 1);
        budget.refuse("Geschenk");
        budget.refuse("Geschenk");
        budget.refuse("unflätig");
        budget.spend(ALEX, 0);
        assertEquals(Map.of("Geschenk", 2, "unflätig", 1), budget(80, 300, 1).refused());
        today = today.plusDays(1);
        assertEquals(Map.of(), budget.refused());
    }

    /** Dateien von gestern kennen das Feld noch nicht. */
    @Test
    void readsOlderFiles() throws IOException {
        Files.createDirectories(folder.resolve("ki"));
        Files.writeString(folder.resolve("ki/verbrauch.json"), "{\"date\":\"2026-12-31\",\"answers\":3,\"dollars\":0.1,\"players\":{}}");
        AiBudget budget = budget(80, 300, 1);
        assertEquals(3, budget.answers());
        assertEquals(Map.of(), budget.refused());
    }

    @Test
    void survivesARestart() throws IOException {
        budget(80, 300, 0.25).spend(ALEX, 0.0002);
        AiBudget next = budget(80, 300, 0.25);
        assertEquals(1, next.of(ALEX));
        assertEquals(1, next.answers());
        assertEquals(0.0002, next.dollars(), 1e-12);
        Files.writeString(folder.resolve("ki/verbrauch.json"), "{kaputt");
        assertEquals(0, budget(80, 300, 0.25).answers());
    }

    @Test
    void zeroMeansNever() {
        assertFalse(budget(0, 300, 1).allows(ALEX));
        assertFalse(budget(80, 300, 0).allows(ALEX));
    }

    @Test
    void restsAfterSeveralFailures() {
        AiHealth health = new AiHealth();
        assertFalse(health.failed("überlastet", false, 0));
        assertFalse(health.failed("überlastet", false, 0));
        assertFalse(health.rests(0));
        assertTrue(health.failed("überlastet", false, 0));
        assertTrue(health.rests(AiHealth.PAUSE - 1));
        assertEquals("Pause für noch 5 min: überlastet", health.describe(0));
        assertFalse(health.rests(AiHealth.PAUSE));
        assertTrue(health.failed("überlastet", false, AiHealth.PAUSE), "nach der Pause genügt ein Fehler");
        health.worked();
        assertFalse(health.rests(AiHealth.PAUSE));
        assertFalse(health.failed("überlastet", false, 0));
    }

    @Test
    void aWrongKeyEndsItAtOnce() {
        AiHealth health = new AiHealth();
        assertTrue(health.failed("Schlüssel abgelehnt", true, 0));
        assertFalse(health.failed("Schlüssel abgelehnt", true, 1), "nur einmal melden");
        assertTrue(health.rests(Long.MAX_VALUE / 2));
        health.worked();
        assertFalse(health.rests(0));
    }
}
