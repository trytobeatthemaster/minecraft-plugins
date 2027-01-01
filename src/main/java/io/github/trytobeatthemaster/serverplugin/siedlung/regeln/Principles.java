package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Seltene Grundsatzfragen. Sie entscheiden nicht über ein Haus, sondern darüber, was für ein Ort das ist. */
final class Principles {

    private static final int EVERY = 24;

    /** @param yes und no: Kennungen der zwei Antworten, trait spricht für die erste */
    private record Matter(String yes, String no, Trait trait, int sign) {

        boolean open(Settlement place) {
            return !place.principles.contains(yes) && !place.principles.contains(no);
        }
    }

    private static final Matter ROOFS = new Matter("steile_daecher", "flache_daecher", Trait.FLEISSIG, 1);
    private static final Matter GATES = new Matter("mauer", "offene_tore", Trait.MUTIG, -1);
    private static final Matter ALLIANCE = new Matter("bund", "kein_bund", Trait.GESELLIG, 1);
    private static final Matter TOLL = new Matter("zoll", "kein_zoll", Trait.GROSSZUEGIG, -1);
    private static final Matter CHARTER = new Matter("stadtrecht", "dorf_im_herzen", Trait.ALBERN, -1);

    private Principles() {
    }

    static void run(Today today) {
        Settlement place = today.place;
        if (!today.open || today.day - place.lastPrinciple < EVERY || place.project == null || !today.visited) {
            return;
        }
        Matter matter = matter(today);
        if (matter == null) {
            return;
        }
        place.lastPrinciple = today.day;
        long yes = today.adults().stream().filter(person -> matter.sign * person.trait(matter.trait)
            + 2 * today.roll(person, matter.yes) - 0.9 > 0).count();
        long no = today.adults().size() - yes;
        String chosen = yes > no ? matter.yes : matter.no;
        place.principles.add(chosen);
        UUID winner = speaker(today, matter, yes > no);
        UUID loser = speaker(today, matter, yes <= no);
        if (winner != null && loser != null) {
            today.folk.between(loser, winner, Numbers.OUTVOTED);
        }
        today.narrator.about(winner, loser).with("dafuer", Math.max(yes, no)).with("dagegen", Math.min(yes, no));
        today.realm.others(place).stream().max(Comparator.comparingDouble(other ->
            matter == TOLL ? -today.realm.relation(place, other) : today.realm.relation(place, other)))
            .ifPresent(other -> today.narrator.with("ziel", other.name()));
        today.narrator.write(true, "grundsatz." + chosen);
        today.note("Grundsatzfrage entschieden: " + chosen.replace('_', ' ') + ".");
    }

    private static UUID speaker(Today today, Matter matter, boolean yes) {
        int sign = yes ? matter.sign : -matter.sign;
        Today.Person person = today.best(other -> sign * other.trait(matter.trait) > 0, other -> sign * other.trait(matter.trait)
            + today.roll(other, "grundsatz"));
        return person == null ? null : person.id();
    }

    private static Matter matter(Today today) {
        Settlement place = today.place;
        // Merkzeichen verblassen, gezählt wird deshalb, wie oft es erzählt wurde
        int roofs = place.toldTimes.getOrDefault("schneelast", 0);
        int raids = place.toldTimes.getOrDefault("spuren", 0);
        List<Settlement> others = today.realm.others(place);
        if (roofs >= 2 && ROOFS.open(place)) {
            return ROOFS;
        }
        if (raids >= 2 && GATES.open(place)) {
            return GATES;
        }
        if (place.rank == Rank.STADT && CHARTER.open(place)) {
            return CHARTER;
        }
        if (others.stream().anyMatch(other -> today.realm.relation(place, other) >= 60) && ALLIANCE.open(place)) {
            return ALLIANCE;
        }
        return others.stream().anyMatch(other -> today.realm.relation(place, other) < -20) && TOLL.open(place) ? TOLL : null;
    }
}
