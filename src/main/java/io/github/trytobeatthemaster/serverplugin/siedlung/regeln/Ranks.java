package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** Wann ein Ort die nächste Stufe erreicht. */
final class Ranks {

    private Ranks() {
    }

    static void run(Today today) {
        Settlement place = today.place;
        if (place.rank == Rank.STADT || !reached(today)) {
            return;
        }
        place.rank = Rank.values()[place.rank.ordinal() + 1];
        if (place.rank == Rank.GROSSES_DORF && today.realm.state().chosen.isEmpty()) {
            today.realm.state().chosen = place.id();
        }
        today.changes.add(new Change.Ranked(place.id(), place.rank));
        today.narrator.about(null, null).with("zahl", place.heads()).with("haeuser", today.houses())
            .write(true, "stufe." + place.rank.name().toLowerCase(Locale.ROOT));
    }

    private static boolean reached(Today today) {
        int heads = today.place.heads();
        return needed(today).isEmpty() && switch (today.place.rank) {
            case WEILER -> heads >= 11;
            case DORF -> heads >= 18 && today.effect(Effect.WEG) >= 2;
            case GROSSES_DORF -> heads >= 26 && today.effect(Effect.SCHUTZ) >= Numbers.CITY_WALLS;
            case STADT -> false;
        };
    }

    /** Was für die nächste Stufe noch fehlt. Das darf auch entstehen, wenn der Ort sonst voll ist. */
    static Set<Craft> needed(Today today) {
        Set<Craft> crafts = switch (today.place.rank) {
            case WEILER -> EnumSet.of(Craft.LAGER, Craft.BACKHAUS, Craft.BRUNNEN);
            case DORF -> EnumSet.of(Craft.STUBE, Craft.MARKT);
            case GROSSES_DORF -> EnumSet.of(Craft.WAHRZEICHEN);
            case STADT -> EnumSet.noneOf(Craft.class);
        };
        crafts.removeIf(today::has);
        return crafts;
    }

    /** Hilft dieser Bau dabei, die nächste Stufe zu erreichen? */
    static boolean leadsUp(Today today, Work work) {
        return needed(today).contains(work.craft()) || today.place.rank == Rank.GROSSES_DORF
            && work.craft() == Craft.MAUER && work.stage(1).gives().effect(Effect.SCHUTZ) > 0 && today.effect(Effect.SCHUTZ) < Numbers.CITY_WALLS;
    }

    static int mostPeople(Today today) {
        Settlement place = today.place;
        return place.growth.people(place.rank, place.rank.people(place.id().equals(today.realm.state().chosen)));
    }
}
