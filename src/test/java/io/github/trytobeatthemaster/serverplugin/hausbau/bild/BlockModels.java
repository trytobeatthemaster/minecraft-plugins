package io.github.trytobeatthemaster.serverplugin.hausbau.bild;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Liest Formen und Texturen der Blöcke aus einer client.jar, die der Aufrufer selbst mitbringt. Nichts daraus kommt
 * ins Repo oder in die Jar. Unbekannte Blöcke und Zustände sind ein Fehler, so fällt jeder Tippfehler auf.
 */
final class BlockModels implements AutoCloseable {

    /** Eine Fläche, Ecken im Uhrzeigersinn von außen, Maße in Blöcken. */
    record Face(double[][] corners, double[][] uv, Texture texture, double[] normal, int tint, boolean shaded) {
    }

    record Texture(int width, int height, int[] pixels) {
    }

    /** box: je sechs Werte von/bis für Schatten. */
    record Model(List<Face> faces, List<double[]> boxes, boolean cube) {
    }

    private static final Map<String, int[]> SIDES = Map.of("down", new int[] {0, -1, 0}, "up", new int[] {0, 1, 0},
        "north", new int[] {0, 0, -1}, "south", new int[] {0, 0, 1}, "west", new int[] {-1, 0, 0}, "east", new int[] {1, 0, 0});

    private final ZipFile jar;
    private final Map<String, JsonObject> files = new HashMap<>();
    private final Map<String, Texture> textures = new HashMap<>();
    private final Map<String, Model> models = new HashMap<>();

    BlockModels(Path clientJar) throws IOException {
        jar = new ZipFile(clientJar.toFile());
    }

    @Override
    public void close() throws IOException {
        jar.close();
    }

    Model model(String state) {
        return models.computeIfAbsent(state, this::load);
    }

    private Model load(String state) {
        int bracket = state.indexOf('[');
        String id = bracket < 0 ? state : state.substring(0, bracket);
        Map<String, String> wanted = new TreeMap<>();
        if (bracket >= 0) {
            for (String pair : state.substring(bracket + 1, state.length() - 1).split(",")) {
                String[] sides = pair.split("=");
                wanted.put(sides[0], sides[1]);
            }
        }
        JsonObject file = json("blockstates/" + id);
        List<Face> faces = new ArrayList<>();
        List<double[]> boxes = new ArrayList<>();
        if (file.has("variants")) {
            String best = null;
            int bestMisses = Integer.MAX_VALUE;
            for (String key : file.getAsJsonObject("variants").keySet()) {
                int misses = misses(key, wanted);
                if (misses < bestMisses) {
                    best = key;
                    bestMisses = misses;
                }
            }
            if (best == null) {
                throw new IllegalArgumentException("Zustand passt nicht: " + state);
            }
            add(first(file.getAsJsonObject("variants").get(best)), faces, boxes, id);
        } else {
            for (JsonElement part : file.getAsJsonArray("multipart")) {
                JsonObject object = part.getAsJsonObject();
                if (!object.has("when") || matches(object.getAsJsonObject("when"), wanted)) {
                    add(first(object.get("apply")), faces, boxes, id);
                }
            }
        }
        boolean cube = boxes.stream().anyMatch(box -> box[0] <= 0 && box[1] <= 0 && box[2] <= 0 && box[3] >= 1
            && box[4] >= 1 && box[5] >= 1) && !id.endsWith("_leaves") && !id.endsWith("glass");
        return new Model(faces, boxes, cube);
    }

    /** Fehlende Angaben gelten als Standardwert, falsche schließen die Variante aus. */
    private static int misses(String key, Map<String, String> wanted) {
        if (key.isEmpty()) {
            return 0;
        }
        int misses = 0;
        for (String pair : key.split(",")) {
            String[] sides = pair.split("=");
            String value = wanted.get(sides[0]);
            if (value == null) {
                misses += List.of("false", "straight", "bottom", "0", "1", "north", "y", "lower", "left", "floor", "none")
                    .contains(sides[1]) ? 1 : 3;
            } else if (!value.equals(sides[1])) {
                return Integer.MAX_VALUE;
            }
        }
        return misses;
    }

