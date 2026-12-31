package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.UUID;

/**
 * Ein Antrag auf der Tagesordnung.
 *
 * @param lack     welcher Mangel dahintersteht, null bei Kür und Vorschlägen
 * @param missing  welcher Baustoff beim Aushang fehlte, null wenn es nicht darum geht
 * @param target   Nummer des Gebäudes, das ausgebaut wird, 0 bei einem Neubau
 * @param stage    Stufe, die entsteht
 * @param speaker  wer den Antrag stellt
 * @param plot     erster Platz, null beim Ausbau
 * @param other    zweiter Platz, null wenn es keinen gibt
 * @param ordered  von der Spielleitung bestimmt, abgestimmt wird nur über den Platz
 * @param intent   Kennung aus dem Stadtentwurf, leer ohne
 */
record Motion(String work, Lack lack, Good missing, int target, int stage, int points, UUID speaker, Plot plot,
              Plot other, boolean ordered, String why, String intent) {

    boolean newBuilding() {
        return target == 0;
    }

    Motion swapped() {
        return other == null ? this
            : new Motion(work, lack, missing, target, stage, points, speaker, other, plot, ordered, why, intent);
    }

    boolean urgent() {
        return lack != null && lack.urgent();
    }
}
