package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;

import java.util.Optional;

/** Gelände und Bauplätze der Orte. Nur im Haupt-Thread, lädt nie Chunks. */
public interface Grounds {

    /** Gelände für die Rechnung, eine Momentaufnahme. */
    Terrain terrain(Town town);

    /**
     * Der Platz für einen Bau, auch für ein Stück Weg oder eine Reihe Laternen. Beim ersten Mal wird er ausgesucht und gemerkt.
     *
     * @return leer, solange es dort nicht geht, etwa weil inzwischen ein Spieler dort wohnt. Dann ruht der Bau
     */
    Optional<Parcel> parcel(Town town, Goal goal);
}
