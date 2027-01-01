package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoalTest {

    /** Ein Bau behält seine Nummer, geht nie rückwärts und steht am Ende da, wie die Rechnung ihn meldet. */
    @Test
    void goalsLeadToWhatIsFinished() {
        for (int seed = 0; seed < 6; seed++) {
            World world = new World(seed, Player.ABWESEND, new Start(true, seed % 2 == 0));
            Settlement place = world.realm.state().places().getFirst();
            Map<Integer, Goal> before = new HashMap<>();
            Set<Integer> begun = new HashSet<>();
            for (int day = 0; day < 180; day++) {
                List<Change> changes = world.step(Nudges.NONE);
                Map<Integer, Goal> now = new HashMap<>();
                for (Goal goal : world.realm.goals(place.id())) {
                    assertEquals(null, now.put(goal.number(), goal), "Nummer doppelt vergeben");
                    Goal old = before.get(goal.number());
                    if (old != null) {
                        assertEquals(old.work(), goal.work());
                        assertTrue(goal.stage() >= old.stage());
                        assertTrue(goal.stage() > old.stage() || goal.share() >= old.share() || old.ruin() != goal.ruin(),
                            old + " wurde " + goal);
                    }
                }
                for (Change change : changes) {
                    if (change instanceof Change.Finished finished && finished.place().equals(place.id())) {
                        assertEquals(finished.stage(), now.get(finished.building()).stage());
                        begun.add(finished.building());
                        assertTrue(before.isEmpty() || before.containsKey(finished.building()), "fertig ohne Baustelle");
                    }
                }
                assertEquals(place.buildings().size(), now.values().stream().filter(goal -> goal.stage() > 0).count());
                before = now;
            }
            assertTrue(begun.size() > 10);
        }
    }
}
