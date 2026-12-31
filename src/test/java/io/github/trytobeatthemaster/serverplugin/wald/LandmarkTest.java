package io.github.trytobeatthemaster.serverplugin.wald;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Block;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Part;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class LandmarkTest {

    private static final Set<String> BLOCKS = Set.of("spruce_log", "spruce_wood", "stripped_spruce_wood", "spruce_leaves", "oak_log", "oak_wood",
        "oak_leaves", "snow", "moss_carpet", "vine", "coarse_dirt", "rooted_dirt", "dirt", "podzol", "moss_block", "air");

    @Test
    void standOnTheirOwn() {
        for (Landmark landmark : Landmark.values()) {
            for (long seed = 1; seed <= (landmark == Landmark.HOHLE_EICHE ? 3 : 25); seed++) {
                TreePlan plan = landmark.plan(seed);
                TreePlanTest.assertLeavesLast(plan, landmark.title());
                TreePlanTest.assertConnected(plan, landmark.title());
                TreePlanTest.assertGrowsInOrder(plan, landmark.title());
                for (Block block : plan.blocks()) {
                    assertTrue(BLOCKS.contains(block.block().replaceFirst("\\[.*", "")), landmark.title() + ": " + block);
                }
            }
        }
    }

    @Test
    void sameSeedGivesSameTree() {
        // Jeder Chunk rechnet den ganzen Baum neu und setzt nur seinen Teil
        for (Landmark landmark : Landmark.values()) {
            assertEquals(landmark.plan(4), landmark.plan(4));
        }
    }

    @Test
    void hollowOakIsAGiant() {
        TreePlan plan = Landmark.HOHLE_EICHE.plan(1);
        assertEquals(59, plan.height(), 6);
        assertEquals(88, width(plan, true), 12);
        assertEquals(80, width(plan, false), 12);
    }

    @Test
    void fiveFitIntoTheHollowOakAndLeaveByBothDoors() {
        for (long seed : new long[] {1, 2, 3, 7}) {
            TreePlan plan = Landmark.HOHLE_EICHE.plan(seed);
            Set<Pos> solid = solid(plan);
            Set<Pos> inside = walk(new Pos(0, 0, 0), solid, pos -> pos.y() == 0 && Math.abs(pos.x()) <= 5 && Math.abs(pos.z()) <= 5);
            assertTrue(inside.size() >= 40, "Platz für " + inside.size());
            // Aufrecht, auch mit Sprung
            assertTrue(inside.stream().filter(pos -> !solid.contains(pos.plus(0, 2, 0)) && !solid.contains(pos.plus(0, 3, 0))).count() >= 30);
            Set<Pos> outside = walk(new Pos(0, 0, 0), solid, pos -> pos.y() == 0 && Math.abs(pos.x()) <= 2 && Math.abs(pos.z()) <= 30);
            assertTrue(outside.contains(new Pos(0, 0, 28)), "Eingang zu");
            assertTrue(outside.contains(new Pos(0, 0, -28)), "Öffnung zum Bach zu");
        }
    }

    /** Über den Stamm kommt man vom Nordufer zum Wurzelteller, hindurch und in die Mulde, ohne in den Bach zu fallen. */
    @Test
    void fallenSpruceIsABridge() {
        for (long seed = 1; seed <= 10; seed++) {
            TreePlan plan = Landmark.GEFALLENE_FICHTE.plan(seed);
            Set<Pos> solid = solid(plan);
            Set<Pos> air = new HashSet<>();
            plan.blocks().stream().filter(block -> block.part() == Part.HOLLOW).forEach(block -> air.add(block.pos()));
            // Ufer an beiden Enden, dazwischen der Bach
            for (int x = -40; x <= 40; x++) {
                for (int z = -40; z <= 40; z++) {
                    if (Math.abs(x - z) > 16) {
                        for (int y = -7; y < 0; y++) {
                            if (!air.contains(new Pos(x, y, z))) {
                                solid.add(new Pos(x, y, z));
                            }
                        }
                    }
                }
            }
            Set<Pos> reached = walk(new Pos(24, 0, -24), solid, pos -> pos.y() > -6 && pos.x() + 40 > 0 && Math.abs(pos.x() + pos.z()) < 26
                && Math.abs(pos.x() - pos.z()) < 70);
            assertTrue(reached.stream().anyMatch(pos -> pos.y() <= -3), "Mulde nicht erreichbar bei " + seed);
        }
    }

    @Test
    void windVanePointsEast() {
        for (long seed = 1; seed <= 25; seed++) {
            TreePlan plan = Landmark.WINDFAHNE.plan(seed);
            double leaves = plan.blocks().stream().filter(block -> block.part() == Part.LEAVES).mapToInt(Block::x).average().orElseThrow();
            // Der Fuß steht bei x = -13
            assertTrue(leaves > -4, "Krone bei x = " + leaves);
            assertTrue(plan.blocks().stream().noneMatch(block -> block.part() == Part.LEAVES && block.x() < -11));
            assertTrue(plan.height() <= 24, "Höhe " + plan.height());
            assertTrue(plan.blocks().stream().anyMatch(block -> block.part() == Part.LEAVES && block.y() <= 1), "Kein Ast am Boden");
        }
    }

    @Test
    void drownedTreesAreBare() {
        Set<Integer> heights = new HashSet<>();
        for (long seed = 1; seed <= 25; seed++) {
            TreePlan plan = Landmark.ERTRUNKENER_STAMM.plan(seed);
            assertEquals(0, plan.count(Part.LEAVES));
            assertTrue(plan.height() <= 24);
            heights.add(plan.height());
        }
        assertTrue(heights.size() > 6, "Alle gleich hoch");
        assertTrue(Landmark.ERTRUNKENE_GABEL.plan(1).height() > 28);
    }

    private static int width(TreePlan plan, boolean alongX) {
        var numbers = plan.blocks().stream().filter(block -> block.part() == Part.LEAVES).mapToInt(alongX ? Block::x : Block::z).summaryStatistics();
        return numbers.getMax() - numbers.getMin() + 1;
    }

    /** Alles, wo man dagegenläuft. Für die Eiche kommt ein ebener Boden dazu. */
    private static Set<Pos> solid(TreePlan plan) {
        Set<Pos> solid = new HashSet<>();
        for (Block block : plan.blocks()) {
            if (block.part() != Part.HOLLOW && block.part() != Part.ORNAMENT) {
                solid.add(block.pos());
            }
        }
        return solid;
    }

    /** Zu Fuß: ein Block hoch springen, höchstens drei fallen. Ohne Boden bei y = -1 zählt die unterste Schicht als Boden. */
    private static Set<Pos> walk(Pos start, Set<Pos> solid, Predicate<Pos> area) {
        boolean flat = start.x() == 0;
        Predicate<Pos> stands = pos -> !solid.contains(pos) && !solid.contains(pos.plus(0, 1, 0))
            && (solid.contains(pos.plus(0, -1, 0)) || flat && pos.y() == 0);
        Set<Pos> seen = new HashSet<>();
        Deque<Pos> open = new ArrayDeque<>();
        assertTrue(stands.test(start), "Start steht nicht");
        seen.add(start);
        open.add(start);
        while (!open.isEmpty()) {
            Pos pos = open.remove();
            for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                for (int up = 1; up >= -3; up--) {
                    Pos next = pos.plus(side[0], up, side[1]);
                    if (area.test(next) && stands.test(next) && seen.add(next)) {
                        open.add(next);
                    }
                }
            }
        }
        return seen;
    }
}
