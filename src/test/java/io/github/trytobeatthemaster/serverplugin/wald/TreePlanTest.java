package io.github.trytobeatthemaster.serverplugin.wald;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Block;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Part;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Room;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;

class TreePlanTest {

    private static final int SEEDS = 40;

    private static void each(BiConsumer<TreeKind, TreePlan> check) {
        for (TreeKind kind : TreeKind.values()) {
            for (long seed = 0; seed < SEEDS; seed++) {
                check.accept(kind, kind.plan(seed * 31 + 5));
            }
        }
    }

    static Map<Pos, Block> byPos(TreePlan plan, String name) {
        Map<Pos, Block> all = new HashMap<>();
        for (Block block : plan.blocks()) {
            assertNull(all.put(block.pos(), block), name + ": Stelle doppelt belegt " + block);
        }
        return all;
    }

    /** Rechnet wie das Spiel: Schritte über Laub bis zum nächsten Stamm, ohne Diagonalen. */
    static void assertLeavesLast(TreePlan plan, String name) {
        Map<Pos, Block> all = byPos(plan, name);
        Map<Pos, Integer> distance = new HashMap<>();
        Deque<Pos> open = new ArrayDeque<>();
        for (Block block : plan.blocks()) {
            if (block.block().matches("\\w+_(log|wood)(\\[.*)?")) {
                distance.put(block.pos(), 0);
                open.add(block.pos());
            }
        }
        while (!open.isEmpty()) {
            Pos pos = open.remove();
            for (int[] side : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                Pos next = pos.plus(side[0], side[1], side[2]);
                if (all.containsKey(next) && all.get(next).part() == Part.LEAVES && distance.putIfAbsent(next, distance.get(pos) + 1) == null) {
                    open.add(next);
                }
            }
        }
        for (Block block : plan.blocks()) {
            if (block.part() == Part.LEAVES) {
                int far = distance.getOrDefault(block.pos(), 99);
                assertTrue(far <= 6, name + ": Laub " + far + " vom Stamm " + block);
                assertTrue(block.block().endsWith("[distance=" + far + ",persistent=false]"), name + ": " + block + " statt " + far);
            }
        }
    }

    static void assertConnected(TreePlan plan, String name) {
        Set<Pos> wood = new HashSet<>();
        plan.blocks().stream().filter(block -> block.part().isWood()).forEach(block -> wood.add(block.pos()));
        Deque<Pos> open = new ArrayDeque<>(List.of(wood.iterator().next()));
        wood.remove(open.peek());
        while (!open.isEmpty()) {
            Pos pos = open.remove();
            for (int i = 0; i < 27; i++) {
                Pos next = pos.plus(i % 3 - 1, i / 3 % 3 - 1, i / 9 - 1);
                if (wood.remove(next)) {
                    open.add(next);
                }
            }
        }
        assertEquals(Set.of(), wood, name + ": Holz ohne Verbindung");
    }

    /** Nichts hängt in der Luft, und beim Wachsen steht jeder Halt vor dem, was er hält. */
    static void assertGrowsInOrder(TreePlan plan, String name) {
        Set<Pos> standing = new HashSet<>();
        for (Block block : plan.blocks()) {
            if (block.part() == Part.LEAVES || block.part() == Part.ORNAMENT) {
                Pos pos = block.pos();
                assertTrue(standing.contains(pos.plus(0, 1, 0)) || standing.contains(pos.plus(0, -1, 0)) || standing.contains(pos.plus(1, 0, 0))
                    || standing.contains(pos.plus(-1, 0, 0)) || standing.contains(pos.plus(0, 0, 1)) || standing.contains(pos.plus(0, 0, -1)),
                    name + ": ohne Halt " + block);
            }
            if (block.part() != Part.HOLLOW) {
                standing.add(block.pos());
            }
        }
    }

    @Test
    void leavesNeverDecay() {
        each((kind, plan) -> assertLeavesLast(plan, kind.title()));
    }

    @Test
    void woodIsOnePiece() {
        each((kind, plan) -> assertConnected(plan, kind.title()));
    }

    @Test
    void growsFromTheSaplingUpwards() {
        each((kind, plan) -> {
            assertGrowsInOrder(plan, kind.title());
            Map<Pos, Block> all = byPos(plan, kind.title());
            for (Pos sapling : kind.isGiant() ? List.of(new Pos(0, 0, 0), new Pos(1, 0, 1)) : List.of(new Pos(0, 0, 0))) {
                assertTrue(all.containsKey(sapling) && all.get(sapling).part().isWood(), kind.title() + ": kein Stamm am Setzling");
            }
            assertTrue(plan.blocks().stream().allMatch(block -> block.y() >= 0), kind.title() + " wächst in den Boden");
        });
    }

