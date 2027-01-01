package io.github.trytobeatthemaster.serverplugin.gebiet;

/**
 * Ein Gebiet der Karte. initial gilt, bis ein Admin etwas anderes einstellt. opening ist der Satz beim Öffnen,
 * hint der Hinweis beim Bauen, beide dürfen leer sein.
 */
record Region(String id, String name, int stage, Access initial, String opening, String hint) {
}
