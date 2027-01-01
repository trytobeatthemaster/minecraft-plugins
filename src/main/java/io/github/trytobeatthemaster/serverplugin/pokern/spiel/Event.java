package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import java.util.List;
import java.util.Map;

/** Ein Schritt einer Hand, so wie man ihn am Tisch sieht. */
public sealed interface Event {

    /** Jeder hat zwei Karten bekommen. */
    record Dealt() implements Event {
    }

    /** Zwei mussten schon etwas in den Topf legen, bevor sie ihre Karten kennen. */
    record Blinds(int small, int big) implements Event {
    }

    /** @param paid so viel kam dabei in den Topf, 0 beim Schieben und beim Passen */
    record Moved(int seat, Move move, int paid, boolean allIn) implements Event {
    }

    /** Neue Karten für alle. */
    record Board(List<Card> cards) implements Event {
    }

    /** Einer deckt auf. */
    record Shown(int seat, Rank rank) implements Event {
    }

    /**
     * Der Topf ist verteilt, die Hand vorbei.
     *
     * @param gains Platz und was er bekommt, auch zu viel Gesetztes, das zurückgeht
     * @param best  womit der Haupttopf gewonnen wurde, null wenn alle anderen gepasst haben
     */
    record Won(Map<Integer, Integer> gains, Rank best) implements Event {
    }

    /** Diese Karte gab es zweimal. Die Hand gilt nicht, jeder hat seinen Einsatz zurück. */
    record Cheated(int seat, Card card) implements Event {
    }
}
