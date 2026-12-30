package io.github.trytobeatthemaster.serverplugin.weihnachten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CrewPlanTest {

    @Test
    void crewBuildsEverythingAndCanGetThere() {
        for (Design design : Designs.ALL) {
            Plan plan = design.plan(new Random(5));
            Set<Building.Column> columns = new HashSet<>();
            plan.blocks().keySet().forEach(pos -> columns.add(new Building.Column(pos.x(), pos.z())));
            CrewPlan crew = new CrewPlan(design.title(), plan.blocks(), columns);
            plan.blocks().forEach((pos, block) -> assertEquals(block, crew.blockAt(new Pos(pos.x(), pos.y(), pos.z()))));
            assertEquals(columns.size(), crew.floorOrder().size(), design.id());
            // Einmal ganz herum: alle vier Seiten sind zu Fuß erreichbar
            for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                assertTrue(crew.routes().isReachable(new Pos(side[0] * crew.extent(), 1, side[1] * crew.extent())), design.id());
            }
            assertTrue(crew.routes().around(crew.parts().getFirst()).size() >= 4, design.id());
        }
    }
}
