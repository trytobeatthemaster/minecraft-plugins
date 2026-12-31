package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Locale;

/** Wie gut man jemanden kennt. */
public enum Standing {
    VERFEINDET(-100), MISSTRAUISCH(-40), FREMD(-10), BEKANNT(15), BEFREUNDET(40), ENG_BEFREUNDET(70);

    private final int from;

    Standing(int from) {
        this.from = from;
    }

    public int from() {
        return from;
    }

    public static Standing of(double bond) {
        Standing result = VERFEINDET;
        for (Standing standing : values()) {
            if (bond >= standing.from) {
                result = standing;
            }
        }
        return result;
    }

    public boolean atLeast(Standing other) {
        return compareTo(other) >= 0;
    }

    public String title() {
        return name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
