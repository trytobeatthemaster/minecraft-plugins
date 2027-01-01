package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Step;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Job;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class ChoreTest {

    private static final Spot HERE = new Spot("world", 1, 64, 2);

    @Test
    void everyJobCanBeSeen() {
        for (Job job : Job.values()) {
            Chore chore = Chore.of(job);
            assertNotNull(Material.matchMaterial(chore.tool()), chore.tool());
            assertNotNull(Material.matchMaterial(chore.load()), chore.load());
            List<Step> steps = chore.steps(HERE, HERE);
            assertEquals(Set.of(Skill.COLLECT, Skill.BRING), CarryAct.LABOUR.skills());
            for (Step step : steps) {
                String what = step.action() instanceof Action.Collect collect ? collect.what() : ((Action.Bring) step.action()).what();
                assertEquals(chore, Chore.of(what));
            }
        }
    }

    @Test
    void withoutHandsItOnlyLooksLikeWork() {
        assertEquals(new Action.Build("hafen:3"), Chore.building("hafen:3", HERE, true, 600).getFirst().action());
        assertEquals(Skill.GO, Chore.building("hafen:3", HERE, false, 600).getFirst().action().skill());
    }
}
