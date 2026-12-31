package io.github.trytobeatthemaster.serverplugin.pokern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.List;
import org.junit.jupiter.api.Test;

class WayInTest {

    /** Ein Zimmer im ersten Stock, eine Treppe nach Osten hinunter, dahinter die Wiese. Im Westen ein Balkon. */
    private static final class House implements WayIn.Ground {

        private final boolean stairs;

        private House(boolean stairs) {
            this.stairs = stairs;
        }

        @Override
        public boolean stands(Pos feet) {
            boolean upstairs = feet.y() == 4 && feet.z() == 0 && feet.x() >= -4 && feet.x() <= 5;
            boolean stair = stairs && feet.z() == 0 && feet.x() > 5 && feet.x() < 10 && feet.y() == 9 - feet.x();
            boolean meadow = feet.y() == 0 && (feet.x() >= 9 || feet.z() != 0) && Math.abs(feet.x()) < 60 && Math.abs(feet.z()) < 60;
            return upstairs || stair || meadow;
        }

        @Override
        public boolean underSky(Pos feet) {
            return feet.x() < -1 || feet.x() > 10;
        }
    }

    @Test
    void leadsUpTheStairsAndNotOverTheBalcony() {
        List<Pos> way = WayIn.search(new Pos(0, 4, 0), new House(true));
        assertTrue(way.size() >= 3, way.toString());
        assertEquals(0, way.getFirst().y());
        assertTrue(way.getFirst().x() > 10, way.toString());
        assertEquals(4, way.getLast().y());
    }

    @Test
    void findsNothingWithoutStairs() {
        assertEquals(List.of(), WayIn.search(new Pos(0, 4, 0), new House(false)));
    }
}