    private static boolean matches(JsonObject when, Map<String, String> wanted) {
        for (String key : when.keySet()) {
            if (key.equals("OR")) {
                boolean any = false;
                for (JsonElement option : when.getAsJsonArray(key)) {
                    any |= matches(option.getAsJsonObject(), wanted);
                }
                if (!any) {
                    return false;
                }
            } else if (key.equals("AND")) {
                for (JsonElement option : when.getAsJsonArray(key)) {
                    if (!matches(option.getAsJsonObject(), wanted)) {
                        return false;
                    }
                }
            } else if (!List.of(when.get(key).getAsString().split("\\|"))
                .contains(wanted.getOrDefault(key, key.equals("facing") ? "north" : key.equals("up") ? "true" : "false"))) {
                return false;
            }
        }
        return true;
    }

    private static JsonObject first(JsonElement choice) {
        return choice.isJsonArray() ? choice.getAsJsonArray().get(0).getAsJsonObject() : choice.getAsJsonObject();
    }

    private void add(JsonObject variant, List<Face> faces, List<double[]> boxes, String id) {
        int turnX = variant.has("x") ? variant.get("x").getAsInt() : 0;
        int turnY = variant.has("y") ? variant.get("y").getAsInt() : 0;
        boolean lock = variant.has("uvlock") && variant.get("uvlock").getAsBoolean();
        Map<String, String> names = new HashMap<>();
        JsonArray elements = null;
        for (String name = variant.get("model").getAsString(); name != null;) {
            JsonObject model = json("models/" + plain(name));
            if (model.has("textures")) {
                JsonObject own = model.getAsJsonObject("textures");
                for (String key : own.keySet()) {
                    JsonElement value = own.get(key);
                    names.putIfAbsent(key, value.isJsonObject() ? value.getAsJsonObject().get("sprite").getAsString()
                        : value.getAsString());
                }
            }
            if (elements == null && model.has("elements")) {
                elements = model.getAsJsonArray("elements");
            }
            name = model.has("parent") ? model.get("parent").getAsString() : null;
            if (name != null && plain(name).startsWith("builtin")) {
                name = null;
            }
        }
        if (elements == null) {
            return;
        }
        for (JsonElement raw : elements) {
            element(raw.getAsJsonObject(), names, turnX, turnY, lock, faces, boxes, id);
        }
    }

