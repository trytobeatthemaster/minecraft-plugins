package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.hausbau.Street;
import java.util.List;
import java.util.Set;

/**
 * Was ein Zeichner liefert.
 *
 * @param furnishing leer bei einer Ruine
 * @param front      so sehen es die Nachbarn, null wenn es kein Haus ist
 * @param den        Pokerraum, null ohne
 * @param garden     Spalten mit y = 0, in denen die Bewohner selbst wirtschaften
 */
record Drawn(Drawing drawing, Furnishing furnishing, Street.Front front, Den den, Set<Pos> garden) {

    Drawn(Drawing drawing, Furnishing furnishing, Street.Front front) {
        this(drawing, furnishing, front, null, Set.of());
    }

    Drawn drawing(Drawing other) {
        return new Drawn(other, furnishing, front, den, garden);
    }

    Deed.State state(Look look) {
        return new Deed.State(look, furnishing, front, den, List.copyOf(garden));
    }
}
