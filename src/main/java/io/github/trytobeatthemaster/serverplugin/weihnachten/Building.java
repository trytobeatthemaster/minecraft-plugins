package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Random;
import java.util.Set;

/** Etwas, das in die Welt gesetzt werden kann: eine eingebaute oder eine gespeicherte Struktur. */
interface Building {

    /** Spalte in der Welt oder relativ zur Mitte. */
    record Column(int x, int z) {
    }

    String id();

    String title();

    int weight();

    /** Legt Zufall und Drehung fest. */
    Shape shape(Random random, int quarterTurns);

    /** Eine fertig gedrehte Struktur, Koordinaten relativ zur Mitte. */
    interface Shape {

        Set<Column> columns();

        /** Höchster Block über dem Boden. */
        int height();

        /** Setzt die Blöcke. y ist die Höhe des Bodens, der Platz ist schon geräumt. */
        void place(Area area, int x, int y, int z);
    }
}
