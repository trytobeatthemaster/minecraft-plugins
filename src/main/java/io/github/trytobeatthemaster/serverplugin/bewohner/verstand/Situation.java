package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Was ein Bewohner in diesem Moment wahrnimmt. Eine Momentaufnahme, gebaut vor jeder Entscheidung.
 *
 * @param now          Server-Ticks, für Abstände und Pausen
 * @param villageTime  Dorfzeit, für Erinnerungen und Fristen
 * @param time         Tageszeit von 0 bis 23999
 * @param worldDay     Tag nach dem Kalender der Welt, für den Tagesplan
 * @param weatherSince Ticks seit dem letzten Wetterwechsel
 * @param employed     hat Beruf und Arbeitsplatz
 * @param atWork       steht am Arbeitsplatz
 * @param soldOut      muss in der Arbeitszeit samt Mittag auffüllen und wird deshalb nicht gestört
 * @param playerNear   jemand könnte zusehen
 */
public record Situation(long now, long villageTime, int time, int worldDay, Point here, boolean precipitation, boolean cold,
                        boolean storm, long weatherSince, boolean openSky, boolean employed, boolean atWork, boolean soldOut,
                        boolean playerNear, Map<Where, Point> spots, List<Neighbor> neighbors) {

    /**
     * Anderer Bewohner in der Nähe.
     *
     * @param free   würde sich auf eine Verabredung einlassen
     * @param poorly verletzt oder bedrückt
     */
    public record Neighbor(UUID id, boolean adult, boolean free, boolean poorly, Point at, double distance) {
    }

    public Section section() {
        return Section.at(time);
    }

    /** Arbeitszeit gehört Vanilla, damit Angebote aufgefüllt werden. */
    public boolean working() {
        return employed && Section.workTime(time);
    }

    public boolean snowing() {
        return precipitation && cold;
    }
}
