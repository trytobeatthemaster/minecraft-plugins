package io.github.trytobeatthemaster.serverplugin.weihnachten;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Landschaften und Bauwerke einer gestalteten Karte. Sie stehen, wo karte.json sie will, nicht wo der Seed sie hinwürfelt. */
record Layout(List<ZoneMap.Center> zones, List<Place> places) {

    static final Layout EMPTY = new Layout(List.of(), List.of());

    /** Ein Bauwerk steht in der Mitte des Chunks, in dem der Punkt liegt. turn: Vierteldrehungen. */
    record Place(String id, int x, int z, int turn) {

        int chunkX() {
            return x >> 4;
        }

        int chunkZ() {
            return z >> 4;
        }
    }

    static Layout read(Path file) throws IOException {
        JsonObject card = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        List<ZoneMap.Center> zones = new ArrayList<>();
        for (JsonObject entry : list(card, "landschaften")) {
            zones.add(new ZoneMap.Center(Zone.valueOf(entry.get("art").getAsString()), entry.get("x").getAsInt(), entry.get("z").getAsInt(),
                entry.get("radius").getAsDouble(), entry.has("form") ? entry.get("form").getAsDouble() : 0));
        }
        List<Place> places = new ArrayList<>();
        for (JsonObject entry : list(card, "weihnachten")) {
            places.add(new Place(entry.get("art").getAsString(), entry.get("x").getAsInt(), entry.get("z").getAsInt(),
                entry.has("drehung") ? entry.get("drehung").getAsInt() : 0));
        }
        return new Layout(List.copyOf(zones), List.copyOf(places));
    }

    private static List<JsonObject> list(JsonObject card, String name) {
        JsonArray array = card.has(name) ? card.getAsJsonArray(name) : new JsonArray();
        return array.asList().stream().map(element -> element.getAsJsonObject()).toList();
    }

    Place placeIn(int chunkX, int chunkZ) {
        return places.stream().filter(place -> place.chunkX() == chunkX && place.chunkZ() == chunkZ).findFirst().orElse(null);
    }

    /** Ob die Spalte zum Bauplatz eines Bauwerks gehört. */
    boolean isSite(int x, int z, int reach) {
        for (Place place : places) {
            if (Math.abs(place.chunkX() * 16 + 8 - x) <= reach && Math.abs(place.chunkZ() * 16 + 8 - z) <= reach) {
                return true;
            }
        }
        return false;
    }
}