    private void element(JsonObject element, Map<String, String> names, int turnX, int turnY, boolean lock,
                         List<Face> faces, List<double[]> boxes, String id) {
        double[] from = numbers(element.getAsJsonArray("from"));
        double[] to = numbers(element.getAsJsonArray("to"));
        JsonObject rotation = element.has("rotation") ? element.getAsJsonObject("rotation") : null;
        boolean shaded = !element.has("shade") || element.get("shade").getAsBoolean();
        JsonObject sides = element.getAsJsonObject("faces");
        for (String side : sides.keySet()) {
            JsonObject face = sides.getAsJsonObject(side);
            double[][] corners = corners(side, from, to);
            double[] box = face.has("uv") ? numbers(face.getAsJsonArray("uv")) : defaultUv(side, from, to);
            double[][] uv = {{box[0], box[1]}, {box[2], box[1]}, {box[2], box[3]}, {box[0], box[3]}};
            int spin = face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0;
            double[][] spun = new double[4][];
            for (int i = 0; i < 4; i++) {
                spun[i] = uv[(i + 4 - spin) % 4];
            }
            double[] normal = {SIDES.get(side)[0], SIDES.get(side)[1], SIDES.get(side)[2]};
            for (double[] corner : corners) {
                if (rotation != null) {
                    tilt(corner, rotation);
                }
            }
            if (rotation != null) {
                normal = normal(corners);
            }
            for (double[] corner : corners) {
                turn(corner, turnX, turnY, 8);
            }
            turn(normal, turnX, turnY, 0);
            if (lock) {
                spun = lockedUv(corners, normal);
            }
            double[][] scaled = new double[4][];
            for (int i = 0; i < 4; i++) {
                scaled[i] = new double[] {corners[i][0] / 16, corners[i][1] / 16, corners[i][2] / 16};
            }
            String texture = face.get("texture").getAsString();
            while (texture.startsWith("#") || names.containsKey(texture)) {
                texture = names.get(texture.startsWith("#") ? texture.substring(1) : texture);
                if (texture == null) {
                    throw new IllegalArgumentException("Textur fehlt bei " + id);
                }
            }
            faces.add(new Face(scaled, spun, texture(plain(texture)), normal, face.has("tintindex") ? tint(id) : 0xffffff, shaded));
        }
        if (rotation == null) {
            double[] a = from.clone();
            double[] b = to.clone();
            turn(a, turnX, turnY, 8);
            turn(b, turnX, turnY, 8);
            boxes.add(new double[] {Math.min(a[0], b[0]) / 16, Math.min(a[1], b[1]) / 16, Math.min(a[2], b[2]) / 16,
                Math.max(a[0], b[0]) / 16, Math.max(a[1], b[1]) / 16, Math.max(a[2], b[2]) / 16});
        }
    }

    private static int tint(String id) {
        return switch (id) {
            case "spruce_leaves" -> 0x619961;
            case "birch_leaves" -> 0x80a755;
            case "water" -> 0x3f66c4;
            default -> id.endsWith("leaves") || id.equals("vine") ? 0x60a17b : 0x80b497;
        };
    }

    /** Ecken links oben, rechts oben, rechts unten, links unten, wie man die Fläche von außen sieht. */
    private static double[][] corners(String side, double[] a, double[] b) {
        return switch (side) {
            case "north" -> new double[][] {{b[0], b[1], a[2]}, {a[0], b[1], a[2]}, {a[0], a[1], a[2]}, {b[0], a[1], a[2]}};
            case "south" -> new double[][] {{a[0], b[1], b[2]}, {b[0], b[1], b[2]}, {b[0], a[1], b[2]}, {a[0], a[1], b[2]}};
            case "west" -> new double[][] {{a[0], b[1], a[2]}, {a[0], b[1], b[2]}, {a[0], a[1], b[2]}, {a[0], a[1], a[2]}};
            case "east" -> new double[][] {{b[0], b[1], b[2]}, {b[0], b[1], a[2]}, {b[0], a[1], a[2]}, {b[0], a[1], b[2]}};
            case "up" -> new double[][] {{a[0], b[1], a[2]}, {b[0], b[1], a[2]}, {b[0], b[1], b[2]}, {a[0], b[1], b[2]}};
            default -> new double[][] {{a[0], a[1], b[2]}, {b[0], a[1], b[2]}, {b[0], a[1], a[2]}, {a[0], a[1], a[2]}};
        };
    }

