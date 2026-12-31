package io.github.trytobeatthemaster.serverplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DistanceTest {

    @Test
    void himmelsrichtungen() {
        assertEquals("340 Blöcke Richtung Osten", Distance.text(340, 0));
        assertEquals("10 Blöcke Richtung Westen", Distance.text(-10, 0));
        assertEquals("10 Blöcke Richtung Süden", Distance.text(0, 10));
        assertEquals("10 Blöcke Richtung Norden", Distance.text(0, -10));
        assertEquals("14 Blöcke Richtung Nordosten", Distance.text(10, -10));
    }
}
