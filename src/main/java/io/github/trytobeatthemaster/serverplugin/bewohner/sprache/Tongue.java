package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/** Freie Antworten im Gespräch. Das Antwortbuch bleibt für alles der Rückfall. Nur im Haupt-Thread. */
public interface Tongue {

    /** Alle antworten aus dem Buch. */
    Tongue NONE = (who, player, talk, then, book) -> false;

    /**
     * Überlegt sich eine Antwort. Genau eines von beiden folgt später im Haupt-Thread.
     *
     * @param then die Antwort
     * @param book es wird nichts, jetzt antwortet das Buch
     * @return false: Er versucht es gar nicht, sofort das Buch nehmen
     */
    boolean answer(Resident who, Player player, Talk talk, Consumer<Said> then, Runnable book);
}
