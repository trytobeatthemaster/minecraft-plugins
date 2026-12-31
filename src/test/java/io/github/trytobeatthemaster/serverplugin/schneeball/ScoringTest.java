package io.github.trytobeatthemaster.serverplugin.schneeball;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ScoringTest {

    private final UUID anna = UUID.randomUUID();
    private final UUID ben = UUID.randomUUID();
    private final UUID cleo = UUID.randomUUID();
    private Scoring scoring;

    @BeforeEach
    void setUp() {
        scoring = new Scoring();
        List.of(anna, ben, cleo).forEach(scoring::add);
    }

    @Test
    void losingLastLifeFreezesAndRefillsLives() {
        for (int left = Scoring.LIVES - 1; left >= 1; left--) {
            assertFalse(scoring.hit(cleo, ben, false).frozen());
            assertEquals(left, scoring.lives(ben));
        }
        Scoring.Hit last = scoring.hit(anna, ben, false);
        assertTrue(last.frozen());
        assertEquals(3, last.points());
        assertEquals(Scoring.LIVES, scoring.lives(ben));
        assertEquals(3, scoring.points(anna));
    }

    @Test
    void soleLeaderIsKingAndWorthDouble() {
        assertNull(scoring.king());
        scoring.hit(anna, ben, false);
        assertEquals(anna, scoring.king());
        Scoring.Hit hit = scoring.hit(ben, anna, false);
        assertTrue(hit.kingHit());
        assertEquals(2, hit.points());
        assertEquals(ben, scoring.king());
    }

    @Test
    void kingKeepsCrownOnTie() {
        scoring.change(anna, 3);
        scoring.change(ben, 3);
        assertEquals(anna, scoring.king());
        assertEquals(List.of(anna, ben), scoring.winners());
    }

    @Test
    void finaleDoublesPoints() {
        assertEquals(2, scoring.hit(anna, ben, true).points());
        assertEquals(4, scoring.hit(cleo, anna, true).points());
    }

    @Test
    void pointsNeverDropBelowZero() {
        scoring.change(anna, -1);
        assertEquals(0, scoring.points(anna));
        assertNull(scoring.king());
    }

    @Test
    void crownMovesOnWhenKingLeaves() {
        scoring.change(anna, 5);
        scoring.change(ben, 2);
        scoring.remove(anna);
        assertEquals(ben, scoring.king());
        assertEquals(List.of(ben, cleo), scoring.ranking());
    }

    @Test
    void tiedPlayersShareAPlace() {
        scoring.change(anna, 3);
        scoring.change(ben, 3);
        scoring.change(cleo, 1);
        assertEquals(1, scoring.place(anna));
        assertEquals(1, scoring.place(ben));
        assertEquals(3, scoring.place(cleo));
    }
}
