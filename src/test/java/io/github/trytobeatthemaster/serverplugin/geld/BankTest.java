package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BankTest {

    private static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-24T18:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final UUID anna = UUID.randomUUID();
    private final UUID ben = UUID.randomUUID();
    private final TestClock clock = new TestClock();
    private int changes;
    private final Bank bank = new Bank(clock, () -> changes++);

    @Test
    void newAccountStartsWithStartMoneyOnce() {
        assertEquals(Bank.START, bank.balance(anna));
        assertTrue(bank.register(anna, "Anna"));
        assertFalse(bank.register(anna, "Anna"));
        assertEquals(Bank.START, bank.balance(anna));
        assertEquals(1, bank.history(anna).size());
        assertEquals(anna, bank.find("aNNa").orElseThrow());
    }

    @Test
    void gamesShowOnlyTheirNetResult() {
        assertTrue(bank.play(anna, -10, "Roulette"));
        assertTrue(bank.play(anna, -20, "Roulette"));
        assertTrue(bank.play(anna, 40, "Roulette"));
        assertEquals(Bank.START + 10, bank.balance(anna));
        assertEquals(2, bank.history(anna).size());
        assertEquals(10, bank.history(anna).getFirst().amount());
        assertFalse(bank.play(anna, -Bank.START - 11, "Roulette"));
        assertEquals(Bank.START + 10, bank.balance(anna));
        clock.now = clock.now.plus(Duration.ofHours(1));
        bank.play(anna, -5, "Roulette");
        assertEquals(3, bank.history(anna).size());
    }

    @Test
    void withdrawNeverOverdraws() {
        assertFalse(bank.withdraw(anna, Bank.START + 1, "Glühwein"));
        assertEquals(Bank.START, bank.balance(anna));
        assertTrue(bank.withdraw(anna, Bank.START, "Glühwein"));
        assertEquals(0, bank.balance(anna));
        assertTrue(bank.withdraw(anna, 0, "Gratis"));
        assertEquals("Glühwein", bank.history(anna).getFirst().text());
    }

    @Test
    void negativeAmountsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> bank.withdraw(anna, -5, "x"));
        assertThrows(IllegalArgumentException.class, () -> bank.deposit(anna, -5, "x"));
        assertThrows(IllegalArgumentException.class, () -> bank.earn(anna, Source.SALES, -5, "x"));
        assertThrows(IllegalArgumentException.class, () -> bank.transfer(anna, ben, -5, "x", "x"));
        assertThrows(IllegalArgumentException.class, () -> bank.transfer(anna, anna, 5, "x", "x"));
        assertEquals(Bank.START, bank.balance(anna));
    }

    @Test
    void transferKeepsTheSum() {
        assertTrue(bank.transfer(anna, ben, 30, "An Ben", "Von Anna"));
        assertFalse(bank.transfer(anna, ben, 71, "An Ben", "Von Anna"));
        assertEquals(70, bank.balance(anna));
        assertEquals(130, bank.balance(ben));
        assertEquals("Von Anna", bank.history(ben).getFirst().text());
    }

    @Test
    void earningStopsAtDailyLimitPerSource() {
        long limit = Source.SALES.perDay();
        assertEquals(limit - 10, bank.earn(anna, Source.SALES, limit - 10, "Spiel"));
        assertEquals(10, bank.earn(anna, Source.SALES, 25, "Spiel"));
        assertEquals(0, bank.earn(anna, Source.SALES, 25, "Spiel"));
        assertEquals(5, bank.earn(anna, Source.FINDS, 5, "Fund"));
        assertEquals(5, bank.earn(ben, Source.SALES, 5, "Spiel"));
        assertEquals(Bank.START + limit + 5, bank.balance(anna));
        clock.now = clock.now.plus(Duration.ofHours(6));
        assertEquals(limit, bank.leftToday(anna, Source.SALES));
        assertEquals(25, bank.earn(anna, Source.SALES, 25, "Spiel"));
    }

    @Test
    void repeatedEarningsShareOneEntry() {
        bank.earn(anna, Source.SALES, 3, "Verkauf");
        bank.earn(anna, Source.SALES, 4, "Verkauf");
        assertEquals(7, bank.history(anna).getFirst().amount());
        assertEquals(2, bank.history(anna).size());
        clock.now = clock.now.plus(Duration.ofMinutes(11));
        bank.earn(anna, Source.SALES, 4, "Verkauf");
        assertEquals(3, bank.history(anna).size());
        assertEquals(Bank.START + 11, bank.balance(anna));
    }

    @Test
    void historyIsLimited() {
        for (int i = 1; i <= 30; i++) {
            bank.deposit(anna, i, "Buchung " + i);
        }
        assertEquals(Bank.HISTORY, bank.history(anna).size());
        assertEquals(30, bank.history(anna).getFirst().amount());
    }

    @Test
    void everythingSurvivesTheFile() {
        bank.register(anna, "Anna");
        bank.register(ben, "Ben");
        bank.earn(anna, Source.SALES, 40, "Erster\tPlatz\n");
        bank.set(ben, 1234, "Neu gesetzt");
        Bank copy = new Bank(clock, () -> { });
        assertEquals(List.of(), copy.load(bank.lines()));
        assertEquals(bank.lines(), copy.lines());
        assertEquals(1234, copy.balance(ben));
        assertEquals(Source.SALES.perDay() - 40, copy.leftToday(anna, Source.SALES));
        assertEquals("Erster Platz ", copy.history(anna).getFirst().text());
    }

    @Test
    void brokenLinesAreReportedAndSkipped() {
        bank.deposit(anna, 5, "x");
        List<String> lines = new java.util.ArrayList<>(bank.lines());
        lines.add("konto\tkaputt");
        assertEquals(List.of("konto\tkaputt"), bank.load(lines));
        assertEquals(Bank.START + 5, bank.balance(anna));
    }

    @Test
    void readingChangesNothing() {
        bank.balance(anna);
        bank.leftToday(anna, Source.SALES);
        bank.history(anna);
        assertEquals(0, changes);
    }
}
