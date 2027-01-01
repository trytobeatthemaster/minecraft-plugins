package io.github.trytobeatthemaster.serverplugin.roulette.spiel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt.Spot;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Ledger.Stake;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RouletteTest {

    private static final UUID ANNA = new UUID(0, 1);
    private static final UUID BEN = new UUID(0, 2);

    private static Set<Bet> everyBet() {
        Set<Bet> bets = new HashSet<>();
        for (double u = 0; u < Felt.LENGTH; u += 0.02) {
            for (double v = 0; v < Felt.WIDTH; v += 0.02) {
                Felt.at(u, v).map(Spot::bet).ifPresent(bets::add);
            }
        }
        return bets;
    }

    private static Bet bet(String title) {
        return Felt.FIELDS.stream().map(Spot::bet).filter(bet -> bet.title().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void wheelHasEveryNumberOnceAndAlternatesColors() {
        assertEquals(37, new HashSet<>(Wheel.ORDER).size());
        for (int i = 1; i < 36; i++) {
            assertFalse(Wheel.color(Wheel.ORDER.get(i)) == Wheel.color(Wheel.ORDER.get(i + 1)), "Fach " + i);
        }
    }

    /** So viele Wetten jeder Art gibt es an einem echten Tisch mit einer Null. */
    @Test
    void offersExactlyTheBetsOfARealTable() {
        Map<Integer, Integer> bySize = new HashMap<>();
        everyBet().forEach(bet -> bySize.merge(bet.numbers().size(), 1, Integer::sum));
        assertEquals(Map.of(1, 37, 2, 60, 3, 14, 4, 23, 6, 11, 12, 6, 18, 6), bySize);
    }

    @Test
    void everyBetLosesTheSameShareInTheLongRun() {
        for (Bet bet : everyBet()) {
            long back = IntStream.rangeClosed(0, 36).filter(bet::wins).count() * (bet.factor() + 1);
            assertEquals(36, back, bet.title());
        }
    }

    /** Die Chips liegen dort, wo man auch hinzielt, sonst bekäme man sie nicht wieder weg. */
    @Test
    void chipsLieOnTheirOwnSpot() {
        for (double u = 0; u < Felt.LENGTH; u += 0.05) {
            for (double v = 0; v < Felt.WIDTH; v += 0.05) {
                Felt.at(u, v).ifPresent(spot -> {
                    double inside = spot.v() >= 3.74 ? spot.v() - 0.01 : spot.v();
                    assertEquals(spot.bet(), Felt.at(spot.u(), inside).orElseThrow().bet());
                    assertTrue(spot.u() >= spot.fromU() && spot.u() <= spot.toU() && spot.v() >= spot.fromV() && spot.v() <= spot.toV());
                });
            }
        }
    }

    @Test
    void wheelAndFieldsDoNotOverlap() {
        Felt.FIELDS.forEach(field -> assertFalse(Felt.isWheel(field.fromU(), field.v()), field.bet().title()));
        assertTrue(Felt.at(Felt.HUB_U, Felt.HUB_V).isEmpty());
    }

    @Test
    void paysLikeARealTable() {
        Ledger ledger = new Ledger();
        ledger.place(new Stake(ANNA, bet("17"), true), 10);
        ledger.place(new Stake(ANNA, bet("Schwarz"), true), 20);
        ledger.place(new Stake(ANNA, bet("Gerade"), true), 5);
        ledger.place(new Stake(BEN, bet("Rot"), false), 50);
        assertEquals(List.of(new Ledger.Result(ANNA, true, 35, 400), new Ledger.Result(BEN, false, 50, 0)), ledger.settle(17));
        assertEquals(Map.of(ANNA, 35L), ledger.owed());
    }

    @Test
    void zeroBeatsAllOutsideBets() {
        for (Bet bet : everyBet()) {
            assertEquals(bet.numbers().contains(0), bet.wins(0));
            assertFalse(bet.numbers().size() >= 12 && bet.wins(0), bet.title());
        }
    }

    @Test
    void keepsLimits() {
        Ledger ledger = new Ledger();
        assertNull(ledger.objection(ANNA, bet("17"), 50));
        assertNotNull(ledger.objection(ANNA, bet("17"), 51));
        ledger.place(new Stake(ANNA, bet("Rot"), true), 200);
        assertNotNull(ledger.objection(ANNA, bet("17"), 1));
        assertNull(ledger.objection(BEN, bet("17"), 1));
        assertEquals(200, ledger.take(new Stake(ANNA, bet("Rot"), true)));
        assertEquals(0, ledger.take(new Stake(ANNA, bet("Rot"), true)));
        for (int i = 1; i <= Ledger.MOST_FIELDS; i++) {
            ledger.place(new Stake(ANNA, bet("" + i), true), 1);
        }
        assertNotNull(ledger.objection(ANNA, bet("36"), 1));
        assertNull(ledger.objection(ANNA, bet("1"), 1));
    }

    @Test
    void ballEndsInItsPocket() {
        assertEquals(0, Spin.angle(1));
        assertEquals(Spin.POCKET, Spin.radius(1), 1e-9);
        assertEquals(Spin.TRACK, Spin.radius(0), 1e-9);
        for (int tick = 1; tick <= Spin.TICKS; tick++) {
            double before = (tick - 1) / (double) Spin.TICKS;
            double now = tick / (double) Spin.TICKS;
            assertTrue(Spin.angle(now) < Spin.angle(before));
            assertTrue(Math.abs(Spin.height(now) - Spin.height(before)) < 0.08, "Sprung bei " + tick);
        }
    }
}
