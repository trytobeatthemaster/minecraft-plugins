package io.github.trytobeatthemaster.serverplugin.wald;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/**
 * Hochwald der Karte aus {@code waelder.json}, eine gedrehte Ellipse. Ein Förster an der Försterstelle betreut ihn ganz.
 *
 * @param village Siedlung, aus der der Förster kommt
 * @param postX   gewünschter Platz der Försterstelle
 */
record Forest(String name, int x, int z, double radiusX, double radiusZ, double turned, String village, int postX, int postZ) {

    /** So weit innen am Rand liegt die Försterstelle, wenn die Datei keinen Platz nennt. */
    private static final double RIM = 0.9;

    /** Wie weit außen, 1 ist der Rand. */
    double depth(double atX, double atZ) {
        double cos = Math.cos(Math.toRadians(turned));
        double sin = Math.sin(Math.toRadians(turned));
        double u = (atX - x) * cos + (atZ - z) * sin;
        double v = -(atX - x) * sin + (atZ - z) * cos;
        return Math.hypot(u / radiusX, v / radiusZ);
    }

    boolean contains(double atX, double atZ) {
        return depth(atX, atZ) <= 1;
    }

    /**
     * Liest die Hochwälder. {@code "stelle": [x, z]} setzt die Försterstelle, sonst liegt sie an dem Rand, der zum Start
     * zeigt. Ein Wald ohne {@code "foerster"} bekommt keine.
     */
    static List<Forest> read(String json, int spawnX, int spawnZ) {
        List<Forest> forests = new ArrayList<>();
        for (JsonElement element : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("waelder")) {
            JsonObject entry = element.getAsJsonObject();
            if (!entry.has("foerster") || entry.get("foerster").isJsonNull() || entry.get("foerster").getAsString().isBlank()) {
                continue;
            }
            JsonObject outline = entry.getAsJsonObject("umriss");
            Forest forest = new Forest(entry.get("name").getAsString(), entry.get("x").getAsInt(), entry.get("z").getAsInt(),
                outline.get("rx").getAsDouble(), outline.get("rz").getAsDouble(),
                outline.has("dreh") ? outline.get("dreh").getAsDouble() : 0, entry.get("foerster").getAsString(), 0, 0);
            if (forest.radiusX <= 0 || forest.radiusZ <= 0) {
                throw new IllegalArgumentException("Umriss von " + forest.name + " ist leer");
            }
            forests.add(entry.has("stelle")
                ? forest.withPost(entry.getAsJsonArray("stelle").get(0).getAsInt(), entry.getAsJsonArray("stelle").get(1).getAsInt())
                : forest.towards(spawnX, spawnZ));
        }
        return List.copyOf(forests);
    }

    private Forest withPost(int atX, int atZ) {
        return new Forest(name, x, z, radiusX, radiusZ, turned, village, atX, atZ);
    }

    private Forest towards(int spawnX, int spawnZ) {
        double depth = depth(spawnX, spawnZ);
        double share = depth <= RIM ? 1 : RIM / depth;
        return withPost((int) Math.round(x + (spawnX - x) * share), (int) Math.round(z + (spawnZ - z) * share));
    }
}
