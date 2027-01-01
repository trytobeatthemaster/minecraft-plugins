package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Treasure;
import java.io.ByteArrayInputStream;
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
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.junit.jupiter.api.Test;

/** Prüft die eingecheckte Zip: So bekommen die Spieler sie. */
class VoicePackTest {

    private static final Path PACK = Path.of("ressourcenpaket/paket");
    private static final Path ZIP = Path.of("ressourcenpaket/Raucherpause.zip");
    private static final String ASSETS = "assets/serverplugin/";
    private static final String ITEMS = "assets/minecraft/items/";
    private static final String SKY = "assets/minecraft/textures/environment/";
    private static final String MOON = SKY + "celestial/moon/";
    private static final List<String> PHASES = List.of("full_moon", "waning_gibbous", "third_quarter", "waning_crescent",
        "new_moon", "waxing_crescent", "first_quarter", "waxing_gibbous");
    private static final Set<String> HANDHELD = Set.of("schneeschippe", "nussknacker_saebel", "zuckerstange");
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
            String help = "Paket geändert? Dann gradle ressourcenpaket ausführen und die Zip mit einchecken";
            assertEquals(sources.stream().map(path -> PACK.relativize(path).toString().replace('\\', '/')).collect(Collectors.toSet()),
                files.keySet(), help);
            for (Path source : sources) {
                assertArrayEquals(Files.readAllBytes(source),
                    files.get(PACK.relativize(source).toString().replace('\\', '/')), source + ": " + help);
            }
        }
    }

    private static Set<String> models() {
        Set<String> ids = new HashSet<>(List.of("glutwein_becher", "heisser_kakao", "zigarette", "zigarettenschachtel"));
        for (Treasure treasure : Treasure.values()) {
            ids.add(treasure.id());
        }
        return ids;
    }

    private static String item(Treasure treasure) {
        return ITEMS + treasure.material().getKey().getKey() + ".json";
    }

    /** Minecraft nimmt nur diese Zeichen. Jede Datei braucht einen Zweck. */
    @Test
    void layoutIsRight() {
        assertTrue(files.keySet().stream().allMatch(name -> name.matches("[a-z0-9_./-]+")));
        Set<String> expected = Stream.concat(Stream.of("pack.mcmeta", ASSETS + "sounds.json"),
            sayings.keySet().stream().map(VoicePackTest::path)).collect(Collectors.toSet());
        for (String id : models()) {
            expected.add(ASSETS + "models/item/" + id + ".json");
            expected.add(ASSETS + "textures/item/" + id + ".png");
        }
        for (Treasure treasure : Treasure.values()) {
            expected.add(item(treasure));
        }
        expected.addAll(List.of(ITEMS + "potion.json", ITEMS + "end_rod.json", ITEMS + "red_shulker_box.json"));
        expected.addAll(List.of(SKY + "clouds.png", SKY + "rain.png", SKY + "snow.png", SKY + "celestial/sun.png"));
        PHASES.forEach(phase -> expected.add(MOON + phase + ".png"));
        assertEquals(expected, files.keySet());
        JsonObject pack = json("pack.mcmeta").getAsJsonObject("pack");
        assertTrue(pack.has("description"));
        for (String format : List.of("min_format", "max_format")) {
            assertEquals(List.of(97, 1), pack.getAsJsonArray(format).asList().stream().map(part -> part.getAsInt()).toList());
        }
    }

    @Test
    void texturesHaveVanillaSizes() throws IOException {
        png(SKY + "clouds.png", 256, 256);
        png(SKY + "rain.png", 64, 256);
        png(SKY + "snow.png", 64, 256);
        png(SKY + "celestial/sun.png", 32, 32);
        for (String phase : PHASES) {
            png(MOON + phase + ".png", 32, 32);
        }
        for (String id : models()) {
            png(ASSETS + "textures/item/" + id + ".png", 16, 16);
        }
    }

    private void png(String path, int width, int height) throws IOException {
        byte[] data = files.get(path);
        assertNotNull(data, path);
        assertEquals(0x89504e470d0a1a0aL, ByteBuffer.wrap(data).getLong(), path);
        var image = ImageIO.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(data)));
        assertNotNull(image, path);
        assertEquals(width, image.getWidth(), path);
        assertEquals(height, image.getHeight(), path);
    }

    @Test
    void modelsUseTheirTextures() {
        for (String id : models()) {
            JsonObject model = json(ASSETS + "models/item/" + id + ".json");
            assertEquals("minecraft:item/" + (HANDHELD.contains(id) ? "handheld" : "generated"),
                model.get("parent").getAsString(), id);
            assertEquals("serverplugin:item/" + id, model.getAsJsonObject("textures").get("layer0").getAsString(), id);
        }
        files.keySet().stream().filter(name -> name.startsWith(ITEMS) || name.startsWith(ASSETS + "models/"))
            .forEach(name -> references(json(name), false));
    }

    private void references(JsonElement part, boolean texture) {
        if (part.isJsonObject()) {
            part.getAsJsonObject().entrySet().forEach(entry ->
                references(entry.getValue(), texture || entry.getKey().equals("textures")));
        } else if (part.isJsonArray()) {
            part.getAsJsonArray().forEach(child -> references(child, texture));
        } else if (part.isJsonPrimitive() && part.getAsString().startsWith("serverplugin:")) {
            String name = part.getAsString().substring("serverplugin:".length());
            String path = ASSETS + (texture ? "textures/" + name + ".png" : "models/" + name + ".json");
            assertTrue(files.containsKey(path), path);
        }
    }

    @Test
    void everyTreasureSelectsItsModel() {
        for (Treasure treasure : Treasure.values()) {
            String id = treasure.id();
            JsonObject select = json(item(treasure)).getAsJsonObject("model");
            assertEquals("minecraft:select", select.get("type").getAsString(), id);
            assertEquals("minecraft:custom_model_data", select.get("property").getAsString(), id);
            assertEquals(0, select.get("index").getAsInt(), id);
            assertNotNull(select.getAsJsonObject("fallback"), id);
            var matches = select.getAsJsonArray("cases").asList().stream().map(JsonElement::getAsJsonObject)
                .filter(entry -> id.equals(entry.get("when").getAsString())).toList();
            assertEquals(1, matches.size(), id);
            model(matches.getFirst().getAsJsonObject("model"), id);
        }
    }

    @Test
    void drinksAndCigarettesUseBukkitValues() {
        JsonObject potion = json(ITEMS + "potion.json").getAsJsonObject("model").getAsJsonObject("fallback");
        potion = condition(potion, "markt_getraenk", new JsonPrimitive("gluehwein"), "glutwein_becher");
        potion = condition(potion, "markt_getraenk", new JsonPrimitive("kakao"), "heisser_kakao");
        assertEquals("minecraft:item/potion", potion.get("model").getAsString());
        assertEquals("minecraft:potion", potion.getAsJsonArray("tints").get(0).getAsJsonObject().get("type").getAsString());

        JsonObject rod = json(ITEMS + "end_rod.json").getAsJsonObject("model");
        assertEquals("minecraft:select", rod.get("type").getAsString());
        assertEquals("minecraft:display_context", rod.get("property").getAsString());
        assertEquals(1, rod.getAsJsonArray("cases").size());
        JsonObject flat = rod.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertEquals(Set.of("gui", "ground", "fixed", "on_shelf"), flat.getAsJsonArray("when").asList().stream()
            .map(JsonElement::getAsString).collect(Collectors.toSet()));
        JsonObject cigarette = flat.getAsJsonObject("model");
        for (int draws = 1; draws <= Cigarettes.DRAWS; draws++) {
            cigarette = condition(cigarette, "zigarette", new JsonPrimitive(draws), "zigarette");
        }
        assertEquals("minecraft:block/end_rod", cigarette.get("model").getAsString());
        assertEquals(cigarette, rod.getAsJsonObject("fallback"));

        JsonObject box = json(ITEMS + "red_shulker_box.json").getAsJsonObject("model");
        for (int left = 1; left <= Cigarettes.PER_PACK; left++) {
            box = condition(box, "zigarettenschachtel", new JsonPrimitive(left), "zigarettenschachtel");
        }
        assertEquals("minecraft:special", box.get("type").getAsString());
        assertEquals("minecraft:item/red_shulker_box", box.get("base").getAsString());
    }

    private static JsonObject condition(JsonObject branch, String key, JsonPrimitive value, String id) {
        assertEquals("minecraft:condition", branch.get("type").getAsString(), id);
        assertEquals("minecraft:component", branch.get("property").getAsString(), id);
        assertEquals("minecraft:custom_data", branch.get("predicate").getAsString(), id);
        JsonObject values = new JsonObject();
        values.add("serverplugin:" + key, value);
        JsonObject data = new JsonObject();
        data.add("PublicBukkitValues", values);
        assertEquals(value.isNumber() ? new JsonPrimitive(data.toString()) : data, branch.get("value"), id);
        model(branch.getAsJsonObject("on_true"), id);
        return branch.getAsJsonObject("on_false");
    }

    private static void model(JsonObject branch, String id) {
        assertEquals("minecraft:model", branch.get("type").getAsString(), id);
        assertEquals("serverplugin:item/" + id, branch.get("model").getAsString(), id);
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
