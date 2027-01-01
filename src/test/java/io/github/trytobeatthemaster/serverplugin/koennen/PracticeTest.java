package io.github.trytobeatthemaster.serverplugin.koennen;

import static io.github.trytobeatthemaster.serverplugin.koennen.Field.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PracticeTest {
    private static final Progress.Thresholds TIMES = new Progress.Thresholds(5, 15);

    private enum Player {
        SAMMLER, BAUMEISTER, KAEMPFERIN, GELEGENHEIT, FARMTRICKSER
    }

    private static Practice.Spot spot(int x) {
        return new Practice.Spot("Welt", x, 20, 3);
    }

    @Test
    void twelveWeeks() {
        for (Player player : Player.values()) {
            Progress progress = new Progress();
            int learned = 0;
            for (int day = 0; day < 12 * 7; day++) {
                Instant noon = LocalDate.of(2026, 2, 1).plusDays(day).atTime(LocalTime.NOON).atZone(Progress.BERLIN).toInstant();
                Practice practice = new Practice();
                int before = learned;
                int minutes = player == Player.GELEGENHEIT ? (day % 7 == 0 ? 15 : 0) : 30;
                for (int minute = 0; minute < minutes; minute++) {
                    for (int second = 0; second < 60; second++) {
                        int x = minute * 60 + second;
                        String kind = second % 10 == 0 ? "a" : "b";
                        if (second % 5 == 0) {
                            switch (player) {
                                case SAMMLER -> practice.breakAt(spot(x), minute % 2 == 0 ? BERGBAU : HOLZ, kind, false);
                                case BAUMEISTER -> practice.place(spot(x), BAUEN, kind);
                                case KAEMPFERIN -> practice.fight(spot(x * 2), kind, false);
                                case GELEGENHEIT -> practice.act(LEUTE, kind);
                                case FARMTRICKSER -> {
                                    practice.place(spot(x), BAUEN, kind);
                                    practice.breakAt(spot(x), BERGBAU, kind, true);
                                    practice.fight(spot(x * 2), kind, true);
                                    practice.fight(spot(1), kind, false);
                                    practice.fish(spot(2), kind);
                                    practice.travel(spot(x * 4), kind, false);
                                    practice.travel(spot(second % 15), kind, true);
                                }
                            }
                        }
                        assertEquals(second == 59, practice.tick(second % 5 == 1));
                    }
                    long old = total(progress);
                    practice.finish(progress);
                    assertTrue(total(progress) - old <= 60_000);
                    if (progress.learn(TIMES, noon.plusSeconds(minute * 60L)) != null) {
                        learned++;
                    }
                }
                assertTrue(learned - before <= 1);
            }
            switch (player) {
                case SAMMLER -> {
                    assertEquals(21, progress.hours(BERGBAU));
                    assertEquals(21, progress.hours(HOLZ));
                    assertEquals(4, learned);
                }
                case BAUMEISTER -> {
                    assertEquals(42, progress.hours(BAUEN));
                    assertEquals(Set.of(Talent.ARM, Talent.REIHE), progress.learned);
                }
                case KAEMPFERIN -> {
                    assertEquals(42, progress.hours(KAMPF));
                    assertEquals(2, learned);
                }
                case GELEGENHEIT -> {
                    assertEquals(3, progress.hours(LEUTE));
                    assertEquals(0, learned);
                }
                case FARMTRICKSER -> {
                    assertEquals(0, total(progress));
                    assertEquals(0, learned);
                }
            }
        }
    }

    private static long total(Progress progress) {
        return progress.millis.values().stream().mapToLong(Long::longValue).sum();
    }

    @Test
    void partialAndSimultaneousWork() {
        Practice practice = new Practice();
        Progress progress = new Progress();
        for (int i = 0; i < 60; i++) {
            practice.act(FELD, "a");
            practice.act(HOLZ, "b");
            practice.tick(true);
        }
        practice.finish(progress);
        assertEquals(30_000, progress.millis.get(FELD));
        assertEquals(30_000, progress.millis.get(HOLZ));
        practice.act(BERGBAU, "c");
        practice.tick(true);
        practice.act(BERGBAU, "d");
        practice.tick(true);
        practice.finish(progress);
        assertEquals(2_000, progress.millis.get(BERGBAU));
    }

    @Test
    void motionlessAndRepeatedWork() {
        Progress progress = new Progress();
        Practice practice = new Practice();
        long last = Long.MAX_VALUE;
        for (int minute = 0; minute <= 10; minute++) {
            long before = total(progress);
            for (int i = 0; i < 60; i++) {
                practice.act(HANDWERK, minute == 10 && i % 2 == 0 ? "Truhe" : "Brett");
                practice.tick(minute > 0);
            }
            practice.finish(progress);
            long time = total(progress) - before;
            if (minute == 0) {
                assertEquals(0, time);
            } else if (minute == 10) {
                assertEquals(60_000, time);
            } else {
                assertTrue(time > 0 && time < last);
                last = time;
            }
        }
    }

    @Test
    void placingAndRetrievingAndAStationaryRodNeverPay() {
        Practice practice = new Practice();
        Progress progress = new Progress();
        for (int i = 0; i < 60; i++) {
            practice.place(spot(i), HOLZ, "Setzling");
            practice.breakAt(spot(i), null, "Setzling", true);
            practice.fish(spot(12), "Fisch");
            practice.tick(true);
        }
        assertFalse(practice.finish(progress));
        for (int i = 0; i < 60; i++) {
            practice.fish(spot(i), "Fisch");
            practice.tick(false);
        }
        assertFalse(practice.finish(progress));
        assertEquals(0, total(progress));
    }

    @Test
    void noDoubleTimeOrCreditForDistantActivity() {
        Practice practice = new Practice();
        Progress progress = new Progress();
        for (int i = 0; i < 60; i++) {
            if (i < 2 || i > 55) {
                practice.act(BAUEN, "Brett");
                practice.act(BERGBAU, "Stein");
            }
            practice.tick(i < 2);
        }
        practice.finish(progress);
        assertEquals(7000, total(progress));
        assertEquals(3500, progress.millis.get(BERGBAU));
    }

    @Test
    void distinctTripsAndCircles() {
        Progress progress = new Progress();
        Practice practice = new Practice();
        for (int lap = 0; lap < 4; lap++) {
            for (int i = 0; i < 60; i++) {
                practice.travel(spot(lap == 0 ? 4 * Math.min(i, 59 - i) : 4 * i), "Weg", lap != 1);
                practice.tick(true);
            }
            practice.finish(progress);
            if (lap < 2) {
                assertEquals(0, total(progress));
            }
            if (lap == 2) {
                assertTrue(total(progress) > 0);
            }
        }
        assertEquals(0, progress.hours(BAUEN));
        assertTrue(total(progress) <= 60_000);
    }
}
