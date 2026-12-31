package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.UUID;

/**
 * Ein Grund mit Gewicht. Aus ihm werden Sätze, behauptet wird nie mehr, als hier steht.
 *
 * @param kind  Kennung der Vorlage
 * @param who   Person, um die es geht, sonst null
 * @param about Strich, Ware oder Eigenschaft in Worten, sonst leer
 */
public record Because(Kind kind, int weight, UUID who, String about) {

    public enum Kind {
        SELBST, ALLE, WESEN, GEGEN_WESEN, FREUND, FEIND, EIGENER, NACHBAR, WARE, HEIZHOLZ, SCHON_WIEDER, UEBERREDET, SPIELER, KUER,
        STILLSTAND, NEU_GEFASST
    }

    static Because of(Kind kind, int weight) {
        return new Because(kind, weight, null, "");
    }
}
