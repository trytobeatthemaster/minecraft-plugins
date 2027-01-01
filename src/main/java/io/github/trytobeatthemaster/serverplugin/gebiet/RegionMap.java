package io.github.trytobeatthemaster.serverplugin.gebiet;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Welcher Chunk zu welchem Gebiet gehört, einmal beim Laden aus gebiete.json gerechnet. Ein Chunk gehört immer ganz zu
 * einem Gebiet, es zählt seine Mitte. So lassen sich später Kartenstücke austauschen, ohne ein offenes Gebiet zu berühren.
 */
final class RegionMap {

    /** Was in keinem Vieleck liegt, falls gebiete.json dafür kein Gebiet nennt. */
    private static final Region FAR_SEA = new Region("weites-meer", "Weites Meer", 99, Access.LOCKED, "", "");
    private static final int MAX_CHUNKS = 4096;
    private static final int MAX_REGIONS = 250;

    /** Name und Ansage einer Etappe, beide dürfen leer sein. */
    record Stage(String name, String opening) {
    }

    record ChunkSpot(int x, int z) {
    }

    private record Outline(int region, double[] x, double[] z) {

        boolean covers(double px, double pz) {
            boolean inside = false;
            for (int i = 0, j = x.length - 1; i < x.length; j = i++) {
                if (z[i] > pz != z[j] > pz && px < (x[j] - x[i]) * (pz - z[i]) / (z[j] - z[i]) + x[i]) {
                    inside = !inside;
                }
            }
            return inside;
        }
    }

    private final List<Region> regions = new ArrayList<>();
    private final Map<Integer, Stage> stages = new TreeMap<>();
    private final int rest;
    private final int minX;
    private final int minZ;
    private final int width;
    private final int depth;
    private final byte[] grid;

