package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;

/** Lichterfest, einmal im Dorfjahr. Das Motto kommt aus dem, was den Ort am meisten bewegt hat. */
final class Feast {

    private static final int FOOD = 6;
    private static final int SOOTHES = 10;
    private static final int BECOMES_CUSTOM = 3;
    private static final int MOST_CUSTOMS = 3;

    /** Was schon einmal gefeiert wurde, feiert man eher wieder. So werden Bräuche daraus */
    private static final int FAMILIAR = 8;

    private Feast() {
    }

    private static String motto(Trace trace) {
        return trace.kind().name().toLowerCase(Locale.ROOT);
    }

    /** true am Festtag, dann ruht der Bau. */
    static boolean run(Today today) {
        Settlement place = today.place;
        boolean due = today.day - place.lastFeast >= Season.YEAR - 9 && Math.floorMod(today.day, Season.YEAR) >= place.feastDay
            && Season.at(today.day) == Season.LICHTER;
        if (!due || !today.open || place.foodDays() < 2 || today.adults().isEmpty()) {
            return false;
        }
        place.lastFeast = today.day;
        Trace trace = place.traces.stream().filter(known -> today.day - known.day() <= Season.YEAR && known.weight() >= 20)
            .max(Comparator.comparingInt((Trace known) -> known.weight()
                + FAMILIAR * place.mottos.getOrDefault(motto(known), 0)).thenComparingInt(Trace::day)).orElse(null);
        String motto = trace == null ? "ruhe" : motto(trace);
        today.take(Good.NAHRUNG, FOOD, "Lichterfest");
        today.take(Good.KEKSE, place.heads(), "Lichterfest");
        for (UUID id : today.everyone()) {
            today.folk.felt(id, Need.SPASS, 40);
            today.folk.felt(id, Need.GESELLSCHAFT, 40);
        }
        Quarrels.sooth(today, SOOTHES);
        int times = place.mottos.merge(motto, 1, Integer::sum);
        today.narrator.about(trace == null ? null : trace.one(), trace == null ? null : trace.other());
        if (times >= BECOMES_CUSTOM && place.customs.size() < MOST_CUSTOMS && !place.customs.contains(motto)) {
            place.customs.add(motto);
            today.narrator.write(true, "brauch." + motto, "brauch");
        } else {
            today.narrator.write(true, "fest." + motto, "fest");
        }
        today.mark(Trace.Kind.FEST, Folk.Moment.FEST, null, null, 0, "Lichterfest");
        place.traces.removeLast();
        today.changes.add(new Change.Feasted(place.id(), motto));
        return true;
    }
}
