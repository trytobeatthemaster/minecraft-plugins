package io.github.trytobeatthemaster.serverplugin.weihnachten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GridTest {

    @Test
    void everyChunkOfACellFindsTheSameSpot() {
        Grid grid = new Grid(42, 9);
        for (int cell = -3; cell < 3; cell++) {
            Grid.Spot spot = grid.spotIn(cell, -cell);
            for (int dx = 0; dx < 9; dx++) {
                for (int dz = 0; dz < 9; dz++) {
                    assertEquals(spot, grid.spotFor(cell * 9 + dx, -cell * 9 + dz));
                }
            }
        }
    }

    @Test
    void structuresNeverTouch() {
        for (int spacing : new int[] {1, Grid.MIN_SPACING, 9}) {
            Grid grid = new Grid(7, spacing);
            for (int x = -20; x < 20; x++) {
                for (int z = -20; z < 20; z++) {
                    Grid.Spot spot = grid.spotIn(x, z);
                    for (Grid.Spot other : List.of(grid.spotIn(x + 1, z), grid.spotIn(x, z + 1), grid.spotIn(x + 1, z + 1),
                        grid.spotIn(x + 1, z - 1))) {
                        int distance = Math.max(Math.abs(spot.chunkX() - other.chunkX()), Math.abs(spot.chunkZ() - other.chunkZ()));
                        assertTrue(distance * 16 > 2 * (Plan.EXTENT + Site.APRON), spot + " " + other);
                    }
                }
            }
        }
    }

    @Test
    void spotsDependOnTheSeedAndAreSpreadOut() {
        assertNotEquals(new Grid(1, 9).spotIn(0, 0).seed(), new Grid(2, 9).spotIn(0, 0).seed());
        Set<String> places = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            Grid.Spot spot = new Grid(1, 9).spotIn(i, i * 3);
            places.add(Math.floorMod(spot.chunkX(), 9) + "," + Math.floorMod(spot.chunkZ(), 9));
        }
        assertTrue(places.size() > 30, "nur " + places.size());
    }

    @Test
    void weightsDecideWhatComesFirst() {
        Random random = new Random(5);
        int common = 0;
        for (int i = 0; i < 2000; i++) {
            List<String> order = WeightedOrder.shuffle(List.of("oft", "selten", "nie"),
                value -> value.equals("oft") ? 9 : value.equals("selten") ? 1 : 0, random);
            assertEquals(2, order.size());
            assertFalse(order.contains("nie"));
            common += order.getFirst().equals("oft") ? 1 : 0;
        }
        assertEquals(1800, common, 60);
    }
}
