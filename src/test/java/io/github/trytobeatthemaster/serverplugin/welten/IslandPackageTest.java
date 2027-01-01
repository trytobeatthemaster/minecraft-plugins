package io.github.trytobeatthemaster.serverplugin.welten;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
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
        return new IslandPackage(URI.create(""), 0, hash, Files.size(file), CARD.length);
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
        IslandPackage.read();
    }

    /** Ein Server, der die Datei in Stücken zu 1000 Bytes anbietet und jede Antwort beim ersten Mal nach der Hälfte abbricht. */
    private static HttpServer serve(byte[] whole, List<String> asked) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            int start = 1000 * Integer.parseInt(path.substring(path.length() - 2));
            byte[] piece = Arrays.copyOfRange(whole, start, Math.min(whole.length, start + 1000));
            String range = exchange.getRequestHeaders().getFirst("Range");
            int from = range == null ? 0 : Integer.parseInt(range.replaceAll("\\D", ""));
            boolean first = !asked.contains(path);
            asked.add(path);
            exchange.sendResponseHeaders(range == null ? 200 : 206, piece.length - from);
            exchange.getResponseBody().write(piece, from, first ? (piece.length - from) / 2 : piece.length - from);
            exchange.close();
        });
        server.start();
        return server;
    }

    @Test
    void joinsPiecesAndGoesOnAfterAnInterruption() throws Exception {
        byte[] whole = new byte[3500];
        new Random(1).nextBytes(whole);
        List<String> asked = new CopyOnWriteArrayList<>();
        HttpServer server = serve(whole, asked);
        try {
            Path file = folder.resolve("download/insel.zip");
            Files.createDirectories(file.getParent());
            // Ein früherer Versuch kam bis mitten ins zweite Stück
            Files.write(file, Arrays.copyOf(whole, 1200));
            IslandPackage island = new IslandPackage(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/insel.zip."), 1000,
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(whole)), whole.length, 1);
            AtomicLong done = new AtomicLong();
            island.download(file, done::set, () -> false);
            island.verify(file, step -> { }, () -> false);
            assertArrayEquals(whole, Files.readAllBytes(file));
            assertEquals(whole.length, done.get());
            assertEquals(List.of("/insel.zip.01", "/insel.zip.01", "/insel.zip.02", "/insel.zip.02", "/insel.zip.03", "/insel.zip.03"), asked);
        } finally {
            server.stop(0);
        }
    }
}
