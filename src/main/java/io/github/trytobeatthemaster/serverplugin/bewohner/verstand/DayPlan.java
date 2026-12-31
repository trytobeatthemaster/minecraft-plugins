package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Was er sich für heute vorgenommen hat: je Tagesabschnitt eine Handlung, dazu höchstens ein eigener Wunsch.
 *
 * @param day   Tag nach dem Kalender der Welt
 * @param deeds Kennungen
 * @param wish  Kennung oder null
 */
public record DayPlan(int day, Map<Section, String> deeds, String wish, Section wishAt) {

    static final DayPlan NONE = new DayPlan(-1, Map.of(), null, null);

    /** Nach dem Wesen, mit etwas Zufall, damit nicht jeder Tag gleich ist. */
    static DayPlan make(Mind mind, int day) {
        Map<Section, String> deeds = new EnumMap<>(Section.class);
        Set<Deed> used = new HashSet<>();
        for (Section section : Section.values()) {
            Deed best = null;
            double bestValue = 0;
            for (Deed deed : Deeds.ALL) {
                if (!deed.plannable(mind) || !deed.fits(section) || used.contains(deed)) {
                    continue;
                }
                double value = 20 + deed.appeal(mind.traits()) + 25 * Dice.roll(mind.id(), section + deed.id(), day);
                if (value > bestValue) {
                    best = deed;
                    bestValue = value;
                }
            }
            if (best != null) {
                deeds.put(section, best.id());
                used.add(best);
            }
        }
        return new DayPlan(day, deeds, null, null);
    }

    /** Ein Wunsch von außen, zum Beispiel aus einem Auftrag. Er gibt nur einen kleinen Schubs. */
    DayPlan withWish(String deed, Section section) {
        return new DayPlan(day, deeds, deed, section);
    }

    /** Kennung der Handlung, null wenn nichts geplant ist. */
    public String at(Section section) {
        return deeds == null ? null : deeds.get(section);
    }

    boolean wishes(String deed, Section section) {
        return deed.equals(wish) && section == wishAt;
    }
}
