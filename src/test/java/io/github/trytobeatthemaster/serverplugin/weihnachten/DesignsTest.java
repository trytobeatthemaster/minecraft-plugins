package io.github.trytobeatthemaster.serverplugin.weihnachten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;

/** Gilt für jede eingebaute Struktur, auch für neue. */
class DesignsTest {

    private static void forEachPlan(BiConsumer<String, Plan> check) {
        for (Design design : Designs.ALL) {
            for (int seed = 0; seed < 25; seed++) {
                check.accept(design.id() + " mit Seed " + seed, design.plan(new Random(seed)));
            }
        }
    }

    @Test
    void idsAreUniqueAndSimple() {
        assertEquals(Designs.ALL.size(), Designs.ALL.stream().map(Design::id).distinct().count());
        assertTrue(Designs.ALL.stream().allMatch(design -> design.id().matches("[a-z0-9_-]+")));
    }

    @Test
    void plansFitIntoTheGeneratedRegion() {
        forEachPlan((name, plan) -> {
            assertFalse(plan.blocks().isEmpty(), name);
            for (Plan.Pos pos : plan.blocks().keySet()) {
                assertTrue(Math.abs(pos.x()) <= Plan.EXTENT && Math.abs(pos.z()) <= Plan.EXTENT, name + " " + pos);
                assertTrue(pos.y() >= 0 && pos.y() <= Plan.TOP, name + " " + pos);
            }
        });
    }

    @Test
    void chestsAreNotOverwrittenAndCanBeOpened() {
        forEachPlan((name, plan) -> {
            for (Plan.Pos pos : plan.loot()) {
                assertTrue(plan.get(pos.x(), pos.y(), pos.z()).startsWith("chest["), name + " " + pos);
                assertFalse(Plan.isFullBlock(plan.get(pos.x(), pos.y() + 1, pos.z())), name + " Deckel " + pos);
            }
        });
    }

    @Test
    void signsAreReadableAndStand() {
        forEachPlan((name, plan) -> {
            for (Plan.Sign sign : plan.signs()) {
                Plan.Pos pos = sign.pos();
                assertTrue(plan.get(pos.x(), pos.y(), pos.z()).startsWith("spruce_sign["), name + " " + sign);
                assertTrue(Plan.isFullBlock(plan.get(pos.x(), pos.y() - 1, pos.z())), name + " " + sign);
                assertTrue(sign.lines().size() <= 4 && sign.lines().stream().allMatch(line -> line.length() <= 16), name + " " + sign);
            }
        });
    }

    @Test
    void figuresStandOnTheGroundWithFreeHeads() {
        forEachPlan((name, plan) -> {
            for (Plan.Actor actor : plan.actors()) {
                Plan.Pos pos = actor.pos();
                String text = name + " " + actor;
                assertFalse(Plan.isFullBlock(plan.get(pos.x(), pos.y(), pos.z())), text);
                assertFalse(Plan.isFullBlock(plan.get(pos.x(), pos.y() + 1, pos.z())), text);
                assertFalse(plan.get(pos.x(), pos.y() - 1, pos.z()).equals(Plan.AIR), text);
            }
        });
    }

    @Test
    void fourQuarterTurnsGiveTheSamePlan() {
        for (Design design : Designs.ALL) {
            Plan plan = design.plan(new Random(3));
            Plan turned = plan;
            for (int i = 0; i < 4; i++) {
                turned = new Plan().insert(turned, 0, 0, 0, 1);
            }
            assertEquals(plan.blocks(), turned.blocks(), design.id());
            assertEquals(plan.loot(), turned.loot());
            assertEquals(plan.actors(), turned.actors());
            assertEquals(plan.signs(), turned.signs());
        }
    }

    @Test
    void turningMovesBlocksAndTheirDirection() {
        Plan plan = new Plan().put(0, 0, -2, "chest[facing=north]").put(1, 0, 0, "spruce_log[axis=x]");
        Plan turned = new Plan().insert(plan, 0, 0, 0, 1);
        assertEquals(Map.of(new Plan.Pos(2, 0, 0), "chest[facing=east]", new Plan.Pos(0, 0, 1), "spruce_log[axis=z]"),
            turned.blocks());
    }

    @Test
    void fencesConnectToNeighbours() {
        Plan plan = new Plan().put(0, 1, 0, "spruce_fence").put(1, 1, 0, "spruce_fence").put(0, 1, -1, "stone")
            .put(-1, 1, 0, "lantern");
        assertEquals("spruce_fence[north=true,east=true,south=false,west=false]", plan.blocks().get(new Plan.Pos(0, 1, 0)));
    }
}
