package io.github.trytobeatthemaster.serverplugin.welten;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IslandPackageTest {

    private static final byte[] CARD = "{}".getBytes();

    @TempDir
    Path folder;

    private Path zip(String entry) throws IOException {
        Path file = folder.resolve("download/insel.zip");
        Files.createDirectories(file.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(CARD);
        }
        return file;
    }

    private static IslandPackage byHand(Path file) throws Exception {
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        return new IslandPackage(URI.create(""), hash, Files.size(file), CARD.length);
    }

    private static void take(IslandPackage island, Path file) throws Exception {
        island.download(file, done -> { }, () -> false);
        island.verify(file, done -> { }, () -> false);
    }

    @Test
    void takesAFilePlacedByHand() throws Exception {
        Path file = zip("karte.json");
        IslandPackage island = byHand(file);
        assertNull(island.missing(file));
        take(island, file);
        AtomicLong done = new AtomicLong();
        island.unpack(file, folder.resolve("insel.tmp"), folder.resolve("insel"), done::set, () -> false);
        assertArrayEquals(CARD, Files.readAllBytes(folder.resolve("insel/karte.json")));
        assertEquals(CARD.length, done.get());
    }

    @Test
    void saysWhichFileIsMissingAndWhereItBelongs() throws Exception {
        Path file = zip("karte.json");
        IslandPackage island = byHand(file);
        Files.move(file, file.resolveSibling("karte.zip"));
        String missing = assertThrows(IOException.class, () -> take(island, file)).getMessage();
        for (String part : List.of("insel.zip", file.getParent().toString(), "karte.zip")) {
            assertTrue(missing.contains(part), missing);
        }
    }

    @Test
    void waitsForAnUploadThatIsStillRunning() throws Exception {
        Path file = zip("karte.json");
        IslandPackage island = byHand(file);
        byte[] whole = Files.readAllBytes(file);
        Files.write(file, Arrays.copyOf(whole, whole.length - 5));
        assertTrue(island.missing(file).contains("es fehlen 5 Bytes"));
        assertThrows(IOException.class, () -> take(island, file));
        Files.write(file, whole);
        take(island, file);
    }

    @Test
    void neverDeletesAFilePlacedByHand() throws Exception {
        Path file = zip("karte.json");
        IslandPackage island = byHand(file);
        byte[] damaged = Files.readAllBytes(file);
        damaged[0] ^= 1;
        Files.write(file, damaged);
        assertThrows(IOException.class, () -> take(island, file));
        assertArrayEquals(damaged, Files.readAllBytes(file));
        Files.write(file, new byte[damaged.length + 1]);
        assertThrows(IOException.class, () -> take(island, file));
        assertTrue(Files.exists(file));
    }

    @Test
    void refusesFilesOutsideTheWorld() throws Exception {
        Path file = zip("../server.properties");
        assertThrows(IOException.class,
            () -> byHand(file).unpack(file, folder.resolve("insel.tmp"), folder.resolve("insel"), done -> { }, () -> false));
        assertFalse(Files.exists(folder.resolve("insel")));
    }

    private static Properties values(String sha256, String bytes, String unpacked) {
        Properties values = new Properties();
        values.setProperty("adresse", "");
        values.setProperty("sha256", sha256);
        values.setProperty("bytes", bytes);
        values.setProperty("entpackt", unpacked);
        return values;
    }

    @Test
    void knowsNoIslandWithoutAChecksum() throws Exception {
        assertNull(IslandPackage.parse(values("", "", "")));
        assertNull(IslandPackage.parse(new Properties()));
        assertThrows(IOException.class, () -> IslandPackage.parse(values("a".repeat(64), "", "")));
        assertThrows(IOException.class, () -> IslandPackage.parse(values("a".repeat(63), "10", "20")));
        assertTrue(IslandPackage.parse(values(" " + "A".repeat(64) + " ", "10", "20")).isByHand());
    }

    @Test
    void shipsReadableValues() throws Exception {
        IslandPackage shipped = IslandPackage.read();
        assertTrue(shipped == null || shipped.isByHand());
    }
}
