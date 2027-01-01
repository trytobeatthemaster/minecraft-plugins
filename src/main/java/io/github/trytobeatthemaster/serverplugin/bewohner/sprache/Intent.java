package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Worauf eine Antwort hinausläuft. Bestimmt nur, welcher Knopf danach vorn steht. Was sie bedeuten, steht in gespraech.txt. */
public enum Intent {
    REDEN, BITTE, MITKOMMEN, HANDELN, NACHGEBEN, ABSCHIED;

    /** So heißt sie fürs Sprachmodell. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Optional<Intent> find(String id) {
        return Arrays.stream(values()).filter(intent -> intent.id().equals(id)).findFirst();
    }
}
