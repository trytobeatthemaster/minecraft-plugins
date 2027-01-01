package io.github.trytobeatthemaster.serverplugin.weihnachten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LayoutTest {

    @TempDir
    Path folder;

    @Test
    void readsZonesAndPlaces() throws IOException {
        Path file = folder.resolve("karte.json");
        Files.writeString(file, """
            {"seed": 1, "landschaften": [{"art": "FROSTLIGHT", "x": -500, "z": 300, "radius": 100}],
             "weihnachten": [{"art": "eispalast", "x": -505, "z": 303, "drehung": 2}]}""");
        Layout layout = Layout.read(file);
        ZoneMap zones = new ZoneMap(layout.zones());

        assertEquals(Zone.FROSTLIGHT, zones.at(-500, 300));
        assertNull(zones.at(500, 300));
        Layout.Place place = layout.placeIn(-505 >> 4, 303 >> 4);
        assertEquals("eispalast", place.id());
        assertEquals(2, place.turn());
        assertNull(layout.placeIn(0, 0));
        assertTrue(layout.isSite(-500, 300, 20));
        assertFalse(layout.isSite(-400, 300, 20));
    }

    @Test
    void cardWithoutChristmasIsEmpty() throws IOException {
        Path file = folder.resolve("karte.json");
        Files.writeString(file, "{}");
        assertEquals(Layout.EMPTY, Layout.read(file));
    }
}
