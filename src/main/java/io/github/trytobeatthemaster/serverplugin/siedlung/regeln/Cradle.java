package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Wann ein Kind geboren wird und wann es groß ist. Auf die Welt bringt es, wer die Bewohner verwaltet. */
public final class Cradle {

    /** So viele Dorftage dauert die Kindheit */
    static final int CHILDHOOD = 40;
    private static final int MOST_CHILDREN = 3;
    private static final double BIRTH = 0.02;
    private static final double LOVE = 40;
    private static final double THIS_COUPLE = 0.3;
    private static final double BRINGS_CHILD = 0.25;

    public record Parents(UUID mother, UUID father) {
    }

    private Cradle() {
    }

    /** Wird heute ein Kind geboren? Am Morgen fragen, bevor der Tag gerechnet wird. */
    public static Optional<Parents> birth(Realm realm, Settlement place, Folk folk, int day) {
        long children = minds(place, folk).stream().filter(mind -> !mind.adult()).count();
        int beds = place.buildings().stream().mapToInt(building -> realm.gives(place, building).beds()).sum();
        return children < MOST_CHILDREN && beds > place.heads() && Dice.roll(place.uuid(), "geburt", day) < BIRTH
            ? couple(place, folk, day) : Optional.empty();
    }

    private static Optional<Parents> couple(Settlement place, Folk folk, int day) {
        for (Mind mother : minds(place, folk)) {
            for (Mind father : minds(place, folk)) {
                if (mother.adult() && father.adult() && folk.female(mother.id()) && !folk.female(father.id())
                    && mother.bonds().value(father.id()) >= LOVE && !kin(mother, father)
                    && Dice.roll(mother.id(), "paar" + father.id(), day) < THIS_COUPLE) {
                    return Optional.of(new Parents(mother.id(), father.id()));
                }
            }
        }
        return Optional.empty();
    }

    private static boolean kin(Mind one, Mind other) {
        return one.id().equals(other.mother()) || one.id().equals(other.father()) || other.id().equals(one.mother())
            || other.id().equals(one.father()) || one.mother() != null && one.mother().equals(other.mother())
            || one.father() != null && one.father().equals(other.father());
    }

    /** Kinder, die heute groß genug sind. */
    public static List<UUID> grown(Settlement place, Folk folk, int day) {
        return place.citizens().stream().filter(citizen -> day - citizen.since() >= CHILDHOOD).map(Citizen::id)
            .filter(id -> folk.mind(id) != null && !folk.mind(id).adult()).toList();
    }

    /** Bringt dieser Neue ein Kind mit? */
    public static boolean bringsChild(UUID newcomer) {
        return Dice.roll(newcomer, "kind", 0) < BRINGS_CHILD;
    }

    private static List<Mind> minds(Settlement place, Folk folk) {
        return place.citizens().stream().map(citizen -> folk.mind(citizen.id())).filter(Objects::nonNull).toList();
    }
}
