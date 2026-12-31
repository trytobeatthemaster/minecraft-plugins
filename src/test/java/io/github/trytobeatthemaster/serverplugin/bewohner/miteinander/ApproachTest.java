package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Approach.Move;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.BondReason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Incident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApproachTest {

    private static final Actor TOM = TestActors.named("Tom");
    private final VillageClock clock = new VillageClock(0);
    private final Chronicle chronicle = new Chronicle(clock, 1, List.of());
    private final Mind berta = new Mind(new UUID(0, 1), "berta", "Berta", true, Traits.of(1, 0, 0, 0, 2));

    private static Approach.Scene scene(double distance, boolean real, boolean busy, boolean greeted, boolean reward) {
        return new Approach.Scene(distance, real, busy, greeted, reward, true, true, true);
    }

    private Set<Move> moves(Approach.Scene scene) {
        SplittableRandom random = new SplittableRandom(5);
        Set<Move> moves = EnumSet.noneOf(Move.class);
        for (int i = 0; i < 2000; i++) {
            moves.add(Approach.choose(berta, TOM.id(), scene, clock.time(), clock.day(), random));
        }
        return moves;
    }

    @Test
    void strangersGetAGreetingAndNothingElse() {
        assertEquals(Set.of(Move.GRUSS, Move.BITTE), moves(scene(6, true, false, false, false)));
        assertEquals(Set.of(Move.NICHTS), moves(scene(6, true, true, false, false)));
        assertEquals(Set.of(Move.NICHTS), moves(scene(12, true, false, false, false)));
        assertEquals(Set.of(Move.NICHTS, Move.BITTE), moves(scene(6, true, false, true, false)));
    }

    @Test
    void creativePlayersOnlyGetTheShow() {
        for (int i = 0; i < 10; i++) {
            chronicle.bond(berta, TOM, 10, BondReason.HILFE);
            clock.slept(VillageClock.DAY);
        }
        assertEquals(Set.of(Move.NICHTS, Move.STREICH), moves(scene(6, false, false, true, true)));
        assertEquals(Set.of(Move.NICHTS, Move.STREICH, Move.BITTE, Move.KLEINIGKEIT), moves(scene(6, true, false, true, false)));
        chronicle.presented(berta, TOM, false);
        assertTrue(!moves(scene(6, true, false, true, false)).contains(Move.KLEINIGKEIT));
        clock.slept(VillageClock.DAY);
        clock.slept(VillageClock.DAY);
        clock.slept(VillageClock.DAY);
        assertTrue(moves(scene(6, true, false, true, false)).contains(Move.KLEINIGKEIT));
    }

    @Test
    void hurtPeopleKeepTheirDistanceUntilAnApology() {
        for (int i = 0; i < 4; i++) {
            chronicle.bond(berta, TOM, 10, BondReason.HILFE);
            clock.slept(VillageClock.DAY);
        }
        chronicle.witnessed(Incident.by(TOM, Topic.SCHLAG, berta.id()), new Point(0, 0, 0), berta, List.of());
        assertEquals(Set.of(Move.AUSWEICHEN), moves(scene(4, true, false, false, false)));
        assertEquals(Set.of(Move.NICHTS), moves(scene(9, true, false, false, false)));
        chronicle.apologized(berta, TOM);
        assertEquals(Set.of(Move.GRUSS, Move.BITTE), moves(scene(4, true, false, false, false)));
    }

    @Test
    void rewardsComeFirstButNeverDisturb() {
        assertEquals(Set.of(Move.LOHN), moves(scene(9, true, false, false, true)));
        assertEquals(Set.of(Move.NICHTS), moves(scene(9, true, true, true, true)));
    }
}
