package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.hausbau.Garden;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;

/**
 * Wo ein Bau wirklich hinkommt, wenn man das echte Gelände kennt.
 *
 * @param lot   Nummer im Stadtplan, 0 für einen Platz, den der Ort selbst gefunden hat
 * @param area  schon zurechtgerückt, mit Garten
 * @param door  erstes Feld vor der Tür
 * @param floor Höhe der Straße davor
 * @param why   leer, wenn es passt, sonst der Grund für den Aushang
 * @param garden so viel von area ist Garten
 */
record Fit(int lot, Area area, Side side, Point door, int floor, String why, Garden garden) {

    Fit {
        // Fehlt in Dateien von früher
        garden = garden == null ? Garden.NONE : garden;
    }

    Fit(int lot, Area area, Side side, Point door, int floor, String why) {
        this(lot, area, side, door, floor, why, Garden.NONE);
    }

    boolean works() {
        return why.isEmpty();
    }

    Fit refused(String why) {
        return new Fit(lot, area, side, door, floor, why, garden);
    }

    Fit onFloor(int floor) {
        return new Fit(lot, area, side, door, floor, why, garden);
    }
}
