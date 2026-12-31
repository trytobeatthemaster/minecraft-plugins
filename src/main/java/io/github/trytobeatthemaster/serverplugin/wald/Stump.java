package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.List;

/**
 * Hier stand ein gewachsener Baum. Zeiten zählen in Ticks der Hauptwelt.
 *
 * @param at     unterster Block des Stamms, beim dicken Stamm die Ecke mit dem kleinsten x und z. Darunter ist Boden
 * @param square hier gehören vier Setzlinge hin
 * @param remains Holz am Fuß, das der Förster räumen darf, falls es noch steht
 * @param felled zuletzt daran geschlagen
 * @param retry  vorher sieht niemand nach
 * @param tries  so oft kam der Förster nicht hin
 */
record Stump(Pos at, Wood wood, boolean square, List<Pos> remains, long felled, long retry, int tries) {

    Stump at(long now) {
        return new Stump(at, wood, square, remains, now, retry, tries);
    }

    Stump later(long time) {
        return new Stump(at, wood, square, remains, felled, time, tries);
    }

    Stump missed(long time) {
        return new Stump(at, wood, square, remains, felled, time, tries + 1);
    }

    double distance(double x, double z) {
        return Math.hypot(at.x() + 0.5 - x, at.z() + 0.5 - z);
    }

    /** Derselbe Fuß, auch wenn er noch einmal gefunden wurde. */
    boolean isSame(Pos foot) {
        return Math.abs(at.x() - foot.x()) <= 2 && Math.abs(at.z() - foot.z()) <= 2 && Math.abs(at.y() - foot.y()) <= 6;
    }
}
