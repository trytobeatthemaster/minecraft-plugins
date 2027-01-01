package io.github.trytobeatthemaster.serverplugin.welten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Der Stand einer Karte beim Umzug. */
class MapsTest {

    @TempDir
    Path folder;

    private Path old;
    private Path island;

    @BeforeEach
    void build() throws IOException {
        old = folder.resolve("karten/alt");
        island = folder.resolve("karten/insel");
        write("config.yml", "gemeinsam");
        write("ki-verbrauch.json", "gemeinsam");
        write("taler.tsv", "alt");
        write("haeuser/a1.properties", "alt");
        write("bewohner/dorf.json", "alt");
        write("modus-inventare/tom-survival.yml", "alt");
        write("wald/foerster.json", "alt");
        write("weihnachten/strukturen/turm.nbt", "eigene Vorlage");
        write("karten/insel/wald/waelder.json", "insel");
    }

    private void write(String name, String text) throws IOException {
        Path file = folder.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    /** Alle Dateien außer den beiseitegelegten. */
    private Map<String, String> state() throws IOException {
        Map<String, String> found = new TreeMap<>();
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = folder.relativize(file).toString();
                if (!name.startsWith("karten")) {
                    found.put(name, Files.readString(file));
                }
            }
        }
        return found;
    }

    private MapSwap plan(String previous, String next) throws IOException {
        return Maps.plan(folder, folder.resolve("karten/welten/kreativ"), previous, next);
    }

    private void swap(String previous, String next) throws IOException {
        MapSwap swap = plan(previous, next);
        swap.check();
        swap.run();
    }

    private String creative(String name) throws IOException {
        Path file = folder.resolve("karten/welten").resolve(name).resolve("karte");
        return Files.exists(file) ? Files.readString(file) : null;
    }

    @Test
    void startsFreshOnTheIslandAndBringsEverythingBack() throws IOException {
        write("karten/welten/kreativ/karte", "alt");
        Map<String, String> before = state();
        swap("alt", "insel");
        assertEquals(Map.of("config.yml", "gemeinsam", "ki-verbrauch.json", "gemeinsam", "wald/waelder.json", "insel",
            "weihnachten/strukturen/turm.nbt", "eigene Vorlage"), state());
        assertNull(creative("kreativ"));
        write("taler.tsv", "insel");
        write("bewohner/dorf.json", "insel");
        write("karten/welten/kreativ/karte", "insel");
        Map<String, String> there = state();
        swap("insel", "alt");
        assertEquals(before, state());
        assertEquals("alt", creative("kreativ"));
        swap("alt", "insel");
        assertEquals(there, state());
        assertEquals("insel", creative("kreativ"));
        assertEquals("alt", creative("kreativ-alt"));
    }

    @Test
    void changesNothingWhenItCannotFinish() throws IOException {
        // Liegt schon etwas im Weg, etwa von einem früheren Versuch
        write("karten/alt/taler.tsv", "von früher");
        Map<String, String> before = state();
        assertThrows(IOException.class, () -> swap("alt", "insel"));
        assertEquals(before, state());
        assertEquals("von früher", Files.readString(old.resolve("taler.tsv")));
        assertEquals("insel", Files.readString(island.resolve("wald/waelder.json")));
    }

    /** Der Server bleibt nach jedem denkbaren Schritt einmal stehen. Danach geht es vor wie zurück. */
    @Test
    void finishesOrUndoesASwapFromEveryPoint() throws IOException {
        write("karten/insel/taler.tsv", "insel");
        write("karten/insel/nur-insel/x", "insel");
        write("karten/welten/kreativ/karte", "alt");
        write("karten/welten/kreativ-insel/karte", "insel");
        Map<String, String> before = state();
        MapSwap swap = plan("alt", "insel");
        swap.check();
        Path journal = folder.resolve("karten/umzug.txt");
        swap.save(journal);
        assertEquals(swap, MapSwap.read(journal));
        swap.run();
        Map<String, String> after = state();
        assertEquals("insel", after.get("taler.tsv"));
        swap.undo();
        for (int done = 0; done <= swap.steps().size(); done++) {
            for (boolean forward : new boolean[] {true, false}) {
                new MapSwap("insel", swap.steps().subList(0, done)).run();
                if (forward) {
                    MapSwap.read(journal).run();
                    assertEquals(after, state(), "nach " + done);
                    assertEquals("insel", creative("kreativ"));
                    assertEquals("alt", creative("kreativ-alt"));
                }
                swap.undo();
                assertEquals(before, state(), "nach " + done);
                assertEquals("alt", creative("kreativ"));
                assertEquals("insel", creative("kreativ-insel"));
            }
        }
    }
}
