package io.github.trytobeatthemaster.serverplugin.gebiet;

import java.util.Locale;

/** Zustand eines Gebiets. */
enum Access {

    /** Alles normal. */
    OPEN("offen"),
    /** Durchreisen und ansehen, aber nichts verändern: Das Kartenstück wird vielleicht noch ausgetauscht. */
    LOCKED("gesperrt"),
    /** Niemand hinein. */
    SITE("baustelle");

    final String key;

    Access(String key) {
        this.key = key;
    }

    static Access of(String key) {
        for (Access access : values()) {
            if (access.key.equals(key.toLowerCase(Locale.ROOT))) {
                return access;
            }
        }
        throw new IllegalArgumentException("Unbekannter Zustand " + key + ", möglich sind offen, gesperrt, baustelle");
    }
}
