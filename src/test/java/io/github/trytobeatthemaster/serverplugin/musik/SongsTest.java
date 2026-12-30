package io.github.trytobeatthemaster.serverplugin.musik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SongsTest {

    @Test
    void melodiesHaveCompleteBars() {
        assertEquals(128, length(Songs.JINGLE_BELLS));
        assertEquals(128, length(Songs.DECK_THE_HALLS));
        assertEquals(48, length(Songs.WE_WISH_YOU));
        assertEquals(12 * 12, length(Songs.SILENT_NIGHT));
        assertEquals(16 * 12, length(Songs.O_TANNENBAUM));
        assertEquals(19 * 8, length(Songs.JOY_TO_THE_WORLD));
        assertEquals(6 * 16, length(Songs.WEIHNACHTSMANN));
    }

    @Test
    void songIdsAreUnique() {
        assertEquals(Songs.ALL.size(), Songs.ALL.stream().map(Songs.Song::id).distinct().count());
    }

    @Test
    void pitchMatchesNoteBlock() {
        var notes = Songs.song("test", "Test", 4, "F#3:1 F#4:1 F#5:1").notes();
        assertEquals(0.5f, notes.get(0).pitch(), 0.001f);
        assertEquals(1f, notes.get(1).pitch(), 0.001f);
        assertEquals(2f, notes.get(2).pitch(), 0.001f);
    }

    @Test
    void rejectsNotesOutsideNoteBlockRange() {
        assertThrows(IllegalArgumentException.class, () -> Songs.song("test", "Test", 4, "C3:1"));
    }

    private static int length(Songs.Song song) {
        return song.notes().stream().mapToInt(Songs.Note::units).sum();
    }
}
