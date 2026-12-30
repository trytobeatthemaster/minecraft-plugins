package io.github.trytobeatthemaster.serverplugin.weihnachten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ZoneMapTest {

    @Test
    void landscapesStayInsideTheirCell() {
        for (int seed = 0; seed < 200; seed++) {
            ZoneMap zones = new ZoneMap(seed, 24 + seed % 30, (x, z) -> true);
            int size = zones.size();
            ZoneMap.Center center = zones.centerIn(-1, 2);
            // Rand des Feldes ablaufen: Dort darf keine Landschaft abgeschnitten werden
            for (int i = 0; i < size; i += 3) {
                for (int[] edge : new int[][] {{i, 0}, {i, size - 1}, {0, i}, {size - 1, i}}) {
                    assertTrue(center.distance(edge[0] - size, edge[1] + 2 * size) > 1, "Seed " + seed);
                }
            }
        }
    }

    @Test
    void landscapesCoverAFairShareAndAllKinds() {
        ZoneMap zones = new ZoneMap(20241224, 34, (x, z) -> true);
        Random random = new Random(1);
        Map<Zone, Integer> count = new EnumMap<>(Zone.class);
        int samples = 40_000;
        int covered = 0;
        for (int i = 0; i < samples; i++) {
            Zone zone = zones.at(random.nextInt(40_000) - 20_000, random.nextInt(40_000) - 20_000);
            if (zone != null) {
                covered++;
                count.merge(zone, 1, Integer::sum);
            }
        }
        assertEquals(Zone.values().length, count.size());
        assertTrue(covered > samples * 0.15 && covered < samples * 0.5, covered + " von " + samples);
    }

    @Test
    void landscapesPreferLand() {
        // Land nur westlich von x = 0 in jedem Feld
        ZoneMap half = new ZoneMap(7, 34, (x, z) -> Math.floorMod(x, 34 * 16) < 34 * 8);
        ZoneMap ocean = new ZoneMap(7, 34, (x, z) -> false);
        for (int cell = 0; cell < 50; cell++) {
            assertNull(ocean.centerIn(cell, 0));
            ZoneMap.Center center = half.centerIn(cell, 0);
            assertTrue(center == null || Math.floorMod(center.x(), 34 * 16) < 34 * 9, "Feld " + cell);
        }
    }

    @Test
    void everyDecorStaysInReachAndStandsOnTheGround() {
        for (Zone zone : Zone.values()) {
            for (int seed = 0; seed < 300; seed++) {
                Plan plan = Decor.build(zone, new Random(seed));
                for (Plan.Pos pos : plan.blocks().keySet()) {
                    assertTrue(Math.abs(pos.x()) <= Decor.REACH && Math.abs(pos.z()) <= Decor.REACH && pos.y() >= 1,
                        zone + " " + seed + " " + pos);
                }
            }
        }
    }

    @Test
    void favoritesExist() {
        for (Zone zone : Zone.values()) {
            for (String id : zone.favorites()) {
                assertTrue(Designs.ALL.stream().anyMatch(design -> design.id().equals(id)), id);
            }
        }
    }
}
