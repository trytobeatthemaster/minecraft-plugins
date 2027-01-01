package io.github.trytobeatthemaster.serverplugin.gebiet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RegionsTest {

    private static final UUID TOM = new UUID(0, 1);
    private static final UUID ANNA = new UUID(0, 2);

    @TempDir
    Path folder;
    private Path file;
    private Regions regions;

    @BeforeEach
    void open() throws IOException {
        file = folder.resolve("stand/gebiete-stand.json");
        regions = load();
    }

    private Regions load() throws IOException {
        Regions result = new Regions(RegionMapTest.MAP, file);
        result.load();
        return result;
    }

    private Region region(String id) {
        return regions.map().find(id);
    }

    @Test
    void theMapDecidesUntilAnAdminDoes() {
        assertEquals(Access.OPEN, regions.accessAt(-5, 5));
        assertEquals(Access.LOCKED, regions.accessAt(5, 5));
        assertEquals(Access.SITE, regions.accessAt(330, 10));
        regions.set(region("ost"), Access.OPEN);
        assertEquals(Access.OPEN, regions.accessAt(5, 5));
        assertEquals(Access.OPEN, regions.accessAt(-5, 5));
    }

    @Test
    void theStateSurvivesARestart() throws IOException {
        regions.set(region("ost"), Access.OPEN);
        regions.built(region("ost"), TOM, "Tom", 3);
        assertTrue(regions.isChanged());
        regions.save();
        assertFalse(regions.isChanged());
        regions = load();
        assertEquals(Access.OPEN, regions.accessAt(5, 5));
        assertEquals("Tom (3 Blöcke)", regions.builders(List.of(region("ost"))));
        assertFalse(Files.exists(folder.resolve("stand/gebiete-stand.json.tmp")));
    }

    @Test
    void aBrokenStateIsKeptAndTheMapDecidesAgain() throws IOException {
        Files.createDirectories(file.getParent());
        for (String broken : new String[] {"{kaputt", "", "{\"zustand\": {\"ost\": \"weg\"}}"}) {
            Files.writeString(file, broken);
            Regions fresh = new Regions(RegionMapTest.MAP, file);
            assertThrows(IOException.class, fresh::load);
            assertEquals(Access.LOCKED, fresh.accessAt(5, 5));
            assertFalse(Files.exists(file));
        }
        try (var files = Files.list(file.getParent())) {
            assertTrue(files.anyMatch(left -> left.getFileName().toString().contains(".defekt-")));
        }
    }

    @Test
    void aRegionThatIsGoneFromTheMapDoesNotMatter() throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"zustand\": {\"frueher\": \"offen\", \"ost\": \"offen\"}, \"gebaut\": {}}");
        assertEquals(Access.OPEN, load().accessAt(5, 5));
    }

    @Test
    void selectsByIdNameOrStage() {
        assertEquals("ost", regions.select("ost").id());
        assertEquals("ost", regions.select("Ostland").id());
        assertEquals("inseln", regions.select("die inseln").id());
        Regions.Selection stage = regions.select("etappe-2");
        assertEquals(2, stage.regions().size());
        assertEquals("Osten", stage.title());
        assertEquals("Das Eis bricht auf.", stage.opening());
        assertNull(regions.select("etappe-7"));
        assertNull(regions.select("nirgends"));
        regions.choices().forEach(choice -> assertNotNull(regions.select(choice), choice));
    }

    @Test
    void previewWarnsBeforeLockingWhatSomeoneBuilt() {
        String empty = String.join("\n", regions.preview(regions.select("start"), Access.LOCKED));
        assertTrue(empty.contains("bisher niemand"), empty);
        regions.built(region("start"), TOM, "Tom", 1);
        regions.built(region("start"), ANNA, "Anna", 40);
        String used = String.join("\n", regions.preview(regions.select("start"), Access.LOCKED));
        assertTrue(used.contains("Achtung") && used.contains("Anna (40 Blöcke), Tom (1 Block)"), used);
        assertEquals(Access.OPEN, regions.access(region("start")));
    }

    @Test
    void previewSaysWhenNothingChanges() {
        assertEquals("Startland ist schon offen.", String.join("\n", regions.preview(regions.select("start"), Access.OPEN)));
        assertTrue(regions.isDone(regions.select("start"), Access.OPEN));
        assertFalse(regions.isDone(regions.select("etappe-2"), Access.LOCKED));
        // Nur was sich wirklich ändert, steht in der Vorschau
        String stage = String.join("\n", regions.preview(regions.select("etappe-2"), Access.LOCKED));
        assertTrue(stage.contains("Die Inseln") && !stage.contains("Ostland"), stage);
    }
}
