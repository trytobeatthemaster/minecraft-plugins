package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class HandsTest {

    private static final Actor TOM = TestActors.named("Tom");

    private final World world = new World(6, Player.ABWESEND);

    private Settlement until(Predicate<Settlement> wish) {
        for (int day = 0; day < 200; day++) {
            for (Settlement place : world.realm.state().places()) {
                if (wish.test(place)) {
                    return place;
                }
            }
            world.step(Nudges.NONE);
        }
        throw new AssertionError("Dazu kam es nie");
    }

    private Hands hands() {
        return new Hands(world.realm, world.day);
    }

    @Test
    void takesOnlyWhatIsMissing() {
        Settlement place = until(other -> other.project() != null && other.project().phase == Project.Phase.SAMMELN);
        Cost cost = world.realm.work(place.project().work()).stage(place.project().motion().stage()).cost();
        assertEquals(cost.of(Good.HOLZ), hands().donate(place.id(), TOM, Good.HOLZ, 500));
        assertEquals(0, hands().donate(place.id(), TOM, Good.HOLZ, 5));
        assertEquals(0, hands().donate(place.id(), TOM, Good.KEKSE, 5));
        assertThrows(NullPointerException.class, () -> hands().donate(place.id(), null, Good.HOLZ, 5));
    }

    @Test
    void leavesTheLastLoadToTheResidents() {
        Settlement place = until(other -> other.project() != null && other.project().phase == Project.Phase.BAU);
        for (int i = 0; i < 20; i++) {
            hands().build(place.id(), TOM, 900);
        }
        assertEquals(1, place.project().left);
        assertTrue(hands().name(place.id(), TOM, "Zum warmen Socken"));
        assertFalse(hands().name(place.id(), TOM, "§4rot"));
        assertFalse(hands().name(place.id(), TestActors.named("Mia"), "Nie geholfen"));
    }

    @Test
    void movesAtMostTwoVotes() {
        Settlement place = until(other -> !other.agenda.isEmpty() && other.heads() > 4);
        List<Citizen> people = List.copyOf(place.citizens());
        assertTrue(hands().word(place.id(), TOM, people.get(0).id(), Standing.BEFREUNDET));
        assertFalse(hands().word(place.id(), TOM, people.get(0).id(), Standing.BEFREUNDET));
        assertTrue(hands().word(place.id(), TOM, people.get(1).id(), Standing.FREMD));
        assertFalse(hands().word(place.id(), TOM, people.get(2).id(), Standing.BEFREUNDET));
    }

    @Test
    void removesAnOmenOnce() {
        Settlement place = until(other -> other.tale != null);
        assertTrue(hands().avert(place.id(), TOM));
        assertFalse(hands().avert(place.id(), TOM));
    }
}
