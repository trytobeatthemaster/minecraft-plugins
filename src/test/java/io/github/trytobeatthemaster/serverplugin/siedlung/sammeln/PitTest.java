package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Pit.Cell;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Pit.Stone;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PitTest {

    private static final Area AREA = Area.of(40, -5, 9, 7);
    private static final List<Stone> ROCK = Pit.ORDER.stream().map(cell -> new Stone("stone", "")).toList();

    private static Pit empty() {
        return new Pit(AREA, 70, ROCK, 0, -1, false);
    }

    @Test
    void everyCutIsReachableAndLeavesAWayOut() {
        int[][] depth = new int[10][7];
        Pit pit = empty();
        assertEquals(210, Pit.SIZE);
        assertEquals(Pit.SIZE, new HashSet<>(Pit.ORDER).size());
        while (pit.open()) {
            Cell feet = pit.stand();
            assertEquals(depth[feet.x() + 1][feet.z()], feet.down());
            int end = pit.end();
            assertTrue(end - pit.dug() >= 4 && end - pit.dug() <= 8);
            while (pit.dug() < end) {
                Cell cut = Pit.ORDER.get(pit.dug());
                assertEquals(cut.down(), depth[cut.x() + 1][cut.z()]);
                double distance = Math.hypot(Math.hypot(cut.x() - feet.x(), cut.z() - feet.z()), cut.down() - feet.down() + 2.1);
                assertTrue(distance <= 4);
                assertTrue(++depth[cut.x() + 1][cut.z()] <= 4);
                pit = pit.cut(1, ROCK.get(pit.dug()));
                checkExit(depth);
            }
        }
        for (int x = 1; x <= 9; x++) {
            assertEquals(Math.min(4, x), depth[x][3]);
        }
        while (pit.dug() > 0) {
            pit = pit.filled();
            Cell cell = Pit.ORDER.get(pit.dug());
            depth[cell.x() + 1][cell.z()]--;
            checkExit(depth);
        }
    }

    @Test
    void afterAnInterruptionTheNextWorkerStandsOnFirmGround() {
        Pit pit = empty();
        int[][] depth = new int[10][7];
        while (pit.open()) {
            Cell feet = pit.stand();
            assertEquals(depth[feet.x() + 1][feet.z()], feet.down());
            for (int i = pit.dug(); i < pit.end(); i++) {
                Cell cut = Pit.ORDER.get(i);
                assertFalse(cut.x() == feet.x() && cut.z() == feet.z());
                assertTrue(Math.hypot(Math.hypot(cut.x() - feet.x(), cut.z() - feet.z()), cut.down() - feet.down() + 2.1) <= 4);
            }
            Cell next = Pit.ORDER.get(pit.dug());
            depth[next.x() + 1][next.z()]++;
            pit = pit.cut(1, ROCK.get(pit.dug()));
        }
    }

    /** Von der Oberkante aus über Stufen höchstens der Höhe eins. */
    private static void checkExit(int[][] depth) {
        var queue = new ArrayDeque<Integer>();
        var reached = new HashSet<Integer>();
        queue.add(0);
        while (!queue.isEmpty()) {
            int at = queue.remove();
            if (reached.add(at)) {
                int x = at / 7;
                int z = at % 7;
                for (int offset : new int[] {-7, 7, -1, 1}) {
                    int next = at + offset;
                    if (next >= 0 && next < 70 && Math.abs(next % 7 - z) <= 1
                        && Math.abs(depth[x][z] - depth[next / 7][next % 7]) <= 1) {
                        queue.add(next);
                    }
                }
            }
        }
        assertEquals(70, reached.size());
    }

    @Test
    void fiveDaysRestoreEveryOriginalBlockAndItsCover() {
        Pit pit = empty();
        Map<Cell, Stone> ground = new HashMap<>();
        for (Cell cell : Pit.ORDER) {
            String cover = cell.down() == 0 ? cell.z() == 0 ? "short_grass" : "snow[layers=3]" : "";
            Stone stone = new Stone(cell.down() == 0 ? "grass_block[snowy=true]" : "andesite", cover);
            ground.put(cell, stone);
            pit = pit.cut(20, stone);
        }
        assertFalse(pit.open());
        assertEquals(0, pit.due(20));
        assertEquals(Pit.SIZE, pit.due(25));
        assertEquals(0, pit.leave(20).due(25));
        assertFalse(pit.leave(20).forgotten(24));
        assertTrue(pit.leave(20).forgotten(25));
        assertFalse(pit.forgotten(25));
        for (int today = 21; today <= 25; today++) {
            assertEquals(42, pit.due(today));
            while (pit.due(today) > 0) {
                int i = pit.dug() - 1;
                assertEquals(ground.remove(Pit.ORDER.get(i)), pit.original().get(i));
                pit = pit.filled();
            }
            assertEquals(today == 25, pit.open());
        }
        assertTrue(ground.isEmpty());
    }

    @Test
    void theChunkKnowsWhichChangesReachedTheWorld() {
        Pit visible = empty().cut(1, new Stone("stone", ""));
        Pit file = visible.cut(1, new Stone("stone", ""));
        assertEquals(visible, file.resume(visible.mark()));
        assertEquals(empty(), visible.resume(null));
        assertFalse(file.resume(visible.leave(20).mark()).open());
        Pit depleted = new Pit(AREA, 70, ROCK, Pit.SIZE, 20, false);
        assertEquals(depleted, depleted.filled().resume(depleted.mark()));
        assertEquals(depleted.filled(), depleted.resume(depleted.filled().mark()));
    }

    @Test
    void neverDigOreOrBuildings() {
        for (Material type : List.of(Material.DIAMOND_ORE, Material.IRON_ORE, Material.CHEST, Material.STONE_BRICKS,
            Material.COBBLESTONE, Material.WATER, Material.AIR)) {
            assertFalse(Quarry.natural(type));
        }
        assertTrue(Quarry.natural(Material.STONE));
    }

    @Test
    void aPartialFileNeverStartsASecondPit(@TempDir Path folder) throws IOException {
        UUID world = UUID.randomUUID();
        Path file = folder.resolve("sammeln.json");
        var animal = new SheepSlot(UUID.randomUUID(), 4);
        Journal.Page page = new Journal.Page(world, empty().cut(3, new Stone("grass_block", "snow[layers=2]")),
            Area.of(-60, 20, 19, 13), new Quota(5, 3, 1), Map.of("ort:1/0", animal));
        page.write(file);
        String whole = Files.readString(file);
        Files.writeString(folder.resolve("sammeln.json.tmp"), whole.substring(0, whole.length() / 2));
        assertEquals(page, Journal.Page.read(file, world));
        assertThrows(IOException.class, () -> Journal.Page.read(file, UUID.randomUUID()));
        Files.writeString(file, whole.substring(0, whole.length() / 2));
        assertThrows(IOException.class, () -> Journal.Page.read(file, world));
        Files.writeString(file, "{}");
        assertThrows(IOException.class, () -> Journal.Page.read(file, world));
    }
}