    private static double[] defaultUv(String side, double[] a, double[] b) {
        return switch (side) {
            case "north" -> new double[] {16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]};
            case "south" -> new double[] {a[0], 16 - b[1], b[0], 16 - a[1]};
            case "west" -> new double[] {a[2], 16 - b[1], b[2], 16 - a[1]};
            case "east" -> new double[] {16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]};
            case "up" -> new double[] {a[0], a[2], b[0], b[2]};
            default -> new double[] {a[0], 16 - b[2], b[0], 16 - a[2]};
        };
    }

    private static double[][] lockedUv(double[][] corners, double[] normal) {
        double[][] uv = new double[4][];
        for (int i = 0; i < 4; i++) {
            double[] c = corners[i];
            uv[i] = normal[1] > 0.5 ? new double[] {c[0], c[2]} : normal[1] < -0.5 ? new double[] {c[0], 16 - c[2]}
                : normal[2] < -0.5 ? new double[] {16 - c[0], 16 - c[1]} : normal[2] > 0.5 ? new double[] {c[0], 16 - c[1]}
                : normal[0] < -0.5 ? new double[] {c[2], 16 - c[1]} : new double[] {16 - c[2], 16 - c[1]};
        }
        return uv;
    }

    private static void tilt(double[] corner, JsonObject rotation) {
        double[] origin = rotation.has("origin") ? numbers(rotation.getAsJsonArray("origin")) : new double[] {8, 8, 8};
        if (!rotation.has("axis")) {
            return;
        }
        double angle = Math.toRadians(rotation.get("angle").getAsDouble());
        int axis = "xyz".indexOf(rotation.get("axis").getAsString());
        int u = (axis + 1) % 3;
        int v = (axis + 2) % 3;
        double scale = rotation.has("rescale") && rotation.get("rescale").getAsBoolean() ? 1 / Math.cos(angle) : 1;
        double du = (corner[u] - origin[u]) * scale;
        double dv = (corner[v] - origin[v]) * scale;
        corner[u] = origin[u] + du * Math.cos(angle) - dv * Math.sin(angle);
        corner[v] = origin[v] + du * Math.sin(angle) + dv * Math.cos(angle);
    }

    /** Drehung aus der Blockstate-Datei: erst um x, dann um y, von oben gesehen im Uhrzeigersinn. */
    private static void turn(double[] at, int turnX, int turnY, double middle) {
        for (int i = 0; i < turnX / 90; i++) {
            double y = at[1] - middle;
            double z = at[2] - middle;
            at[1] = middle + z;
            at[2] = middle - y;
        }
        for (int i = 0; i < turnY / 90; i++) {
            double x = at[0] - middle;
            double z = at[2] - middle;
            at[0] = middle - z;
            at[2] = middle + x;
        }
    }

    private static double[] normal(double[][] c) {
        double[] a = {c[1][0] - c[0][0], c[1][1] - c[0][1], c[1][2] - c[0][2]};
        double[] b = {c[3][0] - c[0][0], c[3][1] - c[0][1], c[3][2] - c[0][2]};
        double[] n = {b[1] * a[2] - b[2] * a[1], b[2] * a[0] - b[0] * a[2], b[0] * a[1] - b[1] * a[0]};
        double length = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        return new double[] {n[0] / length, n[1] / length, n[2] / length};
    }

    private static double[] numbers(JsonArray array) {
        double[] result = new double[array.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = array.get(i).getAsDouble();
        }
        return result;
    }

    private static String plain(String name) {
        return name.startsWith("minecraft:") ? name.substring(10) : name;
    }

    private Texture texture(String name) {
        return textures.computeIfAbsent(name, key -> {
            try (var in = jar.getInputStream(entry("textures/" + key + ".png"))) {
                BufferedImage image = ImageIO.read(in);
                int width = image.getWidth();
                // Bewegte Texturen: nur das erste Bild
                int height = Math.min(image.getHeight(), width);
                int[] pixels = new int[width * height];
                for (int i = 0; i < pixels.length; i++) {
                    pixels[i] = image.getRGB(i % width, i / width);
                }
                return new Texture(width, height, pixels);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private JsonObject json(String name) {
        return files.computeIfAbsent(name, key -> {
            try (var in = new InputStreamReader(jar.getInputStream(entry(key + ".json")), StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(in).getAsJsonObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private ZipEntry entry(String name) {
        ZipEntry entry = jar.getEntry("assets/minecraft/" + name);
        if (entry == null) {
            throw new IllegalArgumentException("Gibt es nicht: " + name);
        }
        return entry;
    }
}
