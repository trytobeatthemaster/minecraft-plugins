package io.github.trytobeatthemaster.serverplugin.effekte;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.effekte.SnowPile.Column;
import io.github.trytobeatthemaster.serverplugin.effekte.SnowPile.Spot;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SnowPileTest {

    private final Map<Spot, Integer> snow = new HashMap<>();
    private final Random random = new Random(5);

    private int depth(int x, int z) {
        return snow.getOrDefault(new Spot(x, z), 0);
    }

    private void drop(int amount, SnowPile.Ground ground) {
        for (int i = 0; i < amount; i++) {
            Spot spot = SnowPile.settle(ground, (int) Math.round(random.nextGaussian() * 2), (int) Math.round(random.nextGaussian() * 2), random);
            if (spot != null) {
                snow.merge(spot, 1, Integer::sum);
            }
        }
    }

    @Test
    void growsAHeapWithWalkableSlopes() {
        drop(20_000, (x, z) -> new Column(depth(x, z), depth(x, z), true));
        assertEquals(SnowPile.MAX_DEPTH, snow.values().stream().mapToInt(layers -> layers).max().orElseThrow());
        for (int x = -15; x <= 15; x++) {
            for (int z = -15; z <= 15; z++) {
                assertTrue(Math.abs(depth(x, z) - depth(x + 1, z)) <= SnowPile.SLOPE, x + " " + z);
                assertTrue(Math.abs(depth(x, z) - depth(x, z + 1)) <= SnowPile.SLOPE, x + " " + z);
            }
        }
    }

    @Test
    void keepsClosedColumnsFreeAndTheirSurroundingsLow() {
        Set<Spot> closed = Set.of(new Spot(0, 0), new Spot(1, 0));
        drop(20_000, (x, z) -> new Column(depth(x, z), depth(x, z), !closed.contains(new Spot(x, z))));
        assertEquals(0, depth(0, 0));
        assertEquals(0, depth(1, 0));
        assertTrue(depth(0, 1) <= SnowPile.SLOPE);
        assertTrue(depth(0, 4) > 0);
    }

    @Test
    void coversStepsInTheTerrain() {
        drop(3_000, (x, z) -> new Column((x > 0 ? SnowPile.LAYERS : 0) + depth(x, z), depth(x, z), true));
        assertTrue(depth(1, 0) > 0);
        assertTrue(depth(0, 0) > depth(1, 0));
    }
}
