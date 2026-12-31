package io.github.trytobeatthemaster.serverplugin.welten;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Die fertige Insel als Datei. Prüfsumme und Größe stecken in der Jar, damit nur diese eine passt. Ohne Adresse muss sie jemand
 * von Hand in den Ordner download legen, sie wird dann nur geprüft und ausgepackt.
 */
record IslandPackage(URI address, String sha256, long bytes, long unpacked) {

    static final String FILE = "insel.zip";
    private static final Pattern ALLOWED = Pattern.compile("(region|entities|poi|data|stand)/([a-z0-9_-]+/)*[a-z0-9_.-]+|(karte|gebiete)\\.json");
    /** So viel bleibt nach dem Auspacken mindestens frei. */
    private static final long RESERVE = 1L << 30;

    /** Null, solange die Jar noch keine Karte kennt. */
    static IslandPackage read() throws IOException {
        Properties values = new Properties();
        try (InputStream in = IslandPackage.class.getResourceAsStream("/insel.properties")) {
            values.load(in);
        }
        return parse(values);
    }

    static IslandPackage parse(Properties values) throws IOException {
        String sha256 = values.getProperty("sha256", "").strip();
        if (sha256.isEmpty()) {
            return null;
        }
        try {
            IslandPackage found = new IslandPackage(URI.create(values.getProperty("adresse", "").strip()), sha256.toLowerCase(Locale.ROOT),
                Long.parseLong(values.getProperty("bytes", "").strip()), Long.parseLong(values.getProperty("entpackt", "").strip()));
            if (sha256.length() == 64 && found.bytes > 0 && found.unpacked > 0) {
                return found;
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("sha256, bytes und entpackt gehören zusammen und müssen alle stimmen", e);
        }
        throw new IOException("sha256, bytes und entpackt gehören zusammen und müssen alle stimmen");
    }

    boolean isByHand() {
        return address.toString().isEmpty();
    }

    /** Was beim Hinlegen von Hand noch fehlt, als Satz für Admins. Null, wenn die Datei vollständig daliegt. */
    String missing(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return "Es fehlt die Datei " + FILE + " (" + (bytes >> 20) + " MB). " + place(file) + others(file);
        }
        long have = Files.size(file);
        if (have < bytes) {
            return FILE + " ist erst zum Teil da: " + (have >> 20) + " von " + (bytes >> 20) + " MB, es fehlen " + (bytes - have)
                + " Bytes. Warte, bis das Hochladen fertig ist, oder lade sie noch einmal hoch.";
        }
        return have == bytes ? null : FILE + " ist zu groß, das ist nicht die Karte zu dieser Fassung des Plugins. " + place(file);
    }

    /** Wohin die Datei gehört, vom Ordner des Servers aus. */
    static String place(Path file) {
        return "Sie gehört auf dem Server in den Ordner " + file.getParent() + " und muss genau " + FILE + " heißen.";
    }

    /** Oft liegt sie schon da, nur unter anderem Namen oder ausgepackt. */
    private static String others(Path file) throws IOException {
        if (!Files.isDirectory(file.getParent())) {
            return "";
        }
        try (Stream<Path> found = Files.list(file.getParent())) {
            List<String> names = found.map(other -> other.getFileName().toString()).sorted().limit(3).toList();
            return names.isEmpty() ? "" : " Im Ordner liegt bisher nur: " + String.join(", ", names) + ".";
        }
    }

    /** Lädt weiter, wo ein früherer Versuch aufgehört hat. Danach liegt die Datei vollständig da, ist aber noch nicht geprüft. */
    void download(Path file, LongConsumer progress, BooleanSupplier cancelled) throws IOException, InterruptedException {
        Files.createDirectories(file.getParent());
        if (isByHand()) {
            String missing = missing(file);
            if (missing != null) {
                throw new IOException(missing);
            }
            return;
        }
        long have = Files.exists(file) ? Files.size(file) : 0;
        if (have > bytes) {
            Files.delete(file);
            have = 0;
        }
        requireSpace(file.getParent(), bytes - have + unpacked);
        if (have < bytes) {
            try (HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20)).build()) {
                HttpRequest request = HttpRequest.newBuilder(address).header("Range", "bytes=" + have + "-").build();
                HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream in = response.body()) {
                    if (response.statusCode() != 206 && response.statusCode() != 200) {
                        throw new IOException("Der Download antwortet mit " + response.statusCode());
                    }
                    if (response.statusCode() == 200) {
                        Files.deleteIfExists(file);
                        have = 0;
                    }
                    try (OutputStream out = Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                        copy(in, out, have, progress, cancelled);
                    }
                }
            }
        }
    }

    /** Eine von Hand hingelegte Datei bleibt auch dann liegen, wenn sie nicht passt. */
    void verify(Path file, LongConsumer progress, BooleanSupplier cancelled) throws IOException {
        if (hash(file, progress, cancelled).equals(sha256)) {
            return;
        }
        if (isByHand()) {
            throw new IOException(FILE + " ist beschädigt oder nicht die Karte zu dieser Fassung des Plugins, die Prüfsumme stimmt nicht. "
                + "Lade sie noch einmal hoch. " + place(file));
        }
        Files.delete(file);
        throw new IOException("Die Prüfsumme stimmt nicht, die Datei wurde verworfen.");
    }

    private static long copy(InputStream in, OutputStream out, long have, LongConsumer progress, BooleanSupplier cancelled) throws IOException {
        byte[] buffer = new byte[1 << 17];
        long done = have;
        for (int read = in.read(buffer); read >= 0; read = in.read(buffer)) {
            check(cancelled);
            out.write(buffer, 0, read);
            done += read;
            progress.accept(done);
        }
        return done;
    }

    private static String hash(Path file, LongConsumer progress, BooleanSupplier cancelled) throws IOException {
        try (DigestInputStream in = new DigestInputStream(Files.newInputStream(file), MessageDigest.getInstance("SHA-256"))) {
            copy(in, OutputStream.nullOutputStream(), 0, progress, cancelled);
            return HexFormat.of().formatHex(in.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Erst wenn alles ausgepackt ist, taucht die Insel unter ihrem richtigen Namen auf. */
    void unpack(Path file, Path temp, Path target, LongConsumer progress, BooleanSupplier cancelled) throws IOException {
        WorldCopy.delete(temp);
        requireSpace(file.getParent(), unpacked);
        long done = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(file))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (!ALLOWED.matcher(entry.getName()).matches()) {
                    throw new IOException("Unerwartete Datei im Paket: " + entry.getName());
                }
                Path out = temp.resolve(entry.getName());
                Files.createDirectories(out.getParent());
                try (OutputStream stream = Files.newOutputStream(out)) {
                    done = copy(in, stream, done, progress, cancelled);
                }
            }
        }
        Files.move(temp, target);
    }

    private static void requireSpace(Path folder, long needed) throws IOException {
        long free = Files.getFileStore(folder).getUsableSpace();
        if (free < needed + RESERVE) {
            throw new IOException("Auf dem Server ist zu wenig Platz: Gebraucht werden " + (needed + RESERVE >> 20) + " MB, frei sind "
                + (free >> 20) + " MB.");
        }
    }

    private static void check(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) {
            throw new CancellationException();
        }
    }
}
