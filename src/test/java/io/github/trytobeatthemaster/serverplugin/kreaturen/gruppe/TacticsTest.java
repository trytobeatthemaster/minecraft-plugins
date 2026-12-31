package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Tactics.Distance;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Tactics.Move;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TacticsTest {

    @Test
    void archersKeepTheirDistance() {
        assertEquals(Move.BACK_OFF, Tactics.keep(6, 10, 14));
        assertEquals(Move.HOLD, Tactics.keep(12, 10, 14));
        assertEquals(Move.APPROACH, Tactics.keep(20, 10, 14));
    }

    @Test
    void archersCanBeCaught() {
        int standing = 0;
        for (int since = 0; since < 110; since++) {
            standing += Tactics.keep(6, 10, 14, since) == Move.HOLD ? 1 : 0;
        }
        assertEquals(80, standing);
        assertEquals(Move.BACK_OFF, Tactics.keep(6, 10, 14, 110));
        assertEquals(Move.APPROACH, Tactics.keep(20, 10, 14, 50));
    }

    @Test
    void onlyTheLonelyAndHurtGiveUp() {
        assertTrue(Tactics.givesUp(5, 24, 0));
        assertFalse(Tactics.givesUp(5, 24, 1));
        assertFalse(Tactics.givesUp(12, 24, 0));
        assertFalse(Tactics.givesUp(0, 24, 0));
    }

    @Test
    void neverMoreThanThreeOnOnePlayer() {
        List<Distance<Integer, String>> distances = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            distances.add(new Distance<>(i, "nah", 2 + i));
            distances.add(new Distance<>(i, "fern", 20 + i));
        }
        Map<Integer, String> targets = Tactics.assign(distances, null, 3);
        assertEquals(5, targets.size());
        assertEquals(3, targets.values().stream().filter("nah"::equals).count());
        assertEquals(3, Tactics.assign(distances, "fern", 3).values().stream().filter("fern"::equals).count());
        assertEquals(3, Tactics.assign(distances.stream().filter(d -> d.player().equals("nah")).toList(), null, 3).size());
    }

    @Test
    void swapNeverReturnsTheOwnGift() {
        for (int seed = 0; seed < 200; seed++) {
            Map<String, String> givers = Swap.draw(List.of("a", "b", "c"), new Random(seed));
            assertEquals(3, givers.values().stream().distinct().count());
            givers.forEach((to, from) -> assertNotEquals(to, from));
        }
        assertEquals(Map.of("a", "a"), Swap.draw(List.of("a"), new Random(1)));
    }

    @Test
    void danceTurnsBackWithoutJumps() {
        double last = 0;
        for (int tick = 0; tick < 2000; tick++) {
            double turn = Formation.danceTurn(tick, 256, 0.5);
            assertTrue(Math.abs(turn - last) <= 0.5);
            last = turn;
        }
        assertEquals(0, Formation.danceTurn(512, 256, 0.5));
        assertEquals(5, Math.hypot(Formation.circle(3, 10, 5, 17).x(), Formation.circle(3, 10, 5, 17).z()), 1e-9);
    }
}
