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
    void readsTheOldFileAndSettlesParallelReservationsInEitherOrder() throws IOException {
        Files.writeString(folder.resolve("konto.json"), """
            {"date":"2027-01-01","dollars":0.25,"last":{"hafen":1798847700000}}""");
        var budget = restart(0);
        assertEquals(0.25, budget.spent());
        assertNotNull(budget.problem("hafen", false, 0.1, 1));
        var first = budget.reserve(0.5, 1);
        var second = budget.reserve(0.25, 1);
        assertNull(budget.reserve(0.01, 1));
        assertEquals(1, restart(1).spent());
        budget.settle(second, 0.1);
        budget.settle(first, 0.05);
        assertEquals(0.4, restart(1).spent(), 1e-9);
        assertNotNull(restart(1).problem("hafen", false, 0.1, 1));
        assertNull(restart(900).problem("hafen", false, 0.1, 1));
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
