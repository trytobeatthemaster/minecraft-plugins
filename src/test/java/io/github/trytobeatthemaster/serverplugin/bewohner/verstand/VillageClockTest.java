package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VillageClockTest {

    @Test
    void sprintDoesNotAgeMemories() {
        VillageClock clock = new VillageClock(0);
        // 24000 Ticks in einer Sekunde, dabei bleibt nur der Vorrat für Ruckler
        for (int i = 0; i < 24_000; i++) {
            clock.tick(i / 24, true, false);
        }
        assertTrue(clock.time() <= 125, "Dorfzeit " + clock.time());
    }

    @Test
    void normalSpeedCountsEveryTick() {
        VillageClock clock = new VillageClock(100);
        for (int i = 0; i < 2000; i++) {
            clock.tick(i * 50L, true, false);
        }
        assertEquals(2100, clock.time());
    }

    @Test
    void standsStillWhileNobodyPlays() {
        VillageClock clock = new VillageClock(7);
        for (int i = 0; i < 2000; i++) {
            clock.tick(i * 50L, false, false);
        }
        assertEquals(7, clock.time());
    }

    @Test
    void tellsHowLongTheDayStillTakes() {
        assertEquals(20, new VillageClock(3 * VillageClock.DAY).minutesLeft());
        assertEquals(10, new VillageClock(VillageClock.DAY / 2).minutesLeft());
        assertEquals(1, new VillageClock(VillageClock.DAY - 1).minutesLeft());
    }

    @Test
    void sleepingThroughTheNightCounts() {
        VillageClock clock = new VillageClock(0);
        clock.slept(11_000);
        assertEquals(11_000, clock.time());
    }
}
