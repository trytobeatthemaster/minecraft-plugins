package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import java.util.UUID;

/**
 * Etwas Bemerkenswertes ist passiert.
 *
 * @param player Beleg des Spielers, der es getan hat, null wenn kein Spieler
 * @param doer   Bewohner, der es getan hat, sonst null
 * @param whom   Bewohner, den es betrifft, null wenn keinen
 * @param note   kurze Notiz in Worten, darf leer sein
 */
public record Incident(Topic topic, Actor player, UUID doer, UUID whom, String note) {

    public Incident {
        if (topic.reason() != null && player == null) {
            throw new IllegalArgumentException(topic + " braucht einen Spieler mit Beleg");
        }
    }

    public static Incident by(Actor player, Topic topic, UUID whom) {
        return new Incident(topic, player, null, whom, "");
    }

    /** Ohne Spieler. */
    public static Incident of(Topic topic, UUID whom) {
        return new Incident(topic, null, null, whom, "");
    }
}
