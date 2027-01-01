package io.github.trytobeatthemaster.serverplugin.hausbau;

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

    public static final Garden NONE = new Garden(Place.NONE, 0);
    /** Darunter passt kein Beet neben den Weg */
    public static final int LEAST = 4;
    public static final int MOST = 12;

    public Garden {
        if (place == Place.NONE ? depth != 0 : depth < LEAST || depth > MOST) {
            throw new IllegalArgumentException("Ein Garten ist " + LEAST + " bis " + MOST + " Blöcke tief, gefunden: " + depth);
        }
    }

    public static Garden behind(int depth) {
        return new Garden(Place.BEHIND, depth);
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
