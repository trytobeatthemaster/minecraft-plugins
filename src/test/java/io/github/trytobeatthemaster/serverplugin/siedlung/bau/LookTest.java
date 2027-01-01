package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Wann gebaut wird und wer dabei zusehen darf. */
class LookTest {

    private static Goal goal(int stage, boolean ruin, int next, double share) {
        return new Goal(1, "haus", 0, 0, 0, stage, ruin, next, share);
    }

    @Test
    void theNextStageGrowsWithItsShare() {
        assertEquals(Optional.of(new Look.Wish(new Look(1, false), 0.3)), Look.NOTHING.toward(goal(0, false, 1, 0.3)));
        assertEquals(Optional.of(new Look.Wish(new Look(2, false), 0)), new Look(1, false).toward(goal(1, false, 2, 0)));
        assertTrue(new Look(1, false).toward(goal(1, false, 0, 0)).isEmpty());
    }

    @Test
    void whatShouldLongStandComesFirst() {
        assertEquals(Optional.of(new Look.Wish(new Look(2, false), 1)), Look.NOTHING.toward(goal(2, false, 3, 0.5)));
        assertEquals(Optional.of(new Look.Wish(new Look(1, true), 1)), Look.NOTHING.toward(goal(1, true, 1, 0.5)));
    }

    @Test
    void ruinsAreRestoredButNeverMade() {
        assertEquals(Optional.of(new Look.Wish(new Look(1, false), 0.5)), new Look(1, true).toward(goal(1, true, 1, 0.5)));
        assertTrue(new Look(1, false).toward(goal(1, true, 0, 0)).isEmpty());
    }

    @Test
    void nothingIsTornDownWhenTheRulesFallBack() {
        assertTrue(new Look(3, false).toward(goal(1, false, 2, 0.4)).isEmpty());
    }

    @Test
    void distanceDecidesHowItIsBuilt() {
        assertEquals(Audience.HAENDE, Audience.of(0, false));
        assertEquals(Audience.HAENDE, Audience.of(47.9, false));
        assertEquals(Audience.EINZELN, Audience.of(48, false));
        assertEquals(Audience.STILL, Audience.of(96.1, false));
        assertEquals(Audience.RUHE, Audience.of(20, true));
        assertEquals(Audience.RUHE, Audience.of(80, true));
        assertEquals(Audience.STILL, Audience.of(Double.POSITIVE_INFINITY, true));
    }

    @Test
    void distanceCountsFromTheEdge() {
        assertEquals(0, Audience.distance(5.5, 5.5, 0, 0, 9, 9));
        assertEquals(10, Audience.distance(20, 5, 0, 0, 9, 9));
        assertEquals(5, Audience.distance(-3, -4, 0, 0, 9, 9));
    }

    /** Ein Haus soll auch mit Aufholen noch eine gute Viertelstunde brauchen. */
    @Test
    void catchingUpStaysCalm() {
        double ticks = 600 / Pace.most(600);
        assertTrue(ticks > 15 * 60 * 20 * 0.55 && ticks < 13_000, () -> ticks + " Ticks");
        assertTrue(Pace.most(5) >= 1 / 40.0);
    }
}
