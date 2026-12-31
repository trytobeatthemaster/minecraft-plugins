package io.github.trytobeatthemaster.serverplugin.rauchen;

/** Wann ein Spruch passt. Die Namen stehen so in sprueche.csv. */
public enum Occasion {
    ALLEIN,
    ZU_ZWEIT,
    /** Ein Spieler steht dabei oder raucht mit */
    SPIELER,
    /** Abbruch, weil es nass wird */
    REGEN,
    /** Abbruch zur Schlafenszeit */
    NACHT,
    /** Feierabend nach dem Bauen */
    BAU
}
