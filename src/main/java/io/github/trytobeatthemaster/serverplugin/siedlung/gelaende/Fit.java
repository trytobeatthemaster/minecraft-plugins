package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;

/**
 * Wo ein Bau wirklich hinkommt, wenn man das echte Gelände kennt.
 *
 * @param lot   Nummer im Stadtplan, 0 für einen Platz, den der Ort selbst gefunden hat
 * @param area  schon zurechtgerückt
 * @param door  erstes Feld vor der Tür
 * @param floor Höhe der Straße davor
 * @param why   leer, wenn es passt, sonst der Grund für den Aushang
 */
record Fit(int lot, Area area, Side side, Point door, int floor, String why) {

    boolean works() {
        return why.isEmpty();
    }

    Fit refused(String why) {
        return new Fit(lot, area, side, door, floor, why);
    }

    Fit onFloor(int floor) {
        return new Fit(lot, area, side, door, floor, why);
    }
}
