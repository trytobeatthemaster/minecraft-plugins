package io.github.trytobeatthemaster.serverplugin.wald;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Block;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Foot;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Thing;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Tree;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TreeScanTest {

    private final Map<Pos, Thing> placed = new HashMap<>();

    private Thing at(int x, int y, int z) {
        return placed.getOrDefault(new Pos(x, y, z), y < 0 ? Thing.GROUND : Thing.OTHER);
    }

    private void plant(TreePlan plan, int x, int z) {
        for (Block block : plan.blocks()) {
            Thing thing = block.name().equals("mangrove_roots") ? Thing.ROOT : block.name().endsWith("_wood") ? Thing.BARK
                : block.part().isWood() ? Thing.LOG : block.name().endsWith("_leaves") ? Thing.LEAF : Thing.OTHER;
            placed.put(block.pos().plus(x, 0, z), thing);
        }
    }

    /** Jede Form wird an ihrem Fuß erkannt, gleich wo der erste Schlag trifft. */
    @Test
    void findsTheFootOfEveryTree() {
        List<String> wrong = new ArrayList<>();
        for (TreeKind kind : TreeKind.values()) {
            for (long seed = 0; seed < 12; seed++) {
                placed.clear();
                TreePlan plan = kind.plan(seed);
                plant(plan, 0, 0);
                List<Pos> wood = plan.blocks().stream().filter(block -> block.part().isWood()).map(Block::pos).toList();
                for (Pos hit : List.of(new Pos(0, 0, 0), wood.get(wood.size() / 2))) {
                    Tree tree = TreeScan.of(this::at, hit);
                    String name = kind + " " + seed + " ab " + hit + ": ";
                    if (!tree.isGrown()) {
                        wrong.add(name + "nicht erkannt");
                        continue;
                    }
                    Foot foot = tree.nearest(new Pos(0, 0, 0));
                    if (Math.hypot(foot.at().x(), foot.at().z()) > 2.3 || foot.at().y() > 0 || foot.at().y() < -5
                        || foot.square() != kind.isGiant() || !foot.wood().contains(foot.at())) {
                        wrong.add(name + foot.at() + (foot.square() ? " im Quadrat" : ""));
                    }
                }
            }
        }
        assertEquals(List.of(), wrong);
    }

    @Test
    void findsBothFeetOfNeighbours() {
        TreePlan plan = TreeKind.of(Wood.OAK).getFirst().plan(1);
        plant(plan, 0, 0);
        plant(plan, 4, 0);
        Tree tree = TreeScan.of(this::at, new Pos(4, 0, 0));
        assertTrue(Math.abs(tree.nearest(new Pos(4, 0, 0)).at().x() - 4) <= 1);
    }

    @Test
    void logCabinIsNoTree() {
        for (int x = 0; x < 6; x++) {
            for (int y = 0; y < 4; y++) {
                placed.put(new Pos(x, y, 0), Thing.LOG);
            }
        }
        assertFalse(TreeScan.of(this::at, new Pos(0, 0, 0)).isGrown());
        assertEquals(24, TreeScan.dead(this::at, new Pos(0, 0, 0), new HashSet<>()).size());
    }

    @Test
    void aWoodcutterCanStopCountingAtTheFirstLogOverTheLimit() {
        for (int y = 0; y < 110; y++) {
            placed.put(new Pos(0, y, 0), Thing.LOG);
        }
        assertEquals(91, TreeScan.of(this::at, new Pos(0, 109, 0), 91).wood().size());
        assertEquals(110, TreeScan.of(this::at, new Pos(0, 109, 0)).wood().size());
    }

    @Test
    void tallTreesAreAliveDownToTheFoot() {
        for (TreeKind kind : TreeKind.values()) {
            placed.clear();
            plant(kind.plan(3), 0, 0);
            assertNull(TreeScan.dead(this::at, new Pos(0, 0, 0), new HashSet<>()), kind.name());
        }
    }

    /** Wer den Baum bis auf den untersten Rest fällt, lässt nur Holz stehen, das der Förster als Stumpf kennt. */
    @Test
    void whatIsLeftOfATreeIsItsStump() {
        List<String> wrong = new ArrayList<>();
        for (TreeKind kind : TreeKind.values()) {
            int known = 0;
            for (long seed = 0; seed < 40; seed++) {
                placed.clear();
                plant(kind.plan(seed), 0, 0);
                Set<Pos> stump = Set.copyOf(TreeScan.of(this::at, new Pos(0, 0, 0)).nearest(new Pos(0, 0, 0)).wood());
                placed.keySet().removeIf(pos -> pos.y() > 1);
                List<Pos> left = placed.keySet().stream().filter(pos -> placed.get(pos).isWood()).toList();
                // Hängt an einem tiefen Ast noch Laub, gilt der Baum als nicht gefällt
                known += left.stream().allMatch(pos -> stump.contains(pos) || TreeScan.dead(this::at, pos, new HashSet<>()) == null) ? 1 : 0;
            }
            if (known < 36) {
                wrong.add(kind + ": " + known + " von 40");
            }
        }
        assertEquals(List.of(), wrong);
    }

    /** Lehnt ein Baum an einem Blockhaus, bleibt Holz stehen, das nicht zum Stumpf gehört. Dann räumt der Förster nichts. */
    @Test
    void cabinNextToATreeIsNoStump() {
        List<String> wrong = new ArrayList<>();
        for (TreeKind kind : TreeKind.values()) {
            for (Thing material : List.of(Thing.LOG, Thing.BARK)) {
                // Zwei Lagen reine Rinde um einen Riesen sähen aus wie seine Wurzeln. Hat ein Spieler sie gesetzt, weiß es PlacedLogs
                for (int height = material == Thing.LOG ? 1 : 3; height <= 4; height++) {
                    placed.clear();
                    plant(kind.plan(3), 0, 0);
                    Set<Pos> cabin = new HashSet<>();
                    for (int i = 0; i < 7 * 7 * height; i++) {
                        Pos pos = new Pos(i % 7 - 3, i / 49, i / 7 % 7 + (kind.isGiant() ? 2 : 1));
                        if ((Math.abs(pos.x()) == 3 || i / 7 % 7 == 0 || i / 7 % 7 == 6) && !placed.containsKey(pos)) {
                            cabin.add(pos);
                        }
                    }
                    cabin.forEach(pos -> placed.put(pos, material));
                    if (TreeScan.of(this::at, new Pos(0, 0, 0)).nearest(new Pos(0, 0, 0)).wood().containsAll(cabin)) {
                        wrong.add(kind + ", Wand aus " + material + ", " + height + " hoch");
                    }
                }
            }
        }
        assertEquals(List.of(), wrong);
    }
}
