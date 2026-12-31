package io.github.trytobeatthemaster.serverplugin.welten;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void startsFreshOnTheIslandAndBringsEverythingBack() throws IOException {
        Map<String, String> before = state();
        Maps.exchange(folder, old, island);
        assertEquals(Map.of("config.yml", "gemeinsam", "ki-verbrauch.json", "gemeinsam", "wald/waelder.json", "insel",
            "weihnachten/strukturen/turm.nbt", "eigene Vorlage"), state());
        write("taler.tsv", "insel");
        write("bewohner/dorf.json", "insel");
        Map<String, String> there = state();
        Maps.exchange(folder, island, old);
        assertEquals(before, state());
        Maps.exchange(folder, old, island);
        assertEquals(there, state());
    }

    @Test
    void changesNothingWhenItCannotFinish() throws IOException {
        // Liegt schon etwas im Weg, etwa von einem früheren Versuch
        write("karten/alt/taler.tsv", "von früher");
        Map<String, String> before = state();
        assertThrows(IOException.class, () -> Maps.exchange(folder, old, island));
        assertEquals(before, state());
        assertEquals("von früher", Files.readString(old.resolve("taler.tsv")));
        assertEquals("insel", Files.readString(island.resolve("wald/waelder.json")));
    }
}
