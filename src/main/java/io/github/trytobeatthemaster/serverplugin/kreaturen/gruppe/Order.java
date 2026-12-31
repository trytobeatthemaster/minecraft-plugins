package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

/** Was eine Rolle während einer Phase tut. */
public enum Order {
    /** Eigenes Verhalten der Figur */
    FREE,
    /** Im Kreis um die Mitte stehen und zu ihr schauen */
    GATHER,
    /** Im Kreis um die Mitte tanzen */
    DANCE,
    /** Um die Mitte herum mit Schneebällen spielen */
    PLAY,
    /** Am Rand stehen und zuschauen */
    WATCH,
    /** Etwas zur Mitte bringen und wieder gehen */
    DELIVER,
    /** Spieler angreifen, aufeinander abgestimmt */
    FIGHT,
    /** Beute an der Mitte holen und damit fliehen */
    STEAL,
    /** Zwischen Mitte und Gegnern stehen */
    DEFEND,
    /** Nach Hause laufen und dort bleiben */
    HIDE,
    /** Jubeln */
    CHEER,
    /** Von der Mitte weglaufen und verschwinden */
    LEAVE
}
