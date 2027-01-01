package io.github.trytobeatthemaster.serverplugin.welten;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Eigene Klimagebiete der Insel als Datenpaket. In klima.json steht nur, wovon ein Gebiet abstammt und was anders ist, der
 * Rest kommt aus den Daten des laufenden Spiels. Kommt ohne Bukkit aus und
 * lässt sich deshalb testen.
 */
public final class ClimatePack {

    /** Ordnername in {@code datapacks}, für den Server heißt das Paket {@code file/inselklima}. */
    public static final String FOLDER = "inselklima";
    private static final String BIOMES = "worldgen/biome/";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final JsonObject table;
    private final String namespace;

    private ClimatePack(JsonObject table) {
        this.table = table;
        namespace = table.get("namensraum").getAsString();
    }

    public static ClimatePack read() {
        try (InputStream in = ClimatePack.class.getResourceAsStream("/klima.json")) {
            return parse(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static ClimatePack parse(java.io.Reader text) {
        return new ClimatePack(JsonParser.parseReader(text).getAsJsonObject());
    }

    /** Alle eigenen Gebiete mit Namensraum, dazu das Biom des Spiels, von dem jedes abstammt. */
    public Map<String, String> parents() {
        Map<String, String> result = new TreeMap<>();
        table.getAsJsonObject("klima").entrySet()
            .forEach(entry -> result.put(namespace + ":" + entry.getKey(), entry.getValue().getAsJsonObject().get("wie").getAsString()));
        return result;
    }

    /** Erst laden, wenn jemand fragt, das Einlesen selbst braucht die Tabelle nicht. */
    private static final class Known {

        private static final Map<String, String> PARENTS = read().parents();
    }

    /** Name des Bioms im Spiel ohne Namensraum, für unsere Gebiete der ihres Vorbilds. So gelten Regeln für Biome auch dort. */
    public static String familiar(String biome) {
        String parent = Known.PARENTS.get(biome);
        return parent != null ? parent : biome.substring(biome.indexOf(':') + 1);
    }

    /** Kleidung der Dorfbewohner, die hier geboren werden, null außerhalb unserer Gebiete. Das Spiel kennt dafür nur seine eigenen Biome. */
    public String people(String biome) {
        JsonElement climate = biome.startsWith(namespace + ":") ? table.getAsJsonObject("klima").get(biome.substring(namespace.length() + 1)) : null;
        return climate == null ? null : climate.getAsJsonObject().get("volk").getAsString();
    }

    /** Der Ordner {@code data} in der Jar des Spiels. server ist irgendeine Klasse des Servers. */
    public static Path gameData(Class<?> server) throws IOException {
        try {
            URI jar = server.getClassLoader().getResource("data/minecraft/" + BIOMES + "plains.json").toURI();
            FileSystem files;
            try {
                files = FileSystems.newFileSystem(jar, Map.of());
            } catch (FileSystemAlreadyExistsException e) {
                files = FileSystems.getFileSystem(jar);
            }
            return files.getPath("data", "minecraft");
        } catch (URISyntaxException e) {
            throw new IOException(e);
        }
    }

    /** Fassung der Datenpakete, die dieses Spiel versteht. */
    public static int gameFormat(Path game) throws IOException {
        Path root = game.toAbsolutePath().getParent().getParent();
        return json(root.resolve("version.json")).getAsJsonObject("pack_version").get("data_major").getAsInt();
    }

    /**
     * Schreibt das Paket, wenn es noch nicht genau so da liegt. Der Server liest es erst beim nächsten Start.
     *
     * @param rules auch die Regeln für den Boden. Sie gelten nur für neues Gelände, das gibt es auf der fertigen Insel nicht
     * @return ob sich etwas geändert hat
     */
    public boolean write(Path game, int format, Path target, boolean rules) throws IOException {
        // Alles liegt in einer Überlagerung nur für diese Fassung. Nach einem Versionswechsel ist das Paket dann leer, statt
        // mit veralteten Angaben den Start des Servers zu verhindern, und wird neu geschrieben
        String layer = "fassung-" + format;
        Map<String, String> files = new TreeMap<>();
        files.put("pack.mcmeta", GSON.toJson(description(layer, format)));
        build(game, rules).forEach((name, content) -> files.put(layer + "/data/" + name, GSON.toJson(content)));
        if (files.equals(existing(target))) {
            return false;
        }
        WorldCopy.delete(target);
        for (Map.Entry<String, String> file : files.entrySet()) {
            Path path = target.resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue());
        }
        return true;
    }

    private static Map<String, String> existing(Path folder) throws IOException {
        Map<String, String> found = new TreeMap<>();
        if (Files.isDirectory(folder)) {
            for (Path file : tree(folder)) {
                found.put(folder.relativize(file).toString().replace('\\', '/'), Files.readString(file));
            }
        }
        return found;
    }

    private static JsonObject description(String layer, int format) {
        JsonObject pack = new JsonObject();
        pack.addProperty("description", "Klimagebiete der Insel, schreibt das ServerPlugin");
        pack.addProperty("min_format", format);
        pack.addProperty("max_format", 9999);
        JsonObject entry = new JsonObject();
        entry.addProperty("directory", layer);
        entry.addProperty("min_format", format);
        entry.addProperty("max_format", format);
        JsonArray entries = new JsonArray();
        entries.add(entry);
        JsonObject overlays = new JsonObject();
        overlays.add("entries", entries);
        JsonObject result = new JsonObject();
        result.add("pack", pack);
        result.add("overlays", overlays);
        return result;
    }

    // ------------------------------------------------------------------ Inhalt

    Map<String, JsonElement> build(Path game, boolean rules) throws IOException {
        Map<String, JsonElement> files = new TreeMap<>();
        Map<String, List<String>> children = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : table.getAsJsonObject("klima").entrySet()) {
            JsonObject climate = entry.getValue().getAsJsonObject();
            String parent = climate.get("wie").getAsString();
            children.computeIfAbsent("minecraft:" + parent, any -> new ArrayList<>()).add(namespace + ":" + entry.getKey());
            files.put(namespace + "/" + BIOMES + entry.getKey() + ".json", biome(json(game.resolve(BIOMES + parent + ".json")), climate));
        }
        for (Path file : tree(game.resolve("tags/worldgen/biome"))) {
            JsonArray more = new JsonArray();
            for (JsonElement value : json(file).getAsJsonArray("values")) {
                String name = value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString();
                children.getOrDefault(name, List.of()).forEach(more::add);
            }
            if (!more.isEmpty()) {
                JsonObject tag = new JsonObject();
                tag.add("values", more);
                files.put("minecraft/" + game.relativize(file), tag);
            }
        }
        // Fellfarben und Böden nennen Biome teils einzeln statt über Gruppen
        List<Path> named = new ArrayList<>(tree(game.resolve("wolf_variant")));
        if (rules) {
            named.addAll(tree(game.resolve("worldgen/material_rule/overworld")));
        }
        for (Path file : named) {
            JsonObject content = json(file);
            if (extend(content, children)) {
                files.put("minecraft/" + game.relativize(file), content);
            }
        }
        return files;
    }

    private JsonObject biome(JsonObject biome, JsonObject climate) {
        JsonObject attributes = biome.getAsJsonObject("attributes");
        for (Map.Entry<String, JsonElement> value : table.getAsJsonObject("himmel").getAsJsonObject(climate.get("himmel").getAsString()).entrySet()) {
            if (value.getKey().equals("teilchen")) {
                attributes.add("minecraft:visual/ambient_particles", particles(value.getValue().getAsJsonObject()));
            } else {
                attributes.add("minecraft:visual/" + value.getKey(), value.getValue());
            }
        }
        JsonObject effects = biome.getAsJsonObject("effects");
        copy(climate, "wasser", effects, "water_color");
        copy(climate, "gras", effects, "grass_color");
        copy(climate, "laub", effects, "foliage_color");
        copy(climate, "temperatur", biome, "temperature");
        copy(climate, "niederschlag", biome, "has_precipitation");
        if (climate.has("ohne")) {
            Pattern unwanted = Pattern.compile(climate.get("ohne").getAsString());
            // Nur weglassen, nie umstellen: Die Reihenfolge muss in allen Biomen dieselbe sein
            for (JsonElement step : biome.getAsJsonArray("features")) {
                step.getAsJsonArray().asList().removeIf(name -> unwanted.matcher(name.getAsString().replace("minecraft:", "")).find());
            }
        }
        if (climate.has("tiere")) {
            JsonObject spawns = attributes.getAsJsonObject("minecraft:gameplay/natural_mob_spawns").getAsJsonObject("argument")
                .getAsJsonObject("spawns_by_category");
            climate.getAsJsonObject("tiere").entrySet().forEach(group -> spawns.add(group.getKey(), animals(group.getValue().getAsJsonArray())));
        }
        return biome;
    }

    private static void copy(JsonObject from, String name, JsonObject to, String key) {
        if (from.has(name)) {
            to.add(key, from.get(name));
        }
    }

    private static JsonObject particles(JsonObject wanted) {
        JsonArray list = new JsonArray();
        wanted.entrySet().forEach(entry -> {
            JsonObject type = new JsonObject();
            type.addProperty("type", "minecraft:" + entry.getKey());
            JsonObject particle = new JsonObject();
            particle.add("particle", type);
            particle.add("probability", entry.getValue());
            list.add(particle);
        });
        JsonObject result = new JsonObject();
        result.add("argument", list);
        result.addProperty("modifier", "append");
        return result;
    }

    /** Aus {@code ["wolf", Gewicht, von, bis]}. */
    private static JsonArray animals(JsonArray wanted) {
        JsonArray result = new JsonArray();
        for (JsonElement element : wanted) {
            JsonArray entry = element.getAsJsonArray();
            JsonObject count = new JsonObject();
            count.addProperty("type", "minecraft:uniform");
            count.add("min_inclusive", entry.get(2));
            count.add("max_inclusive", entry.get(3));
            JsonObject animal = new JsonObject();
            animal.addProperty("type", "minecraft:" + entry.get(0).getAsString());
            animal.add("weight", entry.get(1));
            animal.add("count", count);
            result.add(animal);
        }
        return result;
    }

    /** Wo ein Biom des Spiels einzeln genannt ist, gelten danach auch seine Abkömmlinge. */
    private static boolean extend(JsonElement element, Map<String, List<String>> children) {
        boolean changed = false;
        if (element.isJsonArray()) {
            for (JsonElement part : element.getAsJsonArray()) {
                changed |= extend(part, children);
            }
        } else if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                if (entry.getKey().equals("biomes") || entry.getKey().equals("biome_is")) {
                    JsonArray all = new JsonArray();
                    List<JsonElement> old = entry.getValue().isJsonArray() ? entry.getValue().getAsJsonArray().asList() : List.of(entry.getValue());
                    old.forEach(all::add);
                    old.forEach(name -> children.getOrDefault(name.getAsString(), List.of()).forEach(child -> all.add(new JsonPrimitive(child))));
                    if (all.size() > old.size()) {
                        entry.setValue(all);
                        changed = true;
                    }
                } else {
                    changed |= extend(entry.getValue(), children);
                }
            }
        }
        return changed;
    }

    private static List<Path> tree(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> found = Files.walk(folder)) {
            return found.filter(Files::isRegularFile).sorted().toList();
        }
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
