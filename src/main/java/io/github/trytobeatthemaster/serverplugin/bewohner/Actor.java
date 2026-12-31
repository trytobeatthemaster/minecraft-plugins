package io.github.trytobeatthemaster.serverplugin.bewohner;

import java.util.UUID;

/**
 * Beleg, dass ein Spieler gerade wirklich spielt und nicht nur ausprobiert. Ohne ihn ändert sich nichts an Gedächtnis,
 * Freundschaft, Bitten oder Belohnungen. Nur {@link RealPlay} stellt ihn aus, er gilt für den Moment und wird nie
 * aufbewahrt.
 */
public final class Actor {

    private final UUID id;
    private final String name;

    Actor(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }
}
