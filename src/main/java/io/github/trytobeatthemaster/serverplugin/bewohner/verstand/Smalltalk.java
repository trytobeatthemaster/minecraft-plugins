package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Plaudern und Mittagsrunden eines Tages, ohne dass jemand laufen muss. So bleiben sich auch Leute vertraut, denen gerade niemand
 * zusehen kann. Wie oft, ist an der ausführlichen Simulation der Bewohner abgelesen.
 */
public final class Smalltalk {

    private static final double TALKS = 0.8;
    private static final double LUNCHES = 0.12;
    /** Wer sich nicht mag, plaudert nicht */
    private static final double GRUDGE = -15;
    private static final Deed TALK = Deeds.find("plaudern").orElseThrow();
    private static final Deed LUNCH = Deeds.find("mittagsrunde").orElseThrow();

    private Smalltalk() {
    }

    /** @param people alle im Ort, höchstens einmal am Tag */
    public static void day(List<Mind> people, int day, Chronicle chronicle) {
        if (people.size() < 3) {
            return;
        }
        // Wer geladen war, hat heute schon wirklich geredet
        List<Mind> quiet = people.stream().filter(mind -> !mind.bonds().metResident(mind.today())).toList();
        for (Mind mind : quiet) {
            if (Dice.roll(mind.id(), "plausch", day) < TALKS) {
                talk(mind, people, 1, TALK, day, chronicle);
            }
            if (Dice.roll(mind.id(), "mittag", day) < LUNCHES) {
                talk(mind, people, 3, LUNCH, day, chronicle);
            }
        }
    }

    private static void talk(Mind mind, List<Mind> people, int guests, Deed deed, int day, Chronicle chronicle) {
        Set<Mind> members = new LinkedHashSet<>(List.of(mind));
        for (int i = 0; i < 3 * guests && members.size() <= guests; i++) {
            Mind other = people.get((int) (Dice.roll(mind.id(), deed.id() + i, day) * people.size()));
            if (mind.bonds().value(other.id()) > GRUDGE) {
                members.add(other);
            }
        }
        if (members.size() > 1) {
            chronicle.together(deed, List.copyOf(members));
        }
    }
}
