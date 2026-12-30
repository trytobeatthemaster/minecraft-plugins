package io.github.trytobeatthemaster.serverplugin.musik;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gemeinfreie Weihnachtslieder als Notenblock-Melodien.
 * Schreibweise: Note, Oktave, Doppelpunkt, Länge in Zählzeiten, z. B. "E4:2".
 */
public final class Songs {

    /** key: Notenblock-Stufe 0..24 (F#3..F#5), units: Länge in Zählzeiten des Liedes. */
    public record Note(int key, int units) {
        float pitch() {
            return (float) Math.pow(2, (key - 12) / 12.0);
        }
    }

    /** ticksPerUnit: Tempo, 20 Ticks sind eine Sekunde. */
    public record Song(String id, String title, int ticksPerUnit, List<Note> notes) {
    }

    private static final Map<Character, Integer> SEMITONES =
        Map.of('C', 0, 'D', 2, 'E', 4, 'F', 5, 'G', 7, 'A', 9, 'B', 11);

    static final Song JINGLE_BELLS = song("jingle_bells", "Jingle Bells", 4, """
        E4:2 E4:2 E4:4 E4:2 E4:2 E4:4 E4:2 G4:2 C4:3 D4:1 E4:8
        F4:2 F4:2 F4:3 F4:1 F4:2 E4:2 E4:2 E4:1 E4:1 E4:2 D4:2 D4:2 E4:2 D4:4 G4:4
        E4:2 E4:2 E4:4 E4:2 E4:2 E4:4 E4:2 G4:2 C4:3 D4:1 E4:8
        F4:2 F4:2 F4:3 F4:1 F4:2 E4:2 E4:2 E4:1 E4:1 G4:2 G4:2 F4:2 D4:2 C4:8
        """);

    static final Song DECK_THE_HALLS = song("deck_the_halls", "Deck the Halls", 4, """
        G4:3 F4:1 E4:2 D4:2 C4:2 D4:2 E4:2 C4:2 D4:1 E4:1 F4:1 D4:1 E4:3 D4:1 C4:2 B3:2 C4:4
        G4:3 F4:1 E4:2 D4:2 C4:2 D4:2 E4:2 C4:2 D4:1 E4:1 F4:1 D4:1 E4:3 D4:1 C4:2 B3:2 C4:4
        D4:3 E4:1 F4:2 D4:2 E4:3 F4:1 G4:2 D4:2 E4:1 F#4:1 G4:2 A4:1 B4:1 C5:2 B4:2 A4:2 G4:4
        G4:3 F4:1 E4:2 D4:2 C4:2 D4:2 E4:2 C4:2 A4:1 A4:1 A4:1 A4:1 G4:3 F4:1 E4:2 D4:2 C4:4
        """);

    public static final Song WE_WISH_YOU = song("we_wish_you", "We Wish You a Merry Christmas", 4, """
        G3:2 C4:2 C4:1 D4:1 C4:1 B3:1 A3:2 A3:2 A3:2 D4:2 D4:1 E4:1 D4:1 C4:1 B3:2 G3:2 G3:2
        E4:2 E4:1 F4:1 E4:1 D4:1 C4:2 A3:2 G3:1 G3:1 A3:2 D4:2 B3:2 C4:4
        """);

    static final Song SILENT_NIGHT = song("stille_nacht", "Stille Nacht", 4, """
        G4:3 A4:1 G4:2 E4:6 G4:3 A4:1 G4:2 E4:6 D5:4 D5:2 B4:6 C5:4 C5:2 G4:6
        A4:4 A4:2 C5:3 B4:1 A4:2 G4:3 A4:1 G4:2 E4:6 A4:4 A4:2 C5:3 B4:1 A4:2 G4:3 A4:1 G4:2 E4:6
        D5:4 D5:2 F5:3 D5:1 B4:2 C5:6 E5:6 C5:3 G4:1 E4:2 G4:3 F4:1 D4:2 C4:12
        """);

    static final Song O_TANNENBAUM = song("o_tannenbaum", "O Tannenbaum", 3, """
        G3:4 C4:3 C4:1 C4:4 D4:4 E4:3 E4:1 E4:6 E4:2 D4:2 E4:2 F4:4 B3:4 D4:4 C4:4
        G3:4 C4:3 C4:1 C4:4 D4:4 E4:3 E4:1 E4:6 E4:2 D4:2 E4:2 F4:4 B3:4 D4:4 C4:6
        G4:2 G4:2 E4:2 A4:6 G4:2 G4:2 F4:2 F4:6 F4:2 F4:2 D4:2 G4:6 F4:2 F4:2 E4:2 E4:4
        G3:4 C4:3 C4:1 C4:4 D4:4 E4:3 E4:1 E4:6 E4:2 D4:2 E4:2 F4:4 B3:4 D4:4 C4:4
        """);

    static final Song JOY_TO_THE_WORLD = song("joy_to_the_world", "Joy to the World", 3, """
        C5:4 B4:3 A4:1 G4:6 F4:2 E4:4 D4:4 C4:6 G4:2 A4:6 A4:2 B4:6 B4:2 C5:6 C5:2
        C5:2 B4:2 A4:2 G4:2 G4:3 F4:1 E4:2 C5:2 C5:2 B4:2 A4:2 G4:2 G4:3 F4:1 E4:2 E4:2
        E4:2 E4:2 E4:2 E4:1 F4:1 G4:6 F4:1 E4:1 D4:2 D4:2 D4:2 D4:1 E4:1 F4:6 E4:1 D4:1
        C4:2 C5:4 A4:2 G4:3 F4:1 E4:2 F4:2 E4:4 D4:4 C4:8
        """);

    static final Song WEIHNACHTSMANN = song("weihnachtsmann", "Morgen kommt der Weihnachtsmann", 4, """
        C4:2 C4:2 G4:2 G4:2 A4:2 A4:2 G4:4 F4:2 F4:2 E4:2 E4:2 D4:2 D4:2 C4:4
        G4:2 G4:2 F4:2 F4:2 E4:2 E4:2 D4:4 G4:2 G4:2 F4:2 F4:2 E4:2 E4:2 D4:4
        C4:2 C4:2 G4:2 G4:2 A4:2 A4:2 G4:4 F4:2 F4:2 E4:2 E4:2 D4:2 D4:2 C4:4
        """);

    static final List<Song> ALL = List.of(JINGLE_BELLS, DECK_THE_HALLS, WE_WISH_YOU, SILENT_NIGHT,
        O_TANNENBAUM, JOY_TO_THE_WORLD, WEIHNACHTSMANN);

    private Songs() {
    }

    static Song song(String id, String title, int ticksPerUnit, String text) {
        List<Note> notes = new ArrayList<>();
        for (String token : text.trim().split("\\s+")) {
            String[] parts = token.split(":");
            notes.add(new Note(key(parts[0]), Integer.parseInt(parts[1])));
        }
        return new Song(id, title, ticksPerUnit, List.copyOf(notes));
    }

    private static int key(String name) {
        int octave = name.charAt(name.length() - 1) - '0';
        int midi = 12 * (octave + 1) + SEMITONES.get(name.charAt(0)) + (name.contains("#") ? 1 : 0);
        int key = midi - 54; // F#3 ist die tiefste Stufe eines Notenblocks
        if (key < 0 || key > 24) {
            throw new IllegalArgumentException("Note außerhalb des Notenblock-Bereichs: " + name);
        }
        return key;
    }
}
