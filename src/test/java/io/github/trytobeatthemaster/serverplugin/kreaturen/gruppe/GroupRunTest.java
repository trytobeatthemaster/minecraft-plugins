package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupRun.Result;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupRun.Situation;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GroupRunTest {

    private static final Situation CALM = new Situation(1, 0, false, false, false);
    private static final Situation FIGHT = new Situation(1, 4, false, false, false);
    private static final Situation RUNG = new Situation(1, 1, false, true, false);

    private static int ticks(GroupRun run, Situation situation, int max) {
        for (int i = 1; i <= max; i++) {
            if (run.tick(situation)) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void festivalRunsThroughAllPhases() {
        GroupRun run = new GroupRun(Plans.FESTIVAL);
        List<String> seen = new ArrayList<>(List.of(run.phase().id()));
        int seconds = 0;
        while (run.result() == null) {
            seconds += ticks(run, CALM, 1000);
            if (run.result() == null) {
                seen.add(run.phase().id());
            }
        }
        assertEquals(List.of("einladung", "lichter", "tanz", "wichteln", "abschluss"), seen);
        assertEquals(360, seconds);
        assertEquals(Result.SUCCESS, run.result());
    }

    @Test
    void monsterStopsTheClock() {
        GroupRun run = new GroupRun(Plans.FESTIVAL);
        Situation blocked = new Situation(1, 0, false, false, true);
        assertEquals(-1, ticks(run, blocked, 500));
        assertEquals("einladung", run.phase().id());
        assertEquals(45, run.secondsLeft());
    }

    @Test
    void ringingTheBellAcceptsTheChallenge() {
        GroupRun run = new GroupRun(Plans.RAID);
        assertFalse(run.tick(FIGHT));
        assertTrue(run.tick(RUNG));
        assertEquals("vorbereitung", run.phase().id());
        ticks(run, CALM, 100);
        assertEquals("welle1", run.phase().id());
        assertEquals(-1, ticks(run, FIGHT, 10));
        assertEquals(1, ticks(run, CALM, 10));
        assertEquals("pause", run.phase().id());
        ticks(run, CALM, 100);
        assertEquals("welle2", run.phase().id());
        ticks(run, CALM, 100);
        assertEquals(Result.SUCCESS, run.result());
    }

    @Test
    void secondWaveEndsWellWhenTimeRunsOut() {
        GroupRun run = new GroupRun(Plans.RAID);
        run.tick(RUNG);
        while (run.result() == null) {
            ticks(run, FIGHT, 1000);
        }
        assertEquals(Result.SUCCESS, run.result());
    }

    @Test
    void nobodyRingsAndOnlyDecorationIsLost() {
        GroupRun run = new GroupRun(Plans.RAID);
        assertEquals(90, ticks(run, FIGHT, 1000));
        assertEquals("deko", run.phase().id());
        ticks(run, FIGHT, 1000);
        assertEquals(Result.DECLINED, run.result());
    }

    @Test
    void losingAllGiftsEndsInDefeat() {
        GroupRun run = new GroupRun(Plans.RAID);
        run.tick(RUNG);
        ticks(run, CALM, 100);
        assertEquals(-1, ticks(run, FIGHT, 20));
        assertTrue(run.tick(new Situation(1, 4, true, false, false)));
        assertEquals("jubel", run.phase().id());
        ticks(run, FIGHT, 100);
        assertEquals(Result.FAILURE, run.result());
    }

    @Test
    void announcedRaidSkipsTheLetterAndIsShortEnough() {
        GroupRun run = new GroupRun(Plans.RAID, Plans.RAID_ANNOUNCED);
        assertEquals("vorbereitung", run.phase().id());
        int seconds = 0;
        while (run.result() == null) {
            seconds += ticks(run, FIGHT, 1000);
        }
        assertEquals(Result.SUCCESS, run.result());
        assertEquals(330, seconds);
    }

    @Test
    void stopsWithoutPlayersButForgivesShortAbsence() {
        GroupRun run = new GroupRun(Plans.RAID);
        Situation alone = new Situation(0, 1, false, false, false);
        assertEquals(-1, ticks(run, alone, 29));
        run.tick(FIGHT);
        assertNull(run.result());
        assertEquals(30, ticks(run, alone, 100));
        assertEquals(Result.ABANDONED, run.result());
        assertFalse(run.tick(FIGHT));
    }

    @Test
    void barShowsRemainingFoes() {
        GroupRun run = new GroupRun(Plans.RAID);
        run.tick(RUNG);
        ticks(run, CALM, 100);
        run.tick(FIGHT);
        assertEquals(0.5f, run.fill(2));
        assertEquals(1f, run.fill(9));
    }

    @Test
    void plansWithDeadEndsAreRejected() {
        Phase lost = Phase.of("a", "A", 5).onTimeout("nirgends").build();
        assertThrows(IllegalArgumentException.class, () -> new GroupPlan("x", "X", true, 1, 1, 1, List.of(lost)));
        assertThrows(IllegalArgumentException.class, () -> new GroupPlan("x", "X", true, 1, 1, 1, List.of()));
    }

    @Test
    void wavesGrowWithPlayersButStayBelowTheLimit() {
        int[] first = {3, 6, 9, 12, 13};
        int[] second = {3, 6, 9, 12, 14};
        int[] gifts = {3, 3, 4, 5, 6};
        for (int players = 1; players <= 5; players++) {
            assertEquals(first[players - 1], waveSize("welle1", players));
            assertEquals(second[players - 1], waveSize("welle2", players));
            assertEquals(gifts[players - 1], Plans.gifts(players));
            assertEquals(30 + 10 * players, Plans.captainHealth(players));
        }
        assertTrue(Math.max(waveSize("welle1", 50), waveSize("welle2", 50)) <= Plans.RAID.memberLimit());
        assertEquals(80, Plans.captainHealth(50));
        assertEquals(0, new Spawn("frostling", Role.HARASSER, 3, 0, 3).count(1, 0));
    }

    @Test
    void smallestLimitStillFitsAWaveForOne() {
        assertEquals(Plans.MIN_FOES, Math.min(waveSize("welle1", 1), waveSize("welle2", 1)));
    }

    @Test
    void golemLeavesTheMessengerAlone() {
        assertEquals(Order.WATCH, Plans.RAID.phase("drohbrief").order(Role.GUARD));
    }

    private static int waveSize(String phase, int players) {
        return Plans.RAID.phase(phase).spawns().stream().mapToInt(spawn -> spawn.count(players, 100)).sum();
    }
}
