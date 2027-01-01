package io.github.trytobeatthemaster.serverplugin.koennen;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressTest {
    @TempDir Path folder;

    @Test
    void summerMidnightAndBacklogSurviveRestart() throws IOException {
        var times = new Progress.Thresholds(5, 15);
        var file = new ProgressFile(folder.resolve("person.txt"));
        Progress progress = file.read();
        Instant before = Instant.parse("2026-07-01T21:59:59Z");
        Instant after = before.plusSeconds(1);
        progress.set(Field.HOLZ, 16.75);
        progress.set(Field.ANGELN, 5);
        assertEquals(Talent.SETZLING, progress.learn(times, before));
        assertTrue(progress.letter(before));
        file.write(ProgressFile.text(progress));
        Progress read = file.read();
        assertEquals(16.75, read.hours(Field.HOLZ));
        assertEquals(progress.learned, read.learned);
        assertNull(read.learn(times, before));
        assertFalse(read.letter(before));
        assertTrue(read.letter(after));
        assertEquals(Talent.SCHWUNG, read.learn(times, after));
        assertNull(read.learn(times, after.plusSeconds(60)));
        assertEquals(Talent.GESPUER, read.learn(times, after.plusSeconds(86400)));
        file.write(ProgressFile.text(read));
        assertEquals(ProgressFile.text(progress), Files.readString(folder.resolve("person.txt.alt")));
        assertEquals(ProgressFile.text(read), ProgressFile.text(file.read()));
    }

    @Test
    void switchingMapsDrainsWritesAndDiscardsLateReads() throws IOException {
        UUID id = new UUID(12, 34);
        PlayerBook book = new PlayerBook(folder, Logger.getAnonymousLogger());
        Progress progress = new Progress();
        progress.set(Field.LEUTE, 1);
        book.save(id, progress);
        progress.set(Field.LEUTE, 9);
        book.save(id, progress);
        progress.set(Field.LEUTE, 20);
        book.load(id, late -> fail("Alte Karte"));
        book.close();
        book.collect();
        var file = new ProgressFile(folder.resolve(id + ".txt"));
        assertEquals(9, file.read().hours(Field.LEUTE));
        assertEquals(1, new ProgressFile(folder.resolve(id + ".txt.alt")).read().hours(Field.LEUTE));
    }

    @Test
    void brokenOrUnknownFilesAreNeverOverwritten() throws IOException {
        var file = new ProgressFile(folder.resolve("person.txt"));
        String good = ProgressFile.text(new Progress());
        for (String bad : new String[]{"", "alt", good.replace("koennen 1", "koennen 9"), good.substring(0, good.length() - 4),
            good.replace("holz 0", "holz -1"), good.replace("feld 0", "feld NaN")}) {
            Files.writeString(file.file(), bad);
            assertThrows(IOException.class, file::read);
            assertThrows(IOException.class, () -> file.write(good));
            assertEquals(bad, Files.readString(file.file()));
        }
    }

    @Test
    void onlyTwoHintsAndNeverTwoForOneField() {
        var progress = new Progress();
        var times = new Progress.Thresholds(4, 12);
        assertTrue(progress.hints(times).isEmpty());
        for (Field field : Field.values()) {
            progress.set(field, 12);
        }
        assertEquals(2, progress.hints(times).stream().map(t -> t.field).distinct().count());
        assertEquals(2, progress.hints(times).size());
        for (double bad : new double[]{-1, Double.POSITIVE_INFINITY, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> progress.set(Field.HOLZ, bad));
        }
    }

    @Test
    void everyTalentHasItsOwnWords() {
        Set<String> ids = new HashSet<>();
        Set<String> levels = new HashSet<>();
        for (Talent talent : Talent.values()) {
            assertTrue(ids.add(talent.id));
            assertTrue(levels.add(talent.field.id() + talent.level));
            for (String ending : Set.of("", ".neu", ".wie", ".ahnung")) {
                String line = Texts.get(talent.id + ending);
                assertFalse(line.isBlank() || line.matches(".*[0-9§–—].*"), line);
            }
        }
        for (Field field : Field.values()) {
            assertTrue(levels.contains(field.id() + 1) && levels.contains(field.id() + 2));
        }
        assertTrue(new HashSet<>(Texts.LETTERS).size() >= 24);
    }
}