    private RegionMap(JsonObject json) {
        List<Outline> outlines = new ArrayList<>();
        for (JsonElement entry : json.getAsJsonArray("gebiete")) {
            JsonObject region = entry.getAsJsonObject();
            String id = text(region, "kennung", "");
            require(id.matches("[a-z0-9][a-z0-9-]*"), "Kennung \"" + id + "\" darf nur aus kleinen Buchstaben, Ziffern und Strichen bestehen");
            require(!id.startsWith("etappe-"), "Kennung " + id + " ist für ganze Etappen reserviert");
            require(find(id) == null, "Kennung " + id + " gibt es doppelt");
            require(region.has("etappe"), "Bei " + id + " fehlt die Etappe");
            regions.add(new Region(id, text(region, "name", id), region.get("etappe").getAsInt(),
                Access.of(text(region, "zustand", Access.LOCKED.key)), text(region, "oeffnung", ""), text(region, "hinweis", "")));
            if (region.has("vieleck")) {
                outlines(id, regions.size() - 1, region.getAsJsonArray("vieleck"), outlines);
            }
        }
        if (json.has("etappen")) {
            for (JsonElement entry : json.getAsJsonArray("etappen")) {
                JsonObject stage = entry.getAsJsonObject();
                stages.put(stage.get("nummer").getAsInt(), new Stage(text(stage, "name", ""), text(stage, "oeffnung", "")));
            }
        }
        String other = text(json, "rest", "");
        if (other.isEmpty()) {
            require(find(FAR_SEA.id()) == null, "Kennung " + FAR_SEA.id() + " geht nur zusammen mit \"rest\"");
            regions.add(FAR_SEA);
            rest = regions.size() - 1;
        } else {
            require(find(other) != null, "\"rest\" nennt das unbekannte Gebiet " + other);
            rest = regions.indexOf(find(other));
        }
        require(regions.size() <= MAX_REGIONS, "Mehr als " + MAX_REGIONS + " Gebiete");

        double west = Double.MAX_VALUE;
        double north = Double.MAX_VALUE;
        double east = -Double.MAX_VALUE;
        double south = -Double.MAX_VALUE;
        for (Outline outline : outlines) {
            for (int i = 0; i < outline.x().length; i++) {
                west = Math.min(west, outline.x()[i]);
                east = Math.max(east, outline.x()[i]);
                north = Math.min(north, outline.z()[i]);
                south = Math.max(south, outline.z()[i]);
            }
        }
        require(!outlines.isEmpty(), "Kein Gebiet hat ein Vieleck");
        // Ein Rand von einem Chunk, damit das Gebiet ringsum bei der Suche mitzählt
        minX = Math.floorDiv((int) Math.floor(west), 16) - 1;
        minZ = Math.floorDiv((int) Math.floor(north), 16) - 1;
        width = Math.floorDiv((int) Math.ceil(east), 16) + 2 - minX;
        depth = Math.floorDiv((int) Math.ceil(south), 16) + 2 - minZ;
        require(width <= MAX_CHUNKS && depth <= MAX_CHUNKS, "Die Gebiete reichen zu weit");
        grid = new byte[width * depth];
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                grid[z * width + x] = (byte) region(outlines, (minX + x) * 16 + 8, (minZ + z) * 16 + 8);
            }
        }
    }

    /** Fehler in der Datei kommen als IllegalArgumentException mit einem Satz, der sagt, was falsch ist. */
    static RegionMap parse(String json) {
        try {
            return new RegionMap(JsonParser.parseString(json).getAsJsonObject());
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("gebiete.json ist falsch aufgebaut: " + e.getMessage(), e);
        }
    }

    private static void outlines(String id, int region, JsonArray points, List<Outline> into) {
        require(!points.isEmpty(), "Das Vieleck von " + id + " ist leer");
        // Mehrere getrennte Teile, etwa Inseln, sind eine Liste von Vielecken
        if (points.get(0).getAsJsonArray().get(0).isJsonArray()) {
            points.forEach(part -> outlines(id, region, part.getAsJsonArray(), into));
            return;
        }
        require(points.size() >= 3, "Das Vieleck von " + id + " braucht mindestens drei Punkte");
        double[] x = new double[points.size()];
        double[] z = new double[points.size()];
        for (int i = 0; i < x.length; i++) {
            JsonArray point = points.get(i).getAsJsonArray();
            x[i] = point.get(0).getAsDouble();
            z[i] = point.get(1).getAsDouble();
            require(Math.abs(x[i]) < 30_000_000 && Math.abs(z[i]) < 30_000_000, "Ein Punkt von " + id + " liegt außerhalb der Welt");
        }
        into.add(new Outline(region, x, z));
    }

    /** Überlappen sich zwei Vielecke, gilt das erste. */
    private int region(List<Outline> outlines, double x, double z) {
        for (Outline outline : outlines) {
            if (outline.covers(x, z)) {
                return outline.region();
            }
        }
        return rest;
    }

    List<Region> regions() {
        return regions;
    }

    Region find(String id) {
        return regions.stream().filter(region -> region.id().equals(id)).findFirst().orElse(null);
    }

    Stage stage(int number) {
        return stages.getOrDefault(number, new Stage("", ""));
    }

    /** Stelle in {@link #regions()}, ohne etwas anzulegen: Das läuft bei jedem Block, der sich ändert. */
    int indexAt(int chunkX, int chunkZ) {
        int x = chunkX - minX;
        int z = chunkZ - minZ;
        return x < 0 || z < 0 || x >= width || z >= depth ? rest : grid[z * width + x] & 0xFF;
    }

    /** Zahl der Chunks. Beim Gebiet ringsum zählt nur, was zwischen den anderen liegt. */
    int size(Region region) {
        int index = regions.indexOf(region);
        int count = 0;
        for (byte cell : grid) {
            if ((cell & 0xFF) == index) {
                count++;
            }
        }
        return count;
    }

    /** Der nächste Chunk in einem Gebiet, das wanted erfüllt, an einem Platz, den allowed erlaubt. Null, wenn es keinen gibt. */
    ChunkSpot nearest(int chunkX, int chunkZ, Predicate<Region> wanted, Predicate<ChunkSpot> allowed) {
        boolean[] fits = new boolean[regions.size()];
        for (int i = 0; i < fits.length; i++) {
            fits[i] = wanted.test(regions.get(i));
        }
        ChunkSpot best = null;
        long distance = Long.MAX_VALUE;
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                if (!fits[grid[z * width + x] & 0xFF]) {
                    continue;
                }
                long dx = minX + x - (long) chunkX;
                long dz = minZ + z - (long) chunkZ;
                if (dx * dx + dz * dz < distance && allowed.test(new ChunkSpot(minX + x, minZ + z))) {
                    distance = dx * dx + dz * dz;
                    best = new ChunkSpot(minX + x, minZ + z);
                }
            }
        }
        return best;
    }

    private static String text(JsonObject json, String key, String fallback) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : fallback;
    }

    private static void require(boolean condition, String problem) {
        if (!condition) {
            throw new IllegalArgumentException(problem);
        }
    }
}
