package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShiftTest {

    private static final Goal OLD = new Goal(1, "stube", 1, 4, 4, 1, false, 0, 0);

    private static Goal goal(int number, int stage, boolean ruin, int next, double share) {
        return new Goal(number, "haus", number, 9, 9, stage, ruin, next, share);
    }

    private static Goal after(Goal morning, Goal evening, double part) {
        return new Shift(List.of(OLD, morning), List.of(OLD, evening)).at(part).getLast();
    }

    @Test
    void theDaysLoadsAreSpreadOverTheDay() {
        Goal morning = goal(2, 0, false, 1, 0.25);
        Goal evening = goal(2, 0, false, 1, 0.75);
        assertEquals(morning, after(morning, evening, 0));
        assertEquals(goal(2, 0, false, 1, 0.5), after(morning, evening, 0.5));
        assertEquals(evening, after(morning, evening, 1));
    }

    @Test
    void nothingIsFinishedBeforeTheEvening() {
        assertEquals(goal(2, 0, false, 1, 0.75), after(goal(2, 0, false, 1, 0.5), goal(2, 1, false, 0, 0), 0.5));
        assertEquals(goal(2, 1, false, 2, 0.75), after(goal(2, 1, false, 2, 0.5), goal(2, 2, false, 0, 0), 0.5));
        assertEquals(goal(2, 1, true, 1, 0.75), after(goal(2, 1, true, 1, 0.5), goal(2, 1, false, 0, 0), 0.5));
    }

    /** Fertig geworden und am selben Tag schon die nächste Stufe beschlossen. */
    @Test
    void theNextStageWaitsForTheLastOne() {
        assertEquals(goal(2, 0, false, 1, 0.75), after(goal(2, 0, false, 1, 0.5), goal(2, 1, false, 2, 0), 0.5));
    }

    @Test
    void whatIsNewStartsWithNothing() {
        Shift shift = new Shift(List.of(OLD), List.of(OLD, goal(2, 0, false, 1, 0.5)));
        assertEquals(List.of(OLD, goal(2, 0, false, 1, 0.25)), shift.at(0.5));
        assertEquals(List.of(OLD), Shift.resting(List.of(OLD)).at(0.3));
    }
}
