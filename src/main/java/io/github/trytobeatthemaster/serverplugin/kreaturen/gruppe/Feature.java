package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

/** Baustein, der während einer Phase zusätzlich läuft. Steht er auch in der nächsten, läuft er einfach weiter. */
public enum Feature {
    /** Glockentöne rufen das Dorf zusammen */
    CHIMES,
    /** Laternen steigen auf und lassen sich anklicken */
    LANTERNS,
    /** Musik, zu der Spieler mitspringen */
    MUSIC,
    /** Geworfene Gegenstände werden getauscht */
    SWAP,
    FIREWORKS,
    /** Ein Brief an der Glocke, Läuten nimmt die Herausforderung an */
    LETTER,
    /** Deko an der Glocke, die sich stehlen lässt */
    DECORATION,
    /** Geschenke an der Glocke, die sich stehlen lassen */
    TREASURE,
    /** Horn aus der Richtung, aus der die Bande kommt */
    HORN,
    /** Dorfbewohner werfen den Spielern Brot zu */
    BREAD
}
