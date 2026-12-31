package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import java.util.List;
import java.util.UUID;

/**
 * Ergebnis eines Ereignisses oder Auftrags, das im Gedächtnis bleiben soll. Proben und Abbrüche melden keins.
 *
 * @param run     Kennung des Laufs. Derselbe Lauf zählt nur einmal, auch nach einem Neustart
 * @param players alle, die wirklich mitgespielt haben
 * @param parts   beteiligte Bewohner
 */
public record Outcome(String run, List<Actor> players, List<Part> parts) {

    /**
     * @param note was dieser Bewohner davon behält, in Worten
     * @param bond Wirkung auf die Freundschaft zu jedem der Spieler, wird auf ± 20 begrenzt
     */
    public record Part(UUID resident, String note, int bond) {
    }
}
