package io.github.trytobeatthemaster.serverplugin.koennen;

import java.util.Locale;

public enum Field {
    BERGBAU(6), HOLZ(8), FELD(7), ANGELN(30), BAUEN(6), REISEN(4), KAMPF(10), HANDWERK(15), LEUTE(18);

    /** Wie lange eine Tat als Zeichen für Beschäftigung gilt. */
    final int seconds;

    Field(int seconds) {
        this.seconds = seconds;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
