package io.github.trytobeatthemaster.serverplugin.rauchen;

/** Warum eine Raucherpause vorbei ist. */
public enum End {
    FINISHED,
    /** Verletzt oder in Brand */
    HURT,
    /** Ein Spieler will etwas, meist handeln */
    CLICKED,
    /** Gegner in der Nähe oder Alarmglocke */
    DANGER,
    RAIN,
    /** Schlafenszeit */
    NIGHT,
    /** Der Platz war nicht zu erreichen */
    UNREACHED,
    /** Weggestoßen, verschwunden oder von anderer Stelle gebraucht */
    LOST,
    /** Von außen beendet, auch beim Neuladen */
    STOPPED
}
