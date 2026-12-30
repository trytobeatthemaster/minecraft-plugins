package io.github.trytobeatthemaster.serverplugin.schneeball;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gemeinfreie Weihnachtslieder als Notenblock-Melodien.
 * Schreibweise: Note, Oktave, Doppelpunkt, Länge in Achteln, z. B. "E4:2".
 */
final class Songs {

    /** key: Notenblock-Stufe 0..24 (F#3..F#5), eighths: Länge in Achteln. */
    record Note(int key, int eighths) {
        float pitch() {
            return (float) Math.pow(2, (key - 12) / 12.0);
        }
    }

    record Song(String title, List<Note> notes) {
    }

    private static final Map<Character, Integer> SEMITONES =
        Map.of('C', 0, 'D', 2, 'E', 4, 'F', 5, 'G', 7, 'A', 9, 'B', 11);

    static final Song JINGLE_BELLS = song("Jingle Bells", """
        E4:2 E4:2 E4:4 E4:2 E4:2 E4:4 E4:2 G4:2 C4:3 D4:1 E4:8
        F4:2 F4:2 F4:3 F4:1 F4:2 E4:2 E4:2 E4:1 E4:1 E4:2 D4:2 D4:2 E4:2 D4:4 G4:4
        E4:2 E4:2 E4:4 E4:2 E4:2 E4:4 E4:2 G4:2 C4:3 D4:1 E4:8
        F4:2 F4:2 F4:3 F4:1 F4:2 E4:2 E4:2 E4:1 E4:1 G4:2 G4:2 F4:2 D4:2 C4:8
        """);

    static final Song DECK_THE_HALLS = song("Deck the Halls", """
        G4:3 F4:1 E4:2 D4:2 C4:2 D4:2 E4:2 C4:2 D4:1 E4:1 F4:1 D4:1 E4:3 D4:1 C4:2 B3:2 C4:4
        G4:3 F4:1 E4:2 D4:2 C4:2 D4:2 E4:2 C4:2 D4:1 E4:1 F4:1 D4:1 E4:3 D4:1 C4:2 B3:2 C4:4
        D4:3 E4:1 F4:2 D4:2 E4:3 F4:1 G4:2 D4:2 E4:1 F#4:1 G4:2 A4:1 B4:1 C5:2 B4:2 A4:2 G4:4
        G4:3 F4:1 E4:2 D4:2 C4:2 D4:2 E4:2 C4:2 A4:1 A4:1 A4:1 A4:1 G4:3 F4:1 E4:2 D4:2 C4:4
        """);

    static final Song WE_WISH_YOU = song("We Wish You a Merry Christmas", """
        G3:2 C4:2 C4:1 D4:1 C4:1 B3:1 A3:2 A3:2 A3:2 D4:2 D4:1 E4:1 D4:1 C4:1 B3:2 G3:2 G3:2
        E4:2 E4:1 F4:1 E4:1 D4:1 C4:2 A3:2 G3:1 G3:1 A3:2 D4:2 B3:2 C4:4
        """);

    /** Lieder, die während der Runde der Reihe nach laufen. */
    static final List<Song> PLAYLIST = List.of(JINGLE_BELLS, DECK_THE_HALLS);

    private Songs() {
    }

    static Song song(String title, String text) {
        List<Note> notes = new ArrayList<>();
        for (String token : text.trim().split("\\s+")) {
            String[] parts = token.split(":");
            notes.add(new Note(key(parts[0]), Integer.parseInt(parts[1])));
        }
        return new Song(title, List.copyOf(notes));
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
