package io.github.trytobeatthemaster.serverplugin.hausbau;

/** Bauweise eines Stils in Zahlen. Anteile gehen von 0 bis 1. Was ein Stil nicht nennt, bleibt beim Üblichen. */
final class Habit {

    /** Giebel zur Straße statt Traufe. */
    double gableFront = 0.42;
    double halfHipped = 0.22;
    /** Oberes Geschoss ragt zur Straße vor. */
    double jetty = 0.6;
    /** Zeilenhäuser zeigen der Straße ihren Giebel. */
    double gableRow = 0.25;
    /** Breiter wird das Haupthaus quer zum First nicht. */
    int widest = 11;
    /** Geschosse des Haupthauses. */
    int most = 2;
    /** Nur Wohlhabende bauen so hoch, die anderen ein Geschoss niedriger. */
    boolean graded = false;
    /** Geschosse eines Lagers. */
    int stores = 3;
    /** Geduckte Hütten: ein Geschoss unter dem Dach, einen Turm hat nur das Turmhaus. */
    boolean low = false;
    /** Baut Wand an Wand. Sonst stehen die Häuser einzeln, auch an einer Straße. */
    boolean rows = true;
    /** Beginnt schon mit zwei Geschossen. */
    double tall = 0;
    /** Das Haus steht auf Pfählen, so hoch über dem Boden. 0: gar nicht. */
    int stilts = 0;
    /** Offene Laube vor der ganzen Straßenseite. */
    double veranda = 0.08;
    /** Vordach mit Pfosten vor der Haustür. */
    double porch = 0.35;
    /** Vordach mit Giebel statt Pultdach. */
    double porchGable = 0.45;
    /** Balkon im ersten Obergeschoss. */
    double balcony = 0.12;
    /** Der Balkon läuft als Galerie über die ganze Wand. */
    boolean gallery = false;
    /** Haustür in einem Rahmen aus schweren Balken, wie ein Stolleneingang. */
    boolean frame = false;
    /** Gestell mit Fisch zum Trocknen im Hof. */
    double racks = 0;
    /** Schlote sitzen schief. */
    boolean crooked = false;
    /** Höhen des Turmdachs über dem Rand, vom Überstand bis zur Mitte. Mehrere zur Auswahl. */
    int[][] helms = {{0, 2, 5, 7}, {0, 1, 3, 4}, {0, 2, 4, 8}};
    /** Wie viel vom Dach unter Schnee und Moos liegt. */
    double snow = 0;
    double moss = 0;
    /** Pflanzen vor dem Haus. */
    String bush = "spruce_leaves[persistent=true]";
    /** Kübel unter den Fenstern. */
    double boxes = 0;
}
