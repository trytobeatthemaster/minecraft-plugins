package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.UUID;
import java.util.function.Consumer;

/** Eine Figur, die Aufträge annimmt. Eigenes Leben, Wesen und Gedächtnis behält sie dabei. */
public interface Performer {

    Sheet sheet();

    /** Für Besetzung und Lage reichen die öffentlichen Angaben ohne Erinnerungen. */
    default Sheet brief() {
        return sheet();
    }

    /**
     * Sagt sofort etwas, ohne einen laufenden Auftrag zu unterbrechen.
     *
     * @param to   null: alle in der Nähe
     * @param rank bestimmt Farbe und Zeichen der Sprechblase
     * @return null, wenn es zu hören war
     */
    Refusal say(String text, Target.Being to, Rank rank);

    /** Sagt etwas nur zum Ausprobieren, für alle als Probe zu erkennen. */
    default Refusal rehearse(String text) {
        return say(text, null, Rank.EVENT);
    }

    /** Wie accept, aber nur prüfen. Der bisherige Auftrag läuft weiter. */
    Refusal check(Assignment assignment);

    /**
     * @param crew    die Gruppe, sonst ein neues {@link Crew}
     * @param reports jede Rückmeldung, die letzte genau einmal
     * @return null, wenn sie annimmt
     */
    Refusal accept(Assignment assignment, Crew crew, Consumer<Report> reports);

    /**
     * Ein Spieler hat sie angesprochen. Schritte wie "warte | bis angesprochen" gehen dann weiter, und bis zum Ende des
     * Auftrags ist er mit "spieler" gemeint.
     */
    default void addressed(UUID player) {
    }

    /** Tut nichts, wenn der Auftrag nicht mehr läuft. */
    void cancel(String assignment, Reason reason);
}
