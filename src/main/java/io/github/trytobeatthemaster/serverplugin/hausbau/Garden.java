package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.List;

/**
 * Der Streifen des Grundstücks, der kein Bauland ist, sondern Garten wird. Er gehört zur Fläche des {@link Site Grundstücks} dazu, das
 * Haus steht auf dem Rest. Ohne Garten bleibt jedes Haus, wie es immer war.
 *
 * @param place wo er liegt, von der Straße aus gesehen
 * @param depth so viele Blöcke vom Rand des Grundstücks nach innen, 0 ohne Garten
 */
public record Garden(Place place, int depth) {

    /** Die Straße liegt wie im Plan im Süden: links ist Westen, rechts Osten, hinten Norden. */
    public enum Place { NONE, BEHIND, LEFT, RIGHT }

    private static final List<String> NAMES = List.of("keiner", "hinten", "links", "rechts");
    public static final Garden NONE = new Garden(Place.NONE, 0);
    /** Darunter passt kein Beet neben den Weg */
    public static final int LEAST = 4;
    public static final int MOST = 12;

    public Garden {
        if (place == Place.NONE ? depth != 0 : depth < LEAST || depth > MOST) {
            throw new IllegalArgumentException("Ein Garten ist " + LEAST + " bis " + MOST + " Blöcke tief, gefunden: " + depth);
        }
    }

    /** So breit oder tief soll das Haus auf einem großen Grundstück höchstens stehen, der Rest wird Garten. */
    private static final int HOUSE = 13;

    public static Garden behind(int depth) {
        return new Garden(Place.BEHIND, depth);
    }

    /**
     * Sucht einen passenden Garten für ein rechteckiges Grundstück aus, neben dem Haus oder dahinter.
     *
     * @param sure sonst bekommt etwa jedes dritte Haus keinen
     */
    static Garden choose(long seed, int width, int depth, boolean sure) {
        Dice dice = new Dice(seed).of("gartenlage");
        boolean wanted = dice.chance(0.65);
        boolean beside = dice.chance(0.5) && width >= HOUSE + LEAST;
        Place side = dice.chance(0.5) ? Place.LEFT : Place.RIGHT;
        return !wanted && !sure || !beside && depth < HOUSE ? NONE
            : new Garden(beside ? side : Place.BEHIND, Math.clamp((beside ? width : depth) - HOUSE, LEAST, 8));
    }

    /** Zum Speichern, etwa „hinten 5“. */
    String text() {
        return NAMES.get(place.ordinal()) + " " + depth;
    }

    static Garden of(String text) {
        String[] parts = text.split(" ");
        return new Garden(Place.values()[NAMES.indexOf(parts[0])], Integer.parseInt(parts[1]));
    }

    public boolean isNone() {
        return place == Place.NONE;
    }

    /** So breit ist das Bauland an der Straße, wenn das ganze Grundstück diese Breite hat. */
    public int front(int width) {
        return place == Place.LEFT || place == Place.RIGHT ? width - depth : width;
    }

    /** So tief ist das Bauland, wenn das ganze Grundstück diese Tiefe hat. */
    public int back(int whole) {
        return place == Place.BEHIND ? whole - depth : whole;
    }
}
