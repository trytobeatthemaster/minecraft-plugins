package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.UUID;

/**
 * Merkzeichen: das Gedächtnis des Orts.
 *
 * @param incident dieselbe Nummer wie in den Erinnerungen der Beteiligten
 * @param building Nummer des Gebäudes, 0 wenn keines
 * @param weight   wie sehr es bewegt hat, entscheidet über das Motto des Lichterfests
 */
record Trace(long incident, Kind kind, UUID one, UUID other, int building, int day, int weight) {

    /** Reihenfolge egal, Kennungen nie umbenennen. */
    enum Kind {
        PFUSCH, SCHIEF, DACH, KATZE, BRAND, KARAWANE, SPUREN, SCHNUPFEN, FEHDE, VERSOEHNT, HANDEL, GAST, FORTGANG, SUPPE, PREIS,
        FREMDE, NACHBAR, LEHRE, LOEFFEL, KAROTTEN, ZIEGE, RUTSCHE, WICHTEL, STRASSE, BAU, FEST, SCHULD
    }

    static final int LIMIT = 40;
}
