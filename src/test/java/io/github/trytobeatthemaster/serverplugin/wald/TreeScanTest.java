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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TreeScanTest {

    private final Map<Pos, Thing> placed = new HashMap<>();

    private Thing at(int x, int y, int z) {
        return placed.getOrDefault(new Pos(x, y, z), y < 0 ? Thing.GROUND : Thing.OTHER);
    }

    private void plant(TreePlan plan, int x, int z) {
        for (Block block : plan.blocks()) {
            Thing thing = block.name().equals("mangrove_roots") ? Thing.ROOT : block.part().isWood() ? Thing.LOG : block.name().endsWith("_leaves") ? Thing.LEAF : Thing.OTHER;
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
                    if (tree == null) {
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
        assertNull(TreeScan.of(this::at, new Pos(0, 0, 0)));
        assertFalse(TreeScan.timber(this::at, new Pos(0, 0, 0), 200).isAlive());
    }
}
