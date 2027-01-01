package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;

import java.util.Map;
import java.util.Optional;

/**
 * Zeichnet Baupläne für bestimmte Arten von Bauten, etwa Häuser, kleine Bauwerke oder Wege. Läuft im Hintergrund, kein Zugriff auf
 * die Welt. Gleicher Auftrag und gleiche Aufnahme ergeben immer denselben Plan.
 */
public interface Draftsman {

    /**
     * Ein ganzer Bau in dem Zustand, den er haben soll. Den Umbau vom alten in den neuen Zustand rechnet die Baustelle aus.
     *
     * @param stage 1 bis zur letzten Stufe im Katalog
     * @param ruin  verfallen, also dasselbe Haus mit Schäden
     * @param seed  bleibt über alle Stufen gleich
     * @param look  gewünschtes Aussehen aus dem Stadtentwurf, etwa "hafenhaus", leer wenn der Katalog entscheidet
     * @param den   mit Pokerraum, wo einer hineinpasst. Entschieden wird das einmal vor dem ersten Spatenstich
     */
    record Order(Town town, String work, int stage, boolean ruin, Parcel parcel, long seed, String look, boolean den) {

        public Order(Town town, String work, int stage, boolean ruin, Parcel parcel, long seed, String look) {
            this(town, work, stage, ruin, parcel, seed, look, false);
        }

        public Order(Town town, String work, int stage, boolean ruin, Parcel parcel, long seed) {
            this(town, work, stage, ruin, parcel, seed, "");
        }
    }

    /** Kennung aus dem Katalog. */
    boolean draws(String work);

    /**
     * @param before der Platz vor dem ersten Spatenstich, Mitte und Boden wie im Bauplatz
     * @return leer, wenn dort nichts Sinnvolles hinpasst
     */
    Optional<BuildPlan> draw(Order order, Backup before);

    /**
     * Was der Ort selbst schon dort liegen hat und jetzt ersetzt, etwa der ausgetretene Weg unter dem Pflaster. Koordinaten wie im Bauplan.
     * Ohne das hielte die Baustelle es für fremd und ließe es liegen.
     */
    default Map<Pos, String> replaces(Order order) {
        return Map.of();
    }
}
