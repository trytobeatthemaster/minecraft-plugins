package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarketPlanTest {

    private final MarketPlan plan = new MarketPlan();

    @Test
    void staysInsideReservedSpace() {
        for (Blueprint.Part part : plan.parts()) {
            for (Pos pos : part.blocks.keySet()) {
                assertTrue(Math.abs(pos.x()) <= MarketPlan.EXTENT && Math.abs(pos.z()) <= MarketPlan.EXTENT,
                    () -> part.title + " " + pos);
                assertTrue(pos.y() >= 0 && pos.y() <= MarketPlan.TOP, () -> part.title + " " + pos);
            }
        }
    }

    @Test
    void everyStallCanBeReached() {
        assertEquals(Goods.values().length, plan.stalls().size());
        for (MarketPlan.Stall stall : plan.stalls()) {
            Pos front = Blueprint.turn(0, 0, 4, stall.turns());
            assertTrue(plan.routes().isReachable(new Pos(stall.seller().x() + front.x(), 1, stall.seller().z() + front.z())),
                () -> stall.goods() + " ist zugebaut");
            assertFalse(plan.routes().isReachable(stall.seller()), () -> stall.goods() + " ist hinten offen");
        }
    }

    @Test
    void attractionsCanBeReached() {
        assertTrue(plan.routes().isReachable(new Pos(MarketPlan.CAROUSEL.x() - 3, 1, MarketPlan.CAROUSEL.z())), "Karussell");
        assertTrue(plan.routes().isReachable(new Pos(MarketPlan.CRIB.x(), 1, MarketPlan.CRIB.z() + 2)), "Krippe");
        assertTrue(plan.routes().isReachable(new Pos(-17, 1, 0)), "Weihnachtsmann");
        assertTrue(plan.routes().isReachable(new Pos(0, 1, -MarketPlan.EXTENT)), "Nordtor");
        assertTrue(plan.routes().isReachable(new Pos(0, 1, MarketPlan.EXTENT)), "Südtor");
        assertEquals(2, plan.boards().size());
        for (MarketPlan.Board board : plan.boards()) {
            Pos front = Blueprint.turn(0, 0, 2, board.turns());
            assertTrue(plan.routes().isReachable(new Pos(board.foot().x() + front.x(), 1, board.foot().z() + front.z())), "Preistafel");
            assertTrue(plan.routes().isReachable(new Pos(board.cashier().x() + front.x(), 1, board.cashier().z() + front.z())),
                "Taler-Kasse");
        }
        // Aufs Eis geht es über die offene Ecke
        Pos ice = new Pos(MarketPlan.RINK.x() - 4, 1, MarketPlan.RINK.z() - 4);
        assertEquals(null, plan.blockAt(ice));
        assertTrue(plan.routes().isReachable(ice), "Eisbahn");
    }

    @Test
    void pathsOnlyUseFreeSpots() {
        List<Pos> spots = plan.routes().spots();
        Pos from = spots.getFirst();
        for (int i = 0; i < spots.size(); i += 97) {
            List<Pos> path = plan.routes().path(from, spots.get(i));
            Pos before = from;
            for (Pos step : path) {
                assertTrue(plan.routes().isReachable(step));
                assertTrue(Math.abs(step.x() - before.x()) <= 1 && Math.abs(step.z() - before.z()) <= 1);
                before = step;
            }
            assertEquals(spots.get(i), before);
        }
    }

    @Test
    void turningKeepsBlocksFacingTheRightWay() {
        assertEquals("a[facing=west]", Blueprint.turnState("a[facing=south]", 1));
        assertEquals("a[axis=z]", Blueprint.turnState("a[axis=x]", 3));
        assertEquals("a[facing=up]", Blueprint.turnState("a[facing=up]", 2));
        assertEquals("a[east=true]", Blueprint.turnState("a[north=true]", 1));
        assertEquals(new Pos(-1, 0, 0), Blueprint.turn(0, 0, 1, 1));
    }
}
