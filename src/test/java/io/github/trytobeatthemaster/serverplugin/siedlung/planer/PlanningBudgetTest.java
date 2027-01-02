package io.github.trytobeatthemaster.serverplugin.siedlung.planer;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlanningBudgetTest {
    @TempDir Path folder;

    private PlanningBudget restart(long seconds) {
        return new PlanningBudget(folder.resolve("konto.json"),
            Clock.fixed(Instant.parse("2027-01-01T23:55:00Z").plusSeconds(seconds), ZoneOffset.UTC));
    }

    @Test
    void cannotSendBeforeSaving() throws IOException {
        var budget = restart(0);
        Files.createDirectory(folder.resolve("konto.json.neu"));
        assertThrows(IOException.class, () -> budget.reserve("hafen", false, 0.1, 1));
        assertEquals(0, budget.spent());
    }

    @Test
    void onlyOneAtATime() {
        var budget = restart(0);
        assertTrue(budget.start());
        assertFalse(budget.start());
        budget.finish();
        assertTrue(budget.start());
        budget.rejected(true);
        assertNotNull(budget.problem("hafen", true, 0.1, 1));
        budget.rejected(false);
        assertNull(budget.problem("hafen", true, 0.1, 1));
    }

    @Test
    void waitsAcrossMidnightAndRestart() throws IOException {
        var budget = restart(0);
        assertTrue(budget.reserve("hafen", false, 0.6, 1));
        assertEquals(0.6, restart(1).spent());
        budget.settle(0.6, 0.25);
        assertEquals(0.25, restart(2).spent());
        assertNull(restart(2).problem("berg", false, 0.75, 1));
        assertNotNull(restart(2).problem("berg", true, 0.76, 1));
        assertEquals(0, restart(899).spent());
        assertNotNull(restart(899).problem("hafen", false, 0.6, 1));
        assertNull(restart(899).problem("hafen", true, 0.6, 1));
        assertTrue(restart(900).reserve("hafen", false, 0.6, 1));
        assertFalse(restart(901).reserve("hafen", true, 0.6, 1));
        Files.writeString(folder.resolve("konto.json"), "{");
        assertFalse(restart(902).reserve("hafen", true, 0.6, 1));
    }
}
