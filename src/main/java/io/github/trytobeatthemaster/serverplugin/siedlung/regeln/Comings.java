package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mood;
import java.util.List;
import java.util.UUID;

/** Wer kommt und wer geht. */
final class Comings {

    private static final int SUITCASE_SHOWN = 2;
    private static final double CONTENT = 1.6;

    private final Today today;
    private final Settlement place;

    Comings(Today today) {
        this.today = today;
        place = today.place;
    }

    void run() {
        children();
        guests();
        suitcases();
    }

    /** Kinder bringt die Welt, der Ort freut sich nur. */
    private void children() {
        for (Citizen citizen : place.citizens()) {
            Mind mind = today.folk.mind(citizen.id());
            if (mind == null || mind.adult() != citizen.child) {
                continue;
            }
            citizen.child = !mind.adult();
            if (citizen.child && today.day - citizen.since <= 1 && bornHere(citizen, mind)) {
                today.narrator.about(citizen.id(), mind.mother()).write(false, "kind");
            } else if (!citizen.child) {
                citizen.since = today.day;
                today.narrator.about(citizen.id(), mind.mother()).write(false, "erwachsen");
            }
        }
    }

    /** Wer mit den Eltern ankam, ist nicht hier geboren. */
    private boolean bornHere(Citizen child, Mind mind) {
        return place.citizen(mind.mother()).filter(mother -> mother.since < child.since).isPresent();
    }

    /** Lebt kein Erwachsener mehr hier, macht schon am nächsten Tag jemand wieder Licht. */
    void rescue() {
        if (today.open && place.grows() && today.day > place.lastGuest) {
            UUID first = arrive();
            if (first != null) {
                today.narrator.about(first, null).write(true, "gast.verwaist");
            }
        }
    }

    private void guests() {
        int adults = today.adults().size();
        boolean emergency = adults < Numbers.SMALL;
        int waited = today.day - place.lastGuest;
        // Wer mit dem Boot kommt, wohnt zuerst im Gasthaus
        boolean boat = today.hurries() && today.has(Craft.STEG);
        long homeless = place.citizens().stream().filter(citizen -> citizen.home == 0).count();
        int every = boat ? Growth.BOAT_EVERY : Numbers.GUEST_EVERY;
        boolean welcome = place.foodDays() >= Numbers.GUEST_FOOD
            && homeless < (boat && today.effect(Effect.TREFFPUNKT) > 0 ? Growth.LODGERS : 1)
            && today.spirits() >= CONTENT && place.heads() < Ranks.mostPeople(today);
        if (!today.open || !place.grows() || waited < (emergency ? every / 2 : every) || !welcome && !emergency
            || adults >= Numbers.FEWEST_ADULTS
                && !today.luck.chance("gast", ((boat ? Growth.BOAT_CHANCE : Numbers.GUEST_CHANCE)
                + (place.principles.contains("offene_tore") ? 0.15 : 0)) * place.pace() / Settlement.NORMAL_PACE)) {
            return;
        }
        UUID first = arrive();
        if (first != null) {
            today.mark(Trace.Kind.GAST, Folk.Moment.NEUIGKEIT, first, null, 0, "ist neu hier");
            Mind child = today.realm.children(place, today.folk, first).stream().findFirst().orElse(null);
            today.narrator.about(first, best(first)).with("kind", child == null ? "" : child.name())
                .write(false, boat && child == null ? "gast.boot" : "gast.kind", "gast");
        }
    }

    /** Neue Leute schlafen zuerst im Lager. Genau daraus entsteht der Wunsch nach einem Haus. */
    UUID arrive() {
        List<UUID> arrived = today.folk.arrive(place.id(), Ranks.mostPeople(today) - place.heads());
        for (UUID id : arrived) {
            place.join(id, today.day);
            today.changes.add(new Change.Arrived(place.id(), id));
        }
        today.peopleChanged();
        if (arrived.isEmpty()) {
            return null;
        }
        place.lastGuest = today.day;
        return arrived.getFirst();
    }

    private UUID best(UUID except) {
        Today.Person person = today.best(other -> !other.id().equals(except), other -> today.roll(other, "empfang"));
        return person == null ? null : person.id();
    }

    /** Wer lange unglücklich ist, stellt den Koffer vor die Tür. */
    private void suitcases() {
        for (Today.Person person : List.copyOf(today.adults())) {
            Citizen citizen = person.citizen();
            Mood mood = today.mood(person);
            int change = (citizen.home == 0 ? 1 : 0) + (place.feuding(person.id()) ? 1 : 0) + (mood == Mood.BEDRUECKT ? 1 : 0)
                + (today.day - citizen.refusedOn < 3 ? 1 : 0);
            change -= mood == Mood.STRAHLT ? 2 : mood == Mood.ZUFRIEDEN && change == 0 ? 1 : 0;
            citizen.packed = Math.clamp(citizen.packed + change, 0, Numbers.PACKED + 2);
            if (citizen.packed < (citizen.packedSince < 0 ? Numbers.PACKED : Numbers.UNPACKED)) {
                if (citizen.packedSince >= 0) {
                    today.narrator.about(person.id(), best(person.id())).write(false, "koffer.bleibt");
                }
                citizen.packedSince = -1;
            } else if (citizen.packedSince < 0) {
                citizen.packedSince = today.day;
                today.changes.add(new Change.Leaving(place.id(), person.id(), ""));
            } else if (today.day - citizen.packedSince >= SUITCASE_SHOWN && today.open
                && today.adults().size() >= Numbers.SMALL && today.day - place.lastLeaver >= Numbers.LEAVE_EVERY) {
                leave(person);
                return;
            }
        }
    }

    private void leave(Today.Person person) {
        Settlement goal = today.realm.refuge(today, person.id(), person.citizen().home == 0);
        if (goal == null) {
            return;
        }
        String reason = place.feuding(person.id()) ? "streit" : person.citizen().home == 0 ? "bett" : "laune";
        UUID rival = place.feuds.stream().filter(feud -> feud.has(person.id())).findFirst()
            .map(feud -> feud.one().equals(person.id()) ? feud.other() : feud.one()).orElse(null);
        today.mark(Trace.Kind.FORTGANG, Folk.Moment.STREIT, person.id(), rival, 0, "ist fortgezogen");
        today.narrator.about(person.id(), rival).with("ziel", goal.name()).write(true, "fort." + reason);
        move(person.id(), goal);
        for (Mind child : today.realm.children(place, today.folk, person.id())) {
            move(child.id(), goal);
        }
        place.lastLeaver = today.day;
        today.peopleChanged();
    }

    private void move(UUID id, Settlement goal) {
        place.leave(id);
        Citizen moved = goal.join(id, today.day);
        moved.skill = 1;
        today.folk.moved(id, place.id(), goal.id());
        today.changes.add(new Change.Leaving(place.id(), id, goal.id()));
        goal.trace(new Trace(0, Trace.Kind.GAST, id, null, 0, today.day, 20));
    }
}
