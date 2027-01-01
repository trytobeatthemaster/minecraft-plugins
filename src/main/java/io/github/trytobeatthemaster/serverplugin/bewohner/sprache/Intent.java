package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Worauf eine Antwort hinausläuft. Die Möglichkeiten stehen in gespraech.txt. */
public enum Intent {
    REDEN, BITTE, MITKOMMEN, HANDELN, NACHGEBEN, ABSCHIED, BESORGEN;

    /** So heißt sie fürs Sprachmodell. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Optional<Intent> find(String id) {
        return Arrays.stream(values()).filter(intent -> intent.id().equals(id)).findFirst();
    }
}
