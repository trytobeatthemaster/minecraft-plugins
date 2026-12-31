package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;

/** Einzige Tür für Anstöße von außen. Antwortet sofort mit dem, was schon da ist, und wartet nie. */
public interface Nudges {

    /** Ohne KI: Niemand stupst, alles gilt nach Regeln. */
    Nudges NONE = new Nudges() { };

    default void asked(Question question) {
    }

    /** Was seit dem letzten Dorftag ankam. */
    default List<Nudge> arrived() {
        return List.of();
    }

    default void judged(Nudge nudge, Verdict verdict) {
    }
}
