package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.List;
import java.util.UUID;

/** Kränkung, Fehde und Versöhnung. */
final class Quarrels {

    private static final int APOLOGY = 15;
    private static final int LATELY = 6;

    private Quarrels() {
    }

    static void outvoted(Today today, Motion motion, Ballot ballot) {
        for (UUID against : ballot.with(Vote.Stance.DAGEGEN)) {
            today.folk.between(against, motion.speaker(), Numbers.OUTVOTED);
        }
        if (ballot.sharpest() != null) {
            check(today, ballot.sharpest().who(), motion.speaker(), subject(today, motion));
        }
    }

    static void refused(Today today, Motion motion, Vote sharpest) {
        if (sharpest != null) {
            today.folk.between(motion.speaker(), sharpest.who(), usual(today) ? Numbers.USED_TO_IT : Numbers.SNUBBED);
            check(today, motion.speaker(), sharpest.who(), subject(today, motion));
        }
    }

    /** Wo alle paar Tage etwas durchfällt, nimmt man es weniger persönlich. */
    private static boolean usual(Today today) {
        return today.hurries() && today.place.refusals.stream()
            .anyMatch(refusal -> refusal.day() < today.day && today.day - refusal.day() <= LATELY);
    }

    private static String subject(Today today, Motion motion) {
        return "die Sache mit " + today.realm.noun(today.place, motion).to();
    }

    /** Ein schlechtes Verhältnis nach einem Anlass wird zur Fehde mit Namen. */
    static boolean check(Today today, UUID one, UUID other, String name) {
        Settlement place = today.place;
        if (one.equals(other) || today.bond(one, other) >= Numbers.FEUD_BELOW || place.feuds.size() >= Numbers.MOST_FEUDS
            || place.feud(one, other).isPresent()) {
            return false;
        }
        place.feuds.add(new Feud(one, other, name, today.day));
        today.mark(Trace.Kind.FEHDE, Folk.Moment.STREIT, one, other, 0, name);
        today.note(today.folk.mind(one).name() + " und " + today.folk.mind(other).name() + " streiten: " + name + ".");
        return true;
    }

    /** Jeden Tag: Manche entschuldigen sich, vieles verjährt. */
    static void heal(Today today) {
        Settlement place = today.place;
        for (Feud feud : List.copyOf(place.feuds)) {
            Today.Person one = today.person(feud.one());
            Today.Person other = today.person(feud.other());
            if (one == null || other == null) {
                place.feuds.remove(feud);
                continue;
            }
            int kindness = one.trait(Trait.GROSSZUEGIG) + other.trait(Trait.GROSSZUEGIG);
            if (today.roll(one, "entschuldigung") < 0.06 + 0.02 * kindness) {
                today.folk.between(feud.one(), feud.other(), APOLOGY);
            }
            if (today.bond(feud.one(), feud.other()) >= 0 && today.bond(feud.other(), feud.one()) >= 0) {
                settle(today, feud);
            }
        }
    }

    private static void settle(Today today, Feud feud) {
        today.place.feuds.remove(feud);
        today.mark(Trace.Kind.VERSOEHNT, Folk.Moment.NEUIGKEIT, feud.one(), feud.other(), 0, feud.name());
        int days = today.day - feud.since();
        today.realm.counters().feudEnded(days);
        today.note(today.folk.mind(feud.one()).name() + " und " + today.folk.mind(feud.other()).name() + " haben sich vertragen.");
        if (days >= 4) {
            today.narrator.about(feud.one(), feud.other()).with("sache", feud.name()).with("zahl", Patterns.number(days))
                .write(false, "versoehnt");
        }
    }

    /** Fest oder Vermittlung hilft jeder Fehde. */
    static void sooth(Today today, int by) {
        for (Feud feud : today.place.feuds) {
            today.folk.between(feud.one(), feud.other(), by);
        }
    }
}
