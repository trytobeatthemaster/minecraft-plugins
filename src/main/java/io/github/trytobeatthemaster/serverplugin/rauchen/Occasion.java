package io.github.trytobeatthemaster.serverplugin.rauchen;

/** Wann ein Spruch passt. Die Namen stehen so in sprueche.csv. */
public enum Occasion {
    ALLEIN,
    ZU_ZWEIT,
    /** Wortwechsel vor dem Anzünden: Der erste fragt nach Feuer, der andere gibt es ihm */
    FEUER,
    /** Ein Spieler steht dabei oder raucht mit */
    SPIELER,
    /** Abbruch, weil es nass wird */
    REGEN,
    /** Abbruch zur Schlafenszeit */
    NACHT,
    /** Feierabend nach dem Bauen */
    BAU;

    boolean needsTwo() {
        return this == ZU_ZWEIT || this == FEUER;
    }
}
