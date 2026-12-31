package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Told;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Venture;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Was Bewohner sagen. Leer heißt schweigen, das ist immer erlaubt. Höchstens 60 Zeichen je Satz. */
public interface Voice {

    record Spoken(UUID who, String text) {
    }

    /**
     * Ein Treffen, bei dem geredet wird.
     *
     * @param news    was dabei wirklich weitererzählt wurde
     * @param venture was sie sich dabei vorgenommen haben, null wenn nichts
     */
    record Round(Deed deed, List<Mind> members, List<Told> news, Venture venture) {
    }

    /**
     * Antwort an einen Spieler, wenn sonst niemand für ihn spricht.
     *
     * @param text   was der Spieler gesagt hat, leer wenn er ihn nur angesprochen hat
     * @param errand ist gerade in einem Auftrag unterwegs, sollte ihn aber nicht verraten
     */
    Optional<String> reply(Mind who, UUID to, String text, boolean errand);

    /** Beiläufiger Satz während einer Handlung. */
    Optional<String> line(Mind who, Deed deed);

    /** Unterhaltung bei einem Treffen. */
    List<Spoken> exchange(Round round);
}
