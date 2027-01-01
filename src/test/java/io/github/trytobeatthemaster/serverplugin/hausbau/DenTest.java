package io.github.trytobeatthemaster.serverplugin.hausbau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DenTest {

    private static final Den DEN = new Den(new Pos(-2, -2, 1), new Pos(3, 0, 5), List.of(new Pos(0, -2, 3), new Pos(1, -2, 3)),
        List.of(new Pos(0, -3, 2), new Pos(1, -3, 2), new Pos(1, -3, 4), new Pos(0, -3, 4)));

    @Test
    void survivesBeingWrittenDown() {
        assertEquals(DEN, Den.read(DEN.write()));
        assertThrows(IllegalArgumentException.class, () -> Den.read("1,2,3"));
        assertThrows(IllegalArgumentException.class, () -> Den.read("a/b/c"));
    }

    @Test
    void turnsWithTheHouse() {
        for (int turns = 0; turns < 4; turns++) {
            Den turned = DEN.turned(turns);
            assertEquals(DEN, turned.turned(4 - turns));
            for (Pos table : turned.table()) {
                assertTrue(turned.contains(table.x(), table.y(), table.z()), turns + " Vierteldrehungen");
            }
        }
        Den moved = DEN.moved(100, 64, -100);
        assertTrue(moved.contains(100, 62, -97) && !moved.contains(100, 65, -97) && !moved.contains(0, 0, 0));
    }

    @Test
    void isRareAndOnlyInLargerInnsAndShops() {
        Site site = Site.flat(21, 21);
        long dens = LongStream.range(0, 50_000).filter(seed ->
            Den.fallsTo(new Commission(site, Purpose.GASTHAUS, Style.RAUREIFHAFEN, 3, 1, seed))).count();
        assertEquals(1.0 / Den.RARITY, dens / 50_000.0, 0.004);
        assertTrue(LongStream.range(0, 2000).noneMatch(seed -> Den.fallsTo(new Commission(site, Purpose.KAPELLE, Style.RAUREIFHAFEN, 5, 1, seed))
            || Den.fallsTo(new Commission(site, Purpose.GASTHAUS, Style.RAUREIFHAFEN, 2, 1, seed))));
    }

    /** Dateien von früher kennen die Angabe nicht, dort gab es keinen. */
    @Test
    void housesFromBeforeHaveNone(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("haus.properties");
        Lot.create(new Lot.Place(new UUID(1, 1), 5, 64, 5, Side.SOUTH, 9, 8), Style.NACHSEND, Purpose.GASTHAUS, 3, 7, new Lot.State(1, false), true)
            .den(true).write(file);
        Files.write(file, Files.readAllLines(file).stream().filter(line -> !line.startsWith("pokerraum")).toList());
        assertFalse(Lot.read(file).den());
    }
}
