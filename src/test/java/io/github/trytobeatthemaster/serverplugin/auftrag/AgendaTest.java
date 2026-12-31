package io.github.trytobeatthemaster.serverplugin.auftrag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AgendaTest {

    private final Puppet berta = new Puppet("berta").done(Skill.GO, Skill.SAY);
    private final List<Report> reports = new ArrayList<>();

    private static Assignment order(String id, String by, Rank rank, int seconds, String... lines) {
        return new Assignment(id, by, "Test", rank, "", false, seconds, new Notation(name -> null, Set.of()).steps(List.of(lines)));
    }

    private Refusal give(Assignment assignment) {
        return berta.accept(assignment, new Crew(), reports::add);
    }

    private List<Report.Kind> kinds() {
        return reports.stream().map(Report::kind).toList();
    }

    @Test
    void walksWaitsForThePlayerAndSpeaks() {
        assertNull(give(order("a", "probe", Rank.EVENT, 300, "geh zuhause", "warte | bis nah spieler 6 | höchstens 90", "sag Hallo!")));
        berta.run(30, null);
        assertEquals(List.of(Report.Kind.STEP_DONE), kinds());
        berta.playerDistance = 4;
        berta.run(1, null);
        assertEquals(List.of(Report.Kind.STEP_DONE, Report.Kind.STEP_DONE, Report.Kind.STEP_DONE, Report.Kind.DONE), kinds());
        assertEquals(List.of("geh", "warte", "sag"), berta.played);
        assertEquals(0, berta.running);
        assertNull(berta.agenda.current());
    }

    @Test
    void givesUpOrGoesOnWhenTheConditionNeverHolds() {
        give(order("a", "s", Rank.EVENT, 300, "warte | bis nah spieler 6 | höchstens 10 | sonst weiter", "warte | bis angesprochen | höchstens 10"));
        berta.run(25, null);
        assertEquals(List.of(Report.Kind.STEP_FAILED, Report.Kind.FAILED), kinds());
        assertEquals(Reason.TIME_UP, reports.getLast().reason());
        assertEquals(2, reports.getLast().step());
    }

    @Test
    void anOldClickNoLongerCounts() {
        give(order("a", "s", Rank.EVENT, 300, "warte | bis nah spieler 6", "warte | bis angesprochen"));
        berta.agenda.addressed();
        berta.run(7, null);
        berta.playerDistance = 1;
        berta.run(5, null);
        assertNotNull(berta.agenda.current());
        berta.agenda.addressed();
        berta.run(1, null);
        assertEquals(Report.Kind.DONE, reports.getLast().kind());
    }

    @Test
    void aClickJustBeforeTheStepCountsOnce() {
        give(order("a", "s", Rank.EVENT, 300, "warte | bis nah spieler 6", "warte | bis angesprochen", "warte | bis angesprochen"));
        berta.run(1, null);
        berta.agenda.addressed();
        berta.run(2, null);
        berta.playerDistance = 1;
        berta.run(5, null);
        assertEquals(List.of(Report.Kind.STEP_DONE, Report.Kind.STEP_DONE), kinds());
        assertNotNull(berta.agenda.current());
    }

    /** Beim Loslaufen steht der Suchende noch daneben. */
    @Test
    void hidingEndsWhenFoundNotWhenItBegins() {
        give(order("a", "s", Rank.EVENT, 300, "versteck spieler | bis nah spieler 3 | höchstens 60"));
        berta.playerDistance = 1;
        berta.run(3, null);
        assertNotNull(berta.agenda.current());
        berta.done(Skill.HIDE).playerDistance = 20;
        berta.run(3, null);
        assertNotNull(berta.agenda.current());
        berta.playerDistance = 2;
        berta.run(1, null);
        assertEquals(Report.Kind.DONE, reports.getLast().kind());
    }

    @Test
    void sleepPausesStepsButNotTheWholeAssignment() {
        give(order("a", "s", Rank.EVENT, 60, "warte | bis angesprochen | höchstens 20"));
        berta.run(5, null);
        berta.run(30, Reason.ASLEEP);
        assertEquals(0, berta.running);
        berta.run(5, null);
        assertEquals(List.of(Report.Kind.PAUSED, Report.Kind.RESUMED), kinds());
        berta.run(30, Reason.ASLEEP);
        assertEquals(Reason.TIME_UP, reports.getLast().reason());
    }

    @Test
    void nothingRunsOutWhileTheWorldIsPaused() {
        give(order("a", "s", Rank.EVENT, 60, "warte | bis angesprochen | höchstens 20"));
        berta.run(5, null);
        berta.run(7200, Reason.WORLD_PAUSED);
        berta.run(5, null);
        assertNotNull(berta.agenda.current());
        assertEquals(List.of(Report.Kind.PAUSED, Report.Kind.RESUMED), kinds());
    }

    @Test
    void onlyMoreImportantOrOwnAssignmentsReplace() {
        give(order("a", "probe", Rank.EVENT, 60, "warte"));
        assertEquals(Reason.BUSY, give(order("b", "dorf", Rank.EVENT, 60, "warte")).reason());
        assertEquals(Reason.BUSY, give(order("c", "probe", Rank.EVERYDAY, 60, "warte")).reason());
        assertNull(give(order("d", "probe", Rank.EVENT, 60, "warte")));
        assertNull(give(order("e", "eilig", Rank.URGENT, 60, "warte")));
        assertEquals(2, reports.stream().filter(report -> report.reason() == Reason.REPLACED).count());
        assertEquals("e", berta.agenda.current().id());
    }

    @Test
    void anAssignmentGivenWhileBeingReplacedIsNotLost() {
        berta.accept(order("a", "s", Rank.EVENT, 60, "warte"), new Crew(), report -> {
            if (report.last()) {
                assertNull(give(order("b", "s", Rank.EVENT, 60, "warte")));
            }
        });
        assertEquals(Reason.BUSY, give(order("c", "s", Rank.EVENT, 60, "warte")).reason());
        assertEquals("b", berta.agenda.current().id());
    }

    @Test
    void refusesWhatItCannotDoAndNamesWhatItCan() {
        berta.skills = Set.of(Skill.GO, Skill.SAY);
        Refusal refusal = give(order("a", "s", Rank.EVENT, 60, "angriff spieler", "melde fertig"));
        assertEquals(Reason.UNABLE, refusal.reason());
        assertEquals("kann nicht: angriff. Möglich sind: geh, sag", refusal.text());
    }

    @Test
    void cancelAndBrokenBodiesLeaveNothingBehind() {
        give(order("a", "s", Rank.EVENT, 60, "warte"));
        berta.run(1, null);
        berta.cancel("anderer", Reason.CANCELLED);
        assertTrue(reports.isEmpty());
        berta.cancel("a", Reason.CANCELLED);
        assertEquals(0, berta.running);
        assertFalse(berta.agenda.tick(berta.now, null));
        assertEquals(1, reports.size());
        assertEquals("berta hört bei Schritt 1 auf: wurde abberufen", reports.getFirst().sentence());
    }

    @Test
    void limitsAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> order("a", "s", Rank.EVENT, Assignment.LONGEST + 1, "warte"));
        assertThrows(IllegalArgumentException.class, () -> order("a", "s", Rank.EVENT, 60));
    }
}
