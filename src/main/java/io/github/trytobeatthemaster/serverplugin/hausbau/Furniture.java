package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.ArrayList;
import java.util.List;

/**
 * Ein Möbel oder eine kleine Gruppe als Text. Reihen trennt " | ", die erste steht an der Wand, jede weitere einen Block
 * davor. Plätze trennt ein Leerzeichen, übereinander liegende Blöcke ein Schrägstrich, "_" ist Luft darin.
 * <p>
 * Ein ganzer Platz kann "-" sein (egal, was dort ist) oder "." (muss frei und erreichbar bleiben). Vor dem Block stehen
 * Zeichen: * Arbeitsplatz, $ Lager, @ Bett. In geschweiften Klammern: f in den Raum, b zur Wand, l und r nach links und
 * rechts, w Holzart, c Stofffarbe, x die Achse entlang der Wand.
 */
record Furniture(boolean wall, List<Spot> spots) {

    enum Use { NONE, WORK, STORE, BED, STAND }

    /** along zählt entlang der Wand, out davon weg. blocks von unten nach oben, leer wenn der Platz frei bleibt. */
    record Spot(int along, int out, Use use, List<String> blocks) {

        boolean isSolid() {
            return !blocks.isEmpty() && !blocks.getFirst().equals("_");
        }

        boolean isTall() {
            return blocks.size() > 1;
        }
    }

    static Furniture wall(String text) {
        return new Furniture(true, parse(text));
    }

    static Furniture middle(String text) {
        return new Furniture(false, parse(text));
    }

    private static List<Spot> parse(String text) {
        List<Spot> spots = new ArrayList<>();
        String[] rows = text.split(" \\| ");
        for (int out = 0; out < rows.length; out++) {
            String[] places = rows[out].trim().split(" +");
            for (int along = 0; along < places.length; along++) {
                String place = places[along];
                if (place.equals("-")) {
                    continue;
                }
                if (place.equals(".")) {
                    spots.add(new Spot(along, out, Use.STAND, List.of()));
                    continue;
                }
                Use use = switch (place.charAt(0)) {
                    case '*' -> Use.WORK;
                    case '$' -> Use.STORE;
                    case '@' -> Use.BED;
                    default -> Use.NONE;
                };
                spots.add(new Spot(along, out, use, List.of(place.substring(use == Use.NONE ? 0 : 1).split("/"))));
            }
        }
        return List.copyOf(spots);
    }

    /** Der Block, wenn die Vorderseite nach front zeigt. */
    static String resolve(String block, Side front, Look look) {
        return block.replace("{f}", front.key()).replace("{b}", front.opposite().key()).replace("{r}", front.turn(1).key())
            .replace("{l}", front.turn(-1).key()).replace("{x}", front.wallAlongX() ? "x" : "z").replace("{w}", look.wood)
            .replace("{c}", look.cloth);
    }
}
