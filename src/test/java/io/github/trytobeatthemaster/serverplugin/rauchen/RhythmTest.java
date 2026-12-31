package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class RhythmTest {

    private static final int MINUTE = 1200;

    private static int nextAfter(Rhythm rhythm, double x, int from) {
        int now = from;
        while (!rhythm.due(x, 0, now)) {
            now += 100;
        }
        return now;
    }

    @Test
    void leavesLongPauses() {
        for (int seed = 0; seed < 50; seed++) {
            Rhythm rhythm = new Rhythm(20, new Random(seed), "");
            int first = nextAfter(rhythm, 0, 0);
            assertTrue(first >= 2 * MINUTE && first <= 8 * MINUTE + 100, "erste nach " + first);
            rhythm.rest(0, 0, first);
            int second = nextAfter(rhythm, 10, first) - first;
            assertTrue(second >= 15 * MINUTE && second <= 30 * MINUTE + 100, "nächste nach " + second);
        }
    }

    @Test
    void survivesARestart() {
        Rhythm before = new Rhythm(20, new Random(1), "");
        before.due(-500, 0, 0);
        before.rest(0, 0, 0);
        Rhythm after = new Rhythm(20, new Random(2), before.save());
        assertEquals(before.save(), after.save());
        assertTrue(nextAfter(after, 0, 1) >= 15 * MINUTE);
    }

    @Test
    void nobodyWatchedSoTheNextOneComesSooner() {
        Rhythm rhythm = new Rhythm(20, new Random(1), "");
        rhythm.rest(0, 0, 0);
        rhythm.unnoticed(0, 0, 0);
        int next = nextAfter(rhythm, 0, 1);
        assertTrue(next >= 4 * MINUTE && next <= 6 * MINUTE + 100, "nach " + next);
    }

    @Test
    void villagesAreIndependent() {
        Rhythm rhythm = new Rhythm(20, new Random(1), "");
        int due = nextAfter(rhythm, 0, 0);
        rhythm.rest(500, 0, due);
        assertTrue(rhythm.due(0, 0, due));
        assertFalse(rhythm.due(500, 0, due));
    }

    @Test
    void tooManyInARowHaveEffects() {
        Habit habit = new Habit();
        int coughs = 0;
        for (int i = 1; i < Habit.DIZZY_FROM; i++) {
            Habit.Effect effect = habit.draw(i * 60);
            assertTrue(effect != Habit.Effect.DIZZY && (i >= Habit.COUGH_FROM || effect == Habit.Effect.NONE), "Zug " + i);
            coughs += effect == Habit.Effect.COUGH ? 1 : 0;
        }
        assertTrue(coughs >= 2);
        assertEquals(Habit.Effect.DIZZY, habit.draw(Habit.DIZZY_FROM * 60));
        assertEquals(Habit.Effect.NONE, habit.draw(Habit.DIZZY_FROM * 60 + 60));
        Habit calm = new Habit();
        for (int i = 0; i < 100; i++) {
            assertEquals(Habit.Effect.NONE, calm.draw(i * 20 * 20));
        }
    }
}
