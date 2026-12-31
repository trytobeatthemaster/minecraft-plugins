package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;

/**
 * Bauplatz aus dem Stadtplan, gemessen von der Glocke aus.
 *
 * @param x      Mitte
 * @param z      Mitte
 * @param width  von Westen nach Osten
 * @param depth  von Norden nach Süden
 * @param spot   Lage
 * @param near   Straße, Platz und Geländeteil, so wie der Entwurf sie nennt
 * @param intent Vorhaben, für das er gedacht ist, leer für eigene Einfälle des Orts
 * @param kept   bleibt für Späteres frei, ein gewöhnliches Haus kommt hier nie hin
 */
public record Lot(int id, int x, int z, int width, int depth, Spot spot, List<String> near, String intent, boolean kept) {

    public Lot {
        near = List.copyOf(near);
    }

    /** So weit reicht er von der Glocke weg. */
    int reach() {
        return Math.max(Math.abs(x) + width / 2, Math.abs(z) + depth / 2) + 1;
    }

    boolean meets(int x, int z, int width, int depth) {
        return Math.abs(this.x - x) < (this.width + width) / 2.0 && Math.abs(this.z - z) < (this.depth + depth) / 2.0;
    }

    boolean meets(Lot other) {
        return meets(other.x, other.z, other.width, other.depth);
    }
}
