package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.UUID;

/** Streit mit Namen. Er vergeht von selbst, schneller durch Entschuldigung, Fest oder Vermittlung. */
record Feud(UUID one, UUID other, String name, int since) {

    boolean has(UUID id) {
        return one.equals(id) || other.equals(id);
    }

    boolean between(UUID a, UUID b) {
        return has(a) && has(b);
    }
}
