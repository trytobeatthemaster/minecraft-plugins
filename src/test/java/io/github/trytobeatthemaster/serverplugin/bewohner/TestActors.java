package io.github.trytobeatthemaster.serverplugin.bewohner;

import java.util.UUID;

/** Stellt Belege für Tests aus, im Plugin kann das nur RealPlay. */
public final class TestActors {

    private TestActors() {
    }

    public static Actor named(String name) {
        return new Actor(UUID.nameUUIDFromBytes(name.getBytes()), name);
    }
}
