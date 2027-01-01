package io.github.trytobeatthemaster.serverplugin.roulette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.roulette.Place.Cell;
import io.github.trytobeatthemaster.serverplugin.roulette.TableStore.Saved;
import io.github.trytobeatthemaster.serverplugin.roulette.TableStore.Stage;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlaceTest {

    @Test
    void pointsAndCellsAgreeInEveryDirection() {
        for (int facing = 0; facing < 4; facing++) {
            Place place = new Place(100, 64, -50, facing);
            assertEquals(Felt.LENGTH * Felt.WIDTH, new HashSet<>(place.cells()).size());
            for (int along = 0; along < Felt.LENGTH; along++) {
                for (int across = 0; across < Felt.WIDTH; across++) {
                    var point = place.point(along + 0.3, across + 0.7, 0);
                    assertEquals(place.cell(along, across), new Cell((int) Math.floor(point.x), 64, (int) Math.floor(point.z)));
                    assertEquals(along + 0.3, place.u(point.x, point.z), 1e-9);
                    assertEquals(across + 0.7, place.v(point.x, point.z), 1e-9);
                }
            }
        }
    }

    /** Sonst stünden die Zahlen auf dem Kopf oder spiegelverkehrt. */
    @Test
    void turnsDisplaysWithTheTable() {
        for (int facing = 0; facing < 4; facing++) {
            Place place = new Place(0, 64, 0, facing);
            Quaternionf turn = new Quaternionf().rotateY(place.turn());
            Vector3f right = turn.transform(new Vector3f(1, 0, 0));
            Vector3f ahead = turn.transform(new Vector3f(0, 0, -1));
            assertEquals(place.rightX(), right.x, 1e-5);
            assertEquals(place.rightZ(), right.z, 1e-5);
            assertEquals(place.aheadX(), ahead.x, 1e-5);
            assertEquals(place.aheadZ(), ahead.z, 1e-5);
        }
    }

    @Test
    void standsInFrontOfThePlayerWithTheWheelOnTheLeft() {
        // Blick nach Norden: links ist Westen
        Place place = Place.before(0, 64, 0, 180);
        assertTrue(place.cells().contains(new Cell(0, 64, 0)));
        assertTrue(place.cells().stream().allMatch(cell -> cell.z() <= 0 && cell.z() > -Felt.WIDTH));
        assertEquals(-Felt.LENGTH / 2, place.cell(0, 0).x());
        assertEquals(place, Place.before(0, 64, 0, -180));
    }

    @Test
    void storeKeepsEverything(@TempDir Path folder) throws IOException {
        TableStore store = new TableStore(folder.resolve("roulette.yml"));
        assertEquals(List.of(), store.load());
        List<Saved> tables = List.of(new Saved(new UUID(1, 2), new Place(-5, 70, 9, 3), new UUID(3, 4), Stage.ABBAU,
            Map.of(new Cell(-5, 70, 9), "minecraft:tall_grass[half=lower]"), Map.of(new UUID(3, 4), 35L), List.of(17, 0)));
        store.save(tables);
        assertEquals(tables, store.load());
    }

    @Test
    void brokenFileIsPutAside(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("roulette.yml");
        Files.writeString(file, "tische:\n- x: kaputt\n");
        Assertions.assertThrows(IOException.class, () -> new TableStore(file).load());
        assertTrue(Files.exists(folder.resolve("roulette.yml.kaputt")));
        assertEquals(List.of(), new TableStore(file).load());
    }
}
