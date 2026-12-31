package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import java.util.Random;
import org.junit.jupiter.api.Test;

class HomesTest {

    private static final Area AREA = Area.of(0, 0, 64, 64);

    private static Homes homes(Area house, boolean furnished, boolean dug) {
        Mask placed = new Mask(AREA);
        Mask hole = new Mask(AREA);
        (dug ? hole : placed).set(house);
        Mask furniture = new Mask(AREA);
        if (furnished) {
            placed.set(house.minX(), house.minZ());
            furniture.set(house.minX(), house.minZ());
        }
        return Homes.find(placed, hole, furniture);
    }

    @Test
    void aFurnishedHouseKeepsItsDistance() {
        Homes homes = homes(Area.of(20, 20, 5, 5), true, false);
        assertTrue(homes.closed().get(12, 12));
        assertTrue(homes.closed().get(32, 32));
        assertFalse(homes.closed().get(11, 20));
        assertFalse(homes.closed().get(33, 20));
        assertFalse(homes.built().get(19, 20));
    }

    @Test
    void wallsWithoutFurnitureOnlyCloseThemselves() {
        Homes homes = homes(Area.of(20, 20, 5, 5), false, false);
        assertTrue(homes.closed().get(20, 20));
        assertFalse(homes.closed().get(19, 20));
    }

    @Test
    void aTorchOrAChestIsNoHome() {
        Homes homes = homes(Area.of(20, 20, 1, 1), true, false);
        assertTrue(homes.closed().get(20, 20));
        assertFalse(homes.closed().get(21, 20));
        assertFalse(homes.around().get(20, 20));
    }

    @Test
    void aCaveCountsOnceSomeoneMovesIn() {
        assertTrue(homes(Area.of(20, 20, 5, 5), true, true).closed().get(28, 28));
        Homes empty = homes(Area.of(20, 20, 5, 5), false, true);
        assertFalse(empty.closed().get(22, 22));
    }

    @Test
    void whatIsTakenDownIsForgotten() {
        Prints prints = Prints.none();
        prints.place(3, 70, 4, false);
        prints.place(3, 71, 4, true);
        prints.remove(3, 60, 4, true);
        assertTrue(prints.placedColumns().get(Prints.column(3, 4)));
        assertTrue(prints.furnishedColumns().get(Prints.column(3, 4)));
        prints.remove(3, 71, 4, false);
        assertTrue(prints.placedColumns().get(Prints.column(3, 4)));
        assertFalse(prints.furnishedColumns().get(Prints.column(3, 4)));
        prints.remove(3, 70, 4, false);
        assertFalse(prints.placedColumns().get(Prints.column(3, 4)));
        assertTrue(prints.dugColumns().get(Prints.column(3, 4)));
    }

    @Test
    void printsSurviveTheDisk() {
        Prints prints = Prints.none();
        Random random = new Random(5);
        for (int i = 0; i < 400; i++) {
            prints.place(random.nextInt(16), random.nextInt(-64, 320), random.nextInt(16), random.nextInt(9) == 0);
            prints.remove(random.nextInt(16), random.nextInt(-64, 320), random.nextInt(16), true);
        }
        Prints read = Prints.read(prints.write());
        assertEquals(prints.placedColumns(), read.placedColumns());
        assertEquals(prints.furnishedColumns(), read.furnishedColumns());
        assertEquals(prints.dugColumns(), read.dugColumns());
        assertThrows(IllegalArgumentException.class, () -> Prints.read(new byte[] {1, 2, 3, 4, 5}));
        assertThrows(IllegalArgumentException.class, () -> Prints.read(new byte[0]));
    }
}
