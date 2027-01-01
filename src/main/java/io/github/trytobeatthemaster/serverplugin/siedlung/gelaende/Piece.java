package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import java.util.List;
import java.util.function.Predicate;

/**
 * Ein Stück Weg, das an einem Tag entsteht. Einmal vergeben ändert es sich nicht mehr, sonst stünden später Stufen im Weg.
 *
 * @param number Nummer der Baustelle, 0 solange es nur geplant ist
 * @param line   Kennung der Straße
 * @param middle Mittellinie, von vorn nach hinten
 * @param cells  alle Felder. Kein Feld gehört zu zwei Stücken
 */
record Piece(int number, String line, int width, int phase, List<Tile> middle, List<Tile> cells) {

    /** So lang ist ein Stück höchstens */
    static final int LONGEST = 24;

    /** Ein Feld in echten Koordinaten, y ist der Block, auf dem man geht. */
    record Tile(int x, int y, int z) {
    }

    Piece {
        middle = List.copyOf(middle);
        cells = List.copyOf(cells);
    }

    Piece numbered(int number) {
        return new Piece(number, line, width, phase, middle, cells);
    }

    /** Dasselbe Stück ohne die Felder, auf denen schon etwas steht. */
    Piece without(Predicate<Tile> standing) {
        return new Piece(number, line, width, phase, middle, cells.stream().filter(standing.negate()).toList());
    }

    boolean isApproach() {
        return line.startsWith(Line.APPROACH);
    }

    boolean isForecourt() {
        return line.startsWith(Line.FORECOURT);
    }
}