    @Test
    void usesOnlyItsOwnBlocks() {
        Set<String> ornaments = Set.of("snow", "moss_carpet", "vine", "pale_hanging_moss");
        each((kind, plan) -> {
            Set<String> own = new HashSet<>(kind.wood().leaves());
            own.add(kind.wood().log());
            own.add(kind.wood().bark());
            if (kind.wood() == Wood.MANGROVE) {
                own.add("mangrove_roots");
            }
            for (Block block : plan.blocks()) {
                String name = block.block().replaceFirst("\\[.*", "");
                // Was an Ästen hängt, muss auch die Platzprüfung der Weihnachtsstrukturen als gewachsen kennen
                assertTrue(block.part() == Part.ORNAMENT ? ornaments.contains(name) || Area.hangsInTrees(name) : own.contains(name),
                    kind.title() + ": fremder Block " + block);
            }
            assertTrue(plan.blocks().stream().filter(block -> block.part() == Part.LEAVES).map(block -> block.block().replaceFirst("\\[.*", ""))
                .distinct().count() == 1, kind.title() + " trägt zweierlei Laub");
        });
    }

    @Test
    void lightsStayRareAndWarm() {
        each((kind, plan) -> {
            long lights = plan.blocks().stream().filter(block -> block.block().startsWith("cave_vines")).count();
            assertTrue(kind == TreeKind.LICHTERFICHTE ? lights >= 3 && lights <= 7 : lights == 0, kind.title() + ": " + lights + " Lichter");
        });
    }

    @Test
    void sizesFitTheirKind() {
        each((kind, plan) -> {
            long wood = plan.count(Part.TRUNK) + plan.count(Part.BARK);
            long base = plan.blocks().stream().filter(block -> block.y() == 1 && block.part() != Part.ROOT && block.part().isWood()).count();
            assertTrue(plan.reach() <= 22, kind.title() + " reicht " + plan.reach() + " weit");
            if (kind.isGiant()) {
                assertTrue(plan.height() >= 10 && plan.height() <= 46, kind.title() + " ist " + plan.height() + " hoch");
                assertTrue(wood >= 60, kind.title() + " hat nur " + wood + " Holz");
                assertTrue(base >= 4 || kind.wood() == Wood.MANGROVE, kind.title() + " steht auf " + base);
            } else {
                assertTrue(plan.height() >= 5 && plan.height() <= 26, kind.title() + " ist " + plan.height() + " hoch");
            }
            assertTrue(plan.count(Part.LEAVES) >= 40, kind.title() + " hat nur " + plan.count(Part.LEAVES) + " Laub");
        });
    }

    @Test
    void biggestTreesAreHuge() {
        for (TreeKind kind : List.of(TreeKind.URFICHTE, TreeKind.HOCHFICHTE, TreeKind.KAPOKBAUM, TreeKind.HOCHBIRKE, TreeKind.NEBELRIESE,
            TreeKind.DUESTERRIESE, TreeKind.SILBERPAPPEL)) {
            for (long seed = 0; seed < SEEDS; seed++) {
                int height = kind.plan(seed).height();
                assertTrue(height >= 22, kind.title() + " ist nur " + height + " hoch");
            }
        }
    }

    @Test
    void sameSeedGivesSameTree() {
        for (TreeKind kind : TreeKind.values()) {
            assertEquals(kind.plan(77), kind.plan(77));
            assertNotEquals(kind.plan(77), kind.plan(78));
        }
    }

    @Test
    void turningKeepsTheTree() {
        for (TreeKind kind : TreeKind.values()) {
            TreePlan plan = kind.plan(9);
            assertEquals(plan, plan.turned(1).turned(3));
            assertLeavesLast(plan.turned(1), kind.title());
            assertGrowsInOrder(plan.turned(1), kind.title());
        }
    }

    // --------------------------------------------------------------- Einpassen

    @Test
    void leavesGiveWayAndStayAlive() {
        for (TreeKind kind : TreeKind.values()) {
            TreePlan plan = kind.plan(3);
            int edge = plan.blocks().stream().filter(block -> block.part() == Part.LEAVES).mapToInt(Block::x).max().orElseThrow();
            // Am Rand steht schon ein anderer Baum
            TreePlan fitted = plan.fitted(block -> block.x() >= edge && !block.part().isWood() ? Room.TAKEN : Room.FREE);
            assertNotNull(fitted, kind.title());
            assertLeavesLast(fitted, kind.title());
            assertTrue(fitted.blocks().stream().noneMatch(block -> block.x() >= edge && !block.part().isWood()));
        }
    }

    @Test
    void trunkNeedsItsPlace() {
        for (TreeKind kind : TreeKind.values()) {
            TreePlan plan = kind.plan(3);
            Pos middle = plan.blocks().stream().filter(block -> block.part() == Part.TRUNK && block.y() > 3).findFirst().orElseThrow().pos();
            assertNull(plan.fitted(block -> block.pos().equals(middle) ? Room.TAKEN : Room.FREE), kind.title());
            assertNull(plan.fitted(block -> block.part() == Part.LEAVES ? Room.TAKEN : Room.FREE), kind.title() + " ohne Laub");
        }
    }

    @Test
    void footMayStandInTheSlope() {
        for (TreeKind kind : TreeKind.values()) {
            TreePlan fitted = kind.plan(4).fitted(block -> block.y() == 0 && block.x() > 0 && block.part().isWood() ? Room.EARTH : Room.FREE);
            assertNotNull(fitted, kind.title());
            assertLeavesLast(fitted, kind.title());
        }
    }
}
