package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Was Planer, Rat und Entwurf über eine Gebäudeart wissen müssen. Eine neue Art bringt es selbst mit, dann muss niemand sonst
 * sie kennen.
 *
 * @param purpose wozu sie da ist, ein kurzer Satz
 * @param spot    wo sie hingehört
 * @param look    Zweck für den Hausgenerator, "katalog" für einen Bau mit eigener Anleitung. Den Stil gibt der Ort
 */
public record Portrait(String purpose, Spot spot, String look) {

    static final String OWN = "katalog";

    static Portrait of(Craft craft) {
        return switch (craft) {
            case HAUS -> new Portrait("Betten für Familien.", Spot.ZEILE, "wohnhaus");
            case FELDHOF -> new Portrait("Nahrung vom Acker.", Spot.RAND, OWN);
            case STEG -> new Portrait("Nahrung aus dem Wasser, Platz für Boote.", Spot.WASSERKANTE, OWN);
            case SCHAEFEREI -> new Portrait("Wolle und etwas Nahrung.", Spot.RAND, OWN);
            case HOLZPLATZ -> new Portrait("Holz schlagen, stapeln und nachpflanzen.", Spot.RAND, OWN);
            case STEINBRUCH -> new Portrait("Stein brechen.", Spot.RAND, OWN);
            case STOLLEN -> new Portrait("Metall abbauen.", Spot.RAND, OWN);
            case BACKHAUS -> new Portrait("Brot und Kekse.", Spot.PLATZFRONT, "baeckerei");
            case SCHMIEDE -> new Portrait("Werkzeug. Funken, also nicht neben Betten.", Spot.RAND, "schmiede");
            case LAGER -> new Portrait("Platz für Vorrat.", Spot.WASSERKANTE, "lager");
            case MARKT -> new Portrait("Buden und Handel mit anderen Orten.", Spot.PLATZFRONT, OWN);
            case STUBE -> new Portrait("Treffpunkt, hebt die Laune.", Spot.PLATZFRONT, "gasthaus");
            case BRUNNEN -> new Portrait("Wasser, auch zum Löschen.", Spot.PLATZFRONT, OWN);
            case LATERNEN -> new Portrait("Licht auf dem Heimweg.", Spot.ZEILE, OWN);
            case WEG -> new Portrait("Ein fester Weg.", Spot.ZEILE, OWN);
            case WACHTURM -> new Portrait("Warnt früh.", Spot.HOEHE, "turmhaus");
            case MAUER -> new Portrait("Schutz für den Ort.", Spot.RAND, OWN);
            case SCHMUCK -> new Portrait("Macht den Ort schöner.", Spot.PLATZFRONT, OWN);
            case BESONDERES -> new Portrait("Etwas, das nicht jeder Ort hat.", Spot.PLATZFRONT, OWN);
            case WAHRZEICHEN -> new Portrait("Daran erkennt man den Ort.", Spot.RAND, OWN);
            case HAFENANLAGE -> new Portrait("Damit Schiffe anlegen und laden können.", Spot.ANLAGE, OWN);
            case GEWERBE -> new Portrait("Arbeit und eine Kammer darüber.", Spot.LOCKER, "werkstatt");
        };
    }
}
