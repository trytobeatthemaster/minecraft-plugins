package io.github.trytobeatthemaster.serverplugin.schneeball;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ArenaPlanTest {

    private final ArenaPlan plan = new ArenaPlan();

    @Test
    void staysInsideReservedSpace() {
        for (ArenaPlan.Pos pos : plan.blocks().keySet()) {
            assertTrue(Math.abs(pos.x()) <= ArenaPlan.EXTENT && Math.abs(pos.z()) <= ArenaPlan.EXTENT, pos::toString);
            assertTrue(pos.y() >= ArenaPlan.BOTTOM && pos.y() <= ArenaPlan.TOP, pos::toString);
        }
    }

    @Test
    void buildOrderContainsEveryBlock() {
        assertEquals(plan.blocks().size(), plan.buildOrder().size());
    }

    @Test
    void threePlayersStartBehindTheirForts() {
        Set<ArenaPlan.Pos> spawns = new HashSet<>();
        for (int i = 0; i < 3; i++) {
            ArenaPlan.Pos spot = plan.spawn(i, 3);
            assertTrue(plan.isFree(spot), spot::toString);
            assertEquals(19, Math.hypot(spot.x(), spot.z()), 0.8);
            spawns.add(spot);
        }
        assertEquals(3, spawns.size());
    }

    @Test
    void randomSpotsAreAlwaysFree() {
        for (int i = 0; i < 500; i++) {
            assertTrue(plan.isFree(plan.randomSpot()));
        }
    }
}
