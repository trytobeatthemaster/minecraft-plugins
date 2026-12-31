package io.github.trytobeatthemaster.serverplugin.kreaturen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class AppetiteTest {

    private static final UUID IDLE = new UUID(0, 1);
    private static final UUID OTHER = new UUID(0, 2);

    private static int bites(Appetite appetite, UUID player, int from, int to) {
        int bites = 0;
        for (int tick = from; tick < to; tick += 40) {
            if (appetite.wants(player, tick)) {
                appetite.bite(player, tick);
                bites++;
            }
        }
        return bites;
    }

    @Test
    void idlePlayerSurvives() {
        Appetite appetite = new Appetite();
        assertEquals(Appetite.MAX_BITES, bites(appetite, IDLE, 0, Appetite.SATED_TICKS));
        assertTrue(appetite.wants(OTHER, 1000));
        assertTrue(appetite.wants(IDLE, 2 * Appetite.SATED_TICKS));
    }

    @Test
    void hittingItMakesItBiteAgain() {
        Appetite appetite = new Appetite();
        bites(appetite, IDLE, 0, 400);
        assertFalse(appetite.wants(IDLE, 400));
        appetite.provoke(IDLE, 400);
        assertTrue(appetite.wants(IDLE, 400));
    }
}
