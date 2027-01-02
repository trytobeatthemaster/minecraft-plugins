package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import java.util.List;
import org.bukkit.entity.Player;

/** Kann einem Bewohner die Worte vorsagen. Solange niemand vorsagt, antworten alle selbst. */
public interface Prompter {

    Prompter NONE = new Prompter() { };

    /**
     * Ein Spieler hat etwas zu diesem Bewohner gesagt. Sein Auftrag weiß da schon, dass er angesprochen wurde.
     *
     * @param text leer, wenn er ihn nur angesprochen hat
     * @param own  eigene Antwort des Bewohners, falls doch niemand etwas vorsagt
     * @return false: Er antwortet selbst, own wird nicht gerufen
     */
    default boolean heard(Player player, Performer resident, String text, Runnable own) {
        return false;
    }

    /** Ob ein gewöhnlicher Klick auf diesen Bewohner gerade ein Gespräch ist. */
    default boolean expects(Player player, String resident) {
        return false;
    }

    /** Bekommt dieser Bewohner gerade seine Worte vorgesagt? Dann führt er kein Alltagsgespräch. */
    default boolean plays(String resident) {
        return false;
    }

    /** Möchte dieser Spieler gerade nicht angesprochen werden? */
    default boolean resting(Player player) {
        return false;
    }

    /**
     * Was dieser Bewohner außer seinem Alltag noch weiß, höchstens zwei Sätze. Er könnte es dem Spieler weitersagen und sie
     * gehen an das Sprachmodell, also nie etwas, das geheim ist.
     */
    default List<String> knows(Player player, String resident) {
        return List.of();
    }

    /** Öffentliche Ortsnamen, die auch die Leitung kennen darf. */
    default List<String> places() {
        return List.of();
    }

    /** Weitere Orte nach Namen für Aufträge, null wenn unbekannt. */
    default Target place(String name) {
        return null;
    }
}
