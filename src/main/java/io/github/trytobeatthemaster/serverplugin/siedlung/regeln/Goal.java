package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Wie ein Bau in der Welt aussehen soll. Nur die Rechnung ändert das, die Welt zieht nach.
 *
 * @param number bleibt gleich, vom ersten Pflock bis zum letzten Ausbau
 * @param lot    Bauplatz im Stadtplan, 0 ohne
 * @param x      von der Glocke aus. 0/0 ohne Bauplatz heißt: kein fester Ort, etwa Wege und Laternen
 * @param stage  Stufe, die steht, 0 wenn noch nichts steht
 * @param ruin   das Stehende ist verfallen
 * @param next   Stufe, an der gebaut wird, 0 wenn nichts zu tun ist. Gleich stage heißt herrichten
 * @param share  so viel davon ist fertig, 0 bis 1. Bei 0 wird noch Material gesammelt
 */
public record Goal(int number, String work, int lot, int x, int z, int stage, boolean ruin, int next, double share) {

    public Goal {
        if (stage < 0 || next < 0 || !(share >= 0 && share <= 1) || next == 0 && stage == 0) {
            throw new IllegalArgumentException("Kein sinnvolles Ziel für Bau " + number);
        }
    }

    public boolean underway() {
        return next > 0;
    }

    public Goal toward(int next, double share) {
        return new Goal(number, work, lot, x, z, stage, ruin, next, share);
    }
}
