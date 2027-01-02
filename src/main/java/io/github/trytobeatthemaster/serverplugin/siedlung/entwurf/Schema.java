package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Prüft die Form einer Datei gegen ein JSON-Schema aus den Ressourcen. Kennt nur, was unsere Schemas benutzen. Dieselben Dateien
 * gehen später an die KI, deshalb steht die Form nirgends ein zweites Mal im Code.
 */
public final class Schema {

    static final Schema DRAFT = new Schema("stadtentwurf");
    static final Schema AMENDMENT = new Schema("stadtentwurf-nachtrag");

    private final JsonObject root;

    public Schema(String name) {
        try (InputStream in = Schema.class.getResourceAsStream("/siedlung/" + name + ".schema.json")) {
            root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public JsonObject json() {
        return root.deepCopy();
    }

    /** Alle Verstöße, leer wenn die Form stimmt. */
    public List<String> errors(JsonElement element) {
        List<String> errors = new ArrayList<>();
        check(element, root, "", errors);
        return errors;
    }

    private static void check(JsonElement value, JsonObject schema, String path, List<String> errors) {
        if (!isType(value, schema.get("type").getAsString())) {
            errors.add(at(path) + "erwartet " + schema.get("type").getAsString());
            return;
        }
        if (schema.has("const") && !schema.get("const").equals(value)
            || schema.has("enum") && !schema.getAsJsonArray("enum").contains(value)) {
            errors.add(at(path) + "nicht erlaubt: " + shorten(value.getAsString()));
        }
        if (value instanceof JsonArray array && schema.has("items")) {
            for (int i = 0; i < array.size(); i++) {
                check(array.get(i), schema.getAsJsonObject("items"), path + "/" + i, errors);
            }
        }
        if (value instanceof JsonObject object) {
            JsonObject properties = schema.getAsJsonObject("properties");
            for (JsonElement needed : schema.getAsJsonArray("required")) {
                if (!object.has(needed.getAsString())) {
                    errors.add(at(path) + needed.getAsString() + " fehlt");
                }
            }
            object.asMap().forEach((key, child) -> {
                if (properties.has(key)) {
                    check(child, properties.getAsJsonObject(key), path + "/" + key, errors);
                } else {
                    errors.add(at(path) + shorten(key) + " gibt es nicht");
                }
            });
        }
    }

    private static boolean isType(JsonElement value, String type) {
        return switch (type) {
            case "boolean" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean();
            case "object" -> value.isJsonObject();
            case "array" -> value.isJsonArray();
            case "string" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isString();
            // Gson liest auch 1.5 und 1e99 als Zahl
            case "integer" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && value.getAsString().matches("-?[0-9]{1,9}");
            default -> throw new IllegalArgumentException("Unbekannter Typ im Schema: " + type);
        };
    }

    private static String at(String path) {
        return "Form: " + (path.isEmpty() ? "" : path.substring(1) + ": ");
    }

    private static String shorten(String text) {
        return text.length() > 40 ? text.substring(0, 40) : text;
    }
}
