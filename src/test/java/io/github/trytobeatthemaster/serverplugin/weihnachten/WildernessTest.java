package io.github.trytobeatthemaster.serverplugin.weihnachten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WildernessTest {

    private static final int FLOOR = 70;

    private final Map<Plan.Pos, String> world = new HashMap<>();

    private Landscape.Decoration place(Zone zone, long seed) {
        world.clear();
        var decoration = new Landscape.Decoration(100, -50, new Plan().insert(Decor.build(zone, new Random(seed)), 0, 0, 0, 1));
        decoration.plan().blocks().forEach((pos, block) ->
            world.put(new Plan.Pos(100 + pos.x(), FLOOR + pos.y(), -50 + pos.z()), block.replaceFirst("\\[.*", "")));
        return decoration;
    }

    private Set<Plan.Pos> match(Landscape.Decoration decoration) {
        return Wilderness.match(decoration, FLOOR + 25, FLOOR - 15, (x, y, z) -> world.getOrDefault(new Plan.Pos(x, y, z), "air"));
    }

    @Test
    void findsEveryDecoration() {
        for (Zone zone : Zone.values()) {
            for (long seed = 0; seed < 200; seed++) {
                var decoration = place(zone, seed);
                world.values().removeIf("air"::equals);
                assertEquals(world.keySet(), match(decoration), zone + " " + seed);
            }
        }
    }

    @Test
    void sparesBlocksOfPlayers() {
        var decoration = place(Zone.CANDY, 3);
        Plan.Pos changed = world.keySet().iterator().next();
        world.put(changed, "oak_planks");
        Plan.Pos beside = new Plan.Pos(104, FLOOR + 1, -50);
        world.put(beside, "red_concrete");
        Set<Plan.Pos> found = match(decoration);
        assertFalse(found.isEmpty());
        assertFalse(found.contains(changed));
        assertFalse(found.contains(beside));
    }

    @Test
    void ignoresMissingDecoration() {
        var decoration = place(Zone.CANDY, 3);
        world.clear();
        assertTrue(match(decoration).isEmpty());
    }
}
