package io.github.trytobeatthemaster.serverplugin.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Ein MCP-Werkzeug. {@code handler} läuft in einem eigenen Thread, nie im Haupt-Thread. */
public record Tool(String name, String title, String description, JsonObject inputSchema, boolean readOnly, Handler handler) {

    @FunctionalInterface
    public interface Handler {
        String call(Args args) throws Exception;
    }

    /** Fehler, den die KI lesen und selbst korrigieren kann. */
    public static final class ToolException extends Exception {
        public ToolException(String message) {
            super(message);
        }
    }

    public JsonObject toJson() {
        JsonObject annotations = new JsonObject();
        annotations.addProperty("readOnlyHint", readOnly);
        annotations.addProperty("destructiveHint", !readOnly);
        annotations.addProperty("openWorldHint", false);

        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("title", title);
        json.addProperty("description", description);
        json.add("inputSchema", inputSchema);
        json.add("annotations", annotations);
        return json;
    }

    /** Baut das JSON-Schema der Parameter. */
    public static final class Schema {
        private final JsonObject properties = new JsonObject();
        private final JsonArray required = new JsonArray();

        public Schema required(String name, String type, String description) {
            required.add(name);
            return optional(name, type, description);
        }

        public Schema optional(String name, String type, String description) {
            JsonObject property = new JsonObject();
            property.addProperty("type", type);
            property.addProperty("description", description);
            properties.add(name, property);
            return this;
        }

        public JsonObject build() {
            JsonObject schema = new JsonObject();
            schema.addProperty("type", "object");
            schema.add("properties", properties);
            schema.add("required", required);
            schema.addProperty("additionalProperties", false);
            return schema;
        }
    }

    /** Typsicherer Zugriff auf die Argumente eines Aufrufs, {@code caller} ist der Name zum Schlüssel. */
    public record Args(JsonObject json, String caller) {

        public String string(String name) throws ToolException {
            String value = string(name, null);
            if (value == null || value.isBlank()) {
                throw new ToolException("Parameter \"" + name + "\" fehlt.");
            }
            return value;
        }

        public String string(String name, String fallback) throws ToolException {
            if (!json.has(name) || json.get(name).isJsonNull()) {
                return fallback;
            }
            if (json.get(name).isJsonPrimitive()) {
                return json.get(name).getAsString();
            }
            throw new ToolException("Parameter \"" + name + "\" muss Text sein.");
        }

        public long integer(String name) throws ToolException {
            string(name);
            return integer(name, 0);
        }

        public long integer(String name, long fallback) throws ToolException {
            String value = string(name, null);
            if (value == null) {
                return fallback;
            }
            try {
                return json.get(name).getAsBigDecimal().longValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new ToolException("Parameter \"" + name + "\" muss eine ganze Zahl sein.");
            }
        }
    }
}
