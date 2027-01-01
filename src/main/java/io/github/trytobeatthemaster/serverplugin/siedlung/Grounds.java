package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;

import java.util.List;
import java.util.Optional;

/** Gelände und Bauplätze der Orte. Nur im Haupt-Thread, lädt nie Chunks. */
public interface Grounds {

    /** Frei für Waldarbeit oder Grube, in Weltkoordinaten. Abstand auch zu künftigen Bauten und Wegen. */
    boolean free(Town town, int x, int z, int margin);

    /** Schonung und Grube des Orts. Solange sie bestehen, sucht er dort keinen Bauplatz. */
    void keep(Town town, List<Area> sites);

    /** Gelände für die Rechnung, eine Momentaufnahme. */
    Terrain terrain(Town town);

    /**
     * Der Platz für einen Bau, auch für ein Stück Weg oder eine Reihe Laternen. Beim ersten Mal wird er ausgesucht und gemerkt.
     *
     * @return leer, solange es dort nicht geht, etwa weil inzwischen ein Spieler dort wohnt. Dann ruht der Bau
     */
    Optional<Parcel> parcel(Town town, Goal goal);

    /**
     * Hat auf diesem vergebenen Platz inzwischen ein Spieler gebaut, oder wohnt er gleich nebenan? Nur vor dem ersten Spatenstich fragen.
     * Was der Ort einmal angefangen hat, baut er fertig und lässt Fremdes dabei stehen.
     */
    boolean isTaken(Town town, int building);

    /** Auf diesem Platz geht es doch nicht. Er ist wieder frei, kommt aber bis zum Neustart nicht noch einmal in Frage. */
    void giveUp(Town town, int building);
}
