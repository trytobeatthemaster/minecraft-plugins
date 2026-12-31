package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Street;

/**
 * Was ein Zeichner liefert.
 *
 * @param furnishing leer bei einer Ruine
 * @param front      so sehen es die Nachbarn, null wenn es kein Haus ist
 */
record Drawn(Drawing drawing, Furnishing furnishing, Street.Front front) {
}
