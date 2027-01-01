package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

/** Prüft die eingecheckte Zip: So bekommen die Spieler sie. */
class VoicePackTest {

    private static final Path PACK = Path.of("ressourcenpaket/paket");
    private static final Path ZIP = Path.of("ressourcenpaket/Raucherpause.zip");
    private static final String ASSETS = "assets/serverplugin/";
    private static final long MAX_BYTES = 5_000_000;
    private static final double LONGEST = 12;

    private final Map<String, Saying> sayings = Sayings.load().all().stream()
        .collect(Collectors.toMap(Saying::id, Function.identity()));
    private final Map<String, byte[]> files = unzip();

    private static Map<String, byte[]> unzip() {
        Map<String, byte[]> files = new TreeMap<>();
        try (ZipFile zip = new ZipFile(ZIP.toFile())) {
            for (ZipEntry entry : zip.stream().filter(entry -> !entry.isDirectory()).toList()) {
                // Liest ganz und prüft damit auch die CRC
                assertEquals(null, files.put(entry.getName(), zip.getInputStream(entry).readAllBytes()), entry.getName());
            }
            return files;
        } catch (IOException e) {
            throw new AssertionError(ZIP + " ist nicht lesbar", e);
        }
    }

    @Test
    void zipMatchesFolder() throws IOException {
        try (Stream<Path> paths = Files.walk(PACK)) {
            List<Path> sources = paths.filter(Files::isRegularFile).toList();
            String help = "Klänge geändert? Dann gradle ressourcenpaket ausführen und die Zip mit einchecken";
            assertEquals(sources.stream().map(path -> PACK.relativize(path).toString().replace('\\', '/')).collect(Collectors.toSet()),
                files.keySet(), help);
            for (Path source : sources) {
                assertArrayEquals(Files.readAllBytes(source),
                    files.get(PACK.relativize(source).toString().replace('\\', '/')), source + ": " + help);
            }
        }
    }

    /** Minecraft nimmt nur diese Zeichen, und außer den Klängen gehört nichts hinein. */
    @Test
    void layoutIsRight() {
        assertTrue(files.keySet().stream().allMatch(name -> name.matches("[a-z0-9_./-]+")));
        Set<String> expected = Stream.concat(Stream.of("pack.mcmeta", ASSETS + "sounds.json"),
            sayings.keySet().stream().map(VoicePackTest::path)).collect(Collectors.toSet());
        assertEquals(expected, files.keySet());
        JsonObject pack = json("pack.mcmeta").getAsJsonObject("pack");
        assertTrue(pack.has("description"));
        for (String format : List.of("min_format", "max_format")) {
            assertEquals(List.of(97, 1), pack.getAsJsonArray(format).asList().stream().map(part -> part.getAsInt()).toList());
        }
    }

    @Test
    void everySayingHasItsSound() {
        JsonObject sounds = json(ASSETS + "sounds.json");
        assertEquals(sayings.values().stream().map(Saying::sound).collect(Collectors.toSet()),
            sounds.keySet().stream().map(key -> "serverplugin:" + key).collect(Collectors.toSet()));
        for (String id : sayings.keySet()) {
            JsonObject sound = sounds.getAsJsonObject("rauchen." + id);
            assertEquals(List.of("serverplugin:rauchen/" + id),
                sound.getAsJsonArray("sounds").asList().stream().map(entry -> entry.getAsString()).toList());
            assertTrue(!sound.get("subtitle").getAsString().isBlank(), id);
        }
    }

    @Test
    void everySayingHasOneSpokenText() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("ressourcenpaket/aussprache.csv")).stream()
            .filter(line -> !line.isBlank() && !line.startsWith("#")).toList();
        assertEquals("Kennung;Sprechtext", lines.getFirst());
        Set<String> ids = new HashSet<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] parts = line.split(";", -1);
            assertEquals(2, parts.length, line);
            String id = parts[0];
            assertTrue(sayings.containsKey(id) && ids.add(id), id);
            String words = parts[1].replaceAll("\\[(pause [0-9]+(?:\\.[0-9]+)?|zieht|pustet|seufzt|hustet)\\]", "");
            assertTrue(!words.isBlank() && !words.contains("[") && !words.contains("]"), line);
            assertEquals(sayings.get(id).text().contains(Speech.HUST), parts[1].contains("[hustet]"), id);
        }
        assertEquals(sayings.keySet(), ids);
    }

    /** Stereo hätte im Spiel keinen Raumklang. */
    @Test
    void soundsAreMonoVorbisAndShortEnough() {
        for (Saying saying : sayings.values()) {
            byte[] file = files.get(path(saying.id()));
            String text = new String(file, StandardCharsets.ISO_8859_1);
            ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
            int head = text.indexOf("\u0001vorbis");
            assertTrue(text.startsWith("OggS") && head > 0 && head < 64, saying.id() + " ist kein ogg vorbis");
            assertEquals(1, file[head + 11], saying.id() + " ist nicht mono");
            double seconds = (double) data.getLong(text.lastIndexOf("OggS") + 6) / data.getInt(head + 12);
            assertTrue(seconds > 0.2 && seconds <= LONGEST, saying.id() + " dauert " + seconds + " s, höchstens " + LONGEST + " s");
            assertTrue(seconds * 20 <= saying.ticks(), saying.id() + ": Der nächste redet hinein");
        }
    }

    /** Danach bewegt sich der Kopf. stimmen.py schreibt die Zeiten zusammen mit den Klängen. */
    @Test
    void headMovesOnlyWhileThereIsSound() throws IOException {
        List<String> times = Files.readAllLines(Path.of("src/main/resources/rauchen/stimmen.csv"));
        assertEquals(sayings.keySet(), Speech.parse(times).keySet());
        for (Saying saying : sayings.values()) {
            byte[] file = files.get(path(saying.id()));
            ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
            String text = new String(file, StandardCharsets.ISO_8859_1);
            double ticks = 20.0 * data.getLong(text.lastIndexOf("OggS") + 6) / data.getInt(text.indexOf("\u0001vorbis") + 12);
            Speech speech = saying.speech();
            assertTrue(speech.end() <= ticks + 1 && speech.end() > ticks - 8, saying.id() + " endet bei " + speech.end() + " statt "
                + ticks + ". Klänge geändert? Dann stimmen.py --eigene ausführen");
            assertEquals(saying.text().contains(Speech.HUST), saying.coughs(), saying.id());
            if (saying.coughs()) {
                assertTrue(speech.talks().contains(speech.cough()), saying.id());
            }
            assertEquals(0, speech.nod(speech.end()), saying.id());
            assertTrue(saying.coughs() || speech.nod(4) > 2 || speech.talks().getFirst().to() <= 4, saying.id());
        }
    }

    @Test
    void packStaysSmall() throws IOException {
        assertTrue(Files.size(ZIP) < MAX_BYTES, "Paket hat " + Files.size(ZIP) + " Bytes");
    }

    /** Clients vergleichen damit, was sie laden. */
    @Test
    void jarKnowsTheHash() throws IOException {
        try (InputStream in = Saying.class.getResourceAsStream("/rauchen/paket.sha1")) {
            assertEquals(VoicePack.sha1(Files.readAllBytes(ZIP)), new String(in.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    private JsonObject json(String name) {
        return JsonParser.parseString(new String(files.get(name), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static String path(String id) {
        return ASSETS + "sounds/rauchen/" + id + ".ogg";
    }
}
