package io.github.trytobeatthemaster.serverplugin.effekte;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class FormationTest {

    @Test
    void everyPictureStaysWithinTheDroneLimit() {
        for (Formation formation : List.of(Formation.flake(), Formation.tree(), Formation.snowman(),
            Formation.reindeer(), Formation.heart(), Formation.text("BBBBBBBBBBBB", 1),
            Formation.text("♥♥♥♥♥♥♥♥♥♥♥♥", 1))) {
            assertFalse(formation.dots().isEmpty());
            assertTrue(formation.dots().size() <= Formation.MAX_DOTS, "zu viele: " + formation.dots().size());
            assertTrue(formation.dots().stream().allMatch(dot -> dot.y() >= -1));
        }
    }

    @Test
    void textKeepsWhatDronesCanFly() {
        assertEquals("GRÜSSE ♥", Formation.clean("  grüße   <3 "));
        assertEquals("", Formation.clean("§%&"));
    }

    @Test
    void textReadsFromLeftToRight() {
        // Das L hat links den Strich und unten rechts den Fuß
        List<Formation.Dot> dots = Formation.text("L", 1).dots();
        assertEquals(7, dots.stream().filter(dot -> dot.x() == -2).count());
        assertTrue(dots.stream().filter(dot -> dot.x() == 2).allMatch(dot -> dot.y() == 0));
    }

    @Test
    void rightIsRightOfTheViewer() {
        // Blick nach Süden: vorn ist +z, rechts ist Westen
        Stage south = new Stage(null, 0, 0, 0, 0);
        assertVector(0, 0, 1, south.direction(0, 0, 1));
        assertVector(-1, 0, 0, south.direction(1, 0, 0));
        // Blick nach Westen: rechts ist Norden
        assertVector(0, 0, -1, new Stage(null, 0, 0, 0, 90).direction(1, 0, 0));
    }

    @Test
    void greetingFollowsTheSeason() {
        assertEquals("FROHES FEST", Formation.greeting(LocalDate.of(2026, 12, 24)));
        assertEquals("FROHES NEUES", Formation.greeting(LocalDate.of(2026, 12, 31)));
        assertEquals("LET IT SNOW", Formation.greeting(LocalDate.of(2027, 2, 1)));
        assertEquals(2027, Formation.newYear(LocalDate.of(2026, 12, 31)));
        assertEquals(2027, Formation.newYear(LocalDate.of(2027, 1, 1)));
    }

    private static void assertVector(double x, double y, double z, Vector actual) {
        assertEquals(x, actual.getX(), 1e-9);
        assertEquals(y, actual.getY(), 1e-9);
        assertEquals(z, actual.getZ(), 1e-9);
    }
}
