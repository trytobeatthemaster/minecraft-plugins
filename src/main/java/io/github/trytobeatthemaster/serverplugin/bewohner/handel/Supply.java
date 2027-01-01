package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import java.util.Locale;

/** Wie viel ein Dorf von etwas hat und was das mit dem Preis macht. */
public enum Supply {
    /** Unverkäuflich */
    LEER(0, 0), KNAPP(2, 125), GENUG(4, 100), REICHLICH(7, 85);

    private final int from;
    private final int percent;

    Supply(int from, int percent) {
        this.from = from;
        this.percent = percent;
    }

    public static Supply of(double loads) {
        Supply result = LEER;
        for (Supply supply : values()) {
            if (loads >= supply.from) {
                result = supply;
            }
        }
        return result;
    }

    /** Verkaufspreis in Prozent vom Grundpreis. */
    int percent() {
        return percent;
    }

    /** Nach dem Namen der Ware: "Holz knapp". */
    String word() {
        return this == LEER ? "fehlt" : name().toLowerCase(Locale.ROOT);
    }

    boolean lacking() {
        return this == LEER || this == KNAPP;
    }
}
