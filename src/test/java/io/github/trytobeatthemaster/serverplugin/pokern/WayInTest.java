package io.github.trytobeatthemaster.serverplugin.pokern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.List;
import org.junit.jupiter.api.Test;

class WayInTest {

    private static final Pos SEAT = new Pos(0, 0, 0);

    /**
     * Ein Zimmer im Erdgeschoss, x von -4 bis 5, mit der Tür im Osten zur Wiese. Darüber liegt ein zweites, von dem im Osten eine Treppe
     * außen hinunterführt. Im Westen hat es einen Balkon.
     */
    private record House(boolean stairs, boolean low) implements WayIn.Ground {

        @Override
        public boolean stands(Pos feet) {
            boolean room = feet.y() == 0 && feet.z() == 0 && feet.x() >= -4 && feet.x() <= 5;
            boolean upstairs = feet.y() == 4 && feet.z() == 0 && feet.x() >= -8 && feet.x() <= 6;
            boolean stair = stairs && feet.z() == 0 && feet.x() > 6 && feet.x() < 10 && feet.y() == 10 - feet.x();
            boolean meadow = feet.y() == 0 && (feet.x() >= 10 || feet.x() > 5 && feet.z() != 0 || feet.x() == 6) && feet.x() < 20 && Math.abs(feet.z()) < 20;
            return room || upstairs || stair || meadow;
        }

        @Override
        public boolean isStep(Pos feet) {
            return feet.x() > 6 && feet.x() < 10;
        }

        /** Die Haustür, und im Zimmer darüber auch eine. */
        @Override
        public boolean isDoor(Pos feet) {
            return feet.x() == 5;
        }

        /** low: Über der Treppe hängt ein Balken. */
        @Override
        public boolean free(Pos pos) {
            return !low || pos.x() != 8;
        }
    }

    private static WayIn explored(House house) {
        WayIn way = new WayIn(SEAT, house, null);
        for (int i = 0; i < 100 && !way.explored(); i++) {
            way.explore(50);
        }
        assertTrue(way.explored());
        return way;
    }

    @Test
    void leadsDownTheStairsAndInThroughTheDoor() {
        // Genau über dem Platz: erst nach Osten zur Treppe, nicht hinunterstarren. Auf einer Tür endet kein Stück
        List<Pos> legs = explored(new House(true, false)).legs(new Pos(0, 4, 0));
        assertEquals(new Pos(6, 4, 0), legs.getFirst());
        assertTrue(legs.stream().noneMatch(pos -> pos.x() == 5), legs.toString());
        assertTrue(legs.stream().anyMatch(pos -> pos.x() > 7 && pos.y() == 0), legs.toString());
        assertEquals(0, legs.getLast().y());
        assertTrue(legs.getLast().x() <= 5 && !legs.contains(SEAT), legs.toString());
    }

    @Test
    void whoIsFarAwayGoesToTheEdgeFirst() {
        List<Pos> legs = explored(new House(true, false)).legs(new Pos(40, 0, 3));
        assertEquals(new Pos(19, 0, 3), legs.getFirst());
        assertEquals(List.of(), explored(new House(true, false)).legs(new Pos(2, 0, 0)));
    }

    /** Mitten im Saal steht ein Tisch, außen herum ist Platz. */
    @Test
    void walksAroundTheTable() {
        WayIn way = new WayIn(SEAT, new WayIn.Ground() {
            @Override
            public boolean stands(Pos feet) {
                boolean table = feet.x() > 2 && feet.x() < 8 && Math.abs(feet.z()) < 2;
                return feet.y() == (table ? 1 : 0) && feet.x() >= 0 && feet.x() < 12 && Math.abs(feet.z()) < 4;
            }

            @Override
            public boolean isStep(Pos feet) {
                return false;
            }

            @Override
            public boolean isDoor(Pos feet) {
                return false;
            }

            @Override
            public boolean free(Pos pos) {
                return true;
            }
        }, null);
        way.explore(1000);
        List<Pos> legs = way.legs(new Pos(11, 0, 0));
        assertTrue(legs.size() > 1 && legs.stream().allMatch(pos -> pos.y() == 0), legs.toString());
    }

    @Test
    void withoutStairsOrHeadroomNobodyComesDown() {
        for (House house : List.of(new House(false, false), new House(true, true))) {
            // Von oben kennt er keinen Weg, also will er erst zu einer Stelle unten
            assertTrue(explored(house).legs(new Pos(0, 4, 0)).stream().allMatch(pos -> pos.y() < 4), house.toString());
        }
    }
}
