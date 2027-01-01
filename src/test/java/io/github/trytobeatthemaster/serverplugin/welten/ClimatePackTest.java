package io.github.trytobeatthemaster.serverplugin.welten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClimatePackTest {

    private static final String TABLE = """
        {"namensraum": "probe",
         "himmel": {"grau": {"sky_color": "#101010", "teilchen": {"white_ash": 0.01}}},
         "klima": {"moor": {"wie": "swamp", "himmel": "grau", "volk": "swamp", "wasser": "#123456", "ohne": "^lake", "tiere":
           {"creature": [["frog", 5, 1, 2]]}}}}""";

    @TempDir
    Path folder;
    private Path game;
    private Path pack;

    @BeforeEach
    void createGame() throws IOException {
        game = folder.resolve("data/minecraft");
        pack = folder.resolve("paket");
        put("worldgen/biome/swamp.json", """
            {"temperature": 0.8, "effects": {"water_color": "#ffffff"}, "features": [["minecraft:lake_lava", "minecraft:ore"], []],
             "attributes": {"minecraft:gameplay/natural_mob_spawns": {"argument": {"spawns_by_category": {"creature": [], "monster": []}}}}}""");
        put("tags/worldgen/biome/is_wet.json", "{\"values\": [\"minecraft:swamp\", \"minecraft:river\"]}");
        put("tags/worldgen/biome/is_hot.json", "{\"values\": [\"minecraft:desert\"]}");
        put("wolf_variant/black.json", "{\"spawn_conditions\": [{\"condition\": {\"biomes\": \"minecraft:swamp\"}}]}");
        put("worldgen/material_rule/overworld/mud.json", "{\"if_true\": {\"biome_is\": [\"minecraft:swamp\"]}}");
    }

    private void put(String name, String content) throws IOException {
        Path file = game.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static ClimatePack pack() {
        return ClimatePack.parse(new StringReader(TABLE));
    }

    @Test
    void takesEverythingNotNamedFromTheParent() throws IOException {
        JsonObject biome = pack().build(game, false).get("probe/worldgen/biome/moor.json").getAsJsonObject();
        assertEquals(0.8, biome.get("temperature").getAsDouble());
        assertEquals("#123456", biome.getAsJsonObject("effects").get("water_color").getAsString());
        assertEquals("#101010", biome.getAsJsonObject("attributes").get("minecraft:visual/sky_color").getAsString());
        assertEquals("[[\"minecraft:ore\"],[]]", biome.get("features").toString());
        JsonObject spawns = biome.getAsJsonObject("attributes").getAsJsonObject("minecraft:gameplay/natural_mob_spawns")
            .getAsJsonObject("argument").getAsJsonObject("spawns_by_category");
        assertEquals("minecraft:frog", spawns.getAsJsonArray("creature").get(0).getAsJsonObject().get("type").getAsString());
        assertTrue(spawns.has("monster"));
    }

    @Test
    void joinsTheGroupsOfTheParent() throws IOException {
        Map<String, JsonElement> files = pack().build(game, false);
        assertEquals("{\"values\":[\"probe:moor\"]}", files.get("minecraft/tags/worldgen/biome/is_wet.json").toString());
        assertNull(files.get("minecraft/tags/worldgen/biome/is_hot.json"));
        assertTrue(files.get("minecraft/wolf_variant/black.json").toString().contains("[\"minecraft:swamp\",\"probe:moor\"]"));
    }

    @Test
    void changesGroundRulesOnlyWhenAsked() throws IOException {
        String rule = "minecraft/worldgen/material_rule/overworld/mud.json";
        assertNull(pack().build(game, false).get(rule));
        assertNotNull(pack().build(game, true).get(rule));
    }

    @Test
    void writesOnlyWhenSomethingChanged() throws IOException {
        assertTrue(pack().write(game, 121, pack, false));
        assertFalse(pack().write(game, 121, pack, false));
        assertTrue(Files.exists(pack.resolve("fassung-121/data/probe/worldgen/biome/moor.json")));
        // Neue Spielfassung: Die alte Überlagerung verschwindet ganz
        assertTrue(pack().write(game, 122, pack, false));
        assertFalse(Files.exists(pack.resolve("fassung-121")));
    }

    @Test
    void dressesVillagersOnlyInOurClimates() {
        assertEquals("swamp", pack().people("probe:moor"));
        assertNull(pack().people("minecraft:swamp"));
        assertNull(pack().people("probe:unbekannt"));
    }

    @Test
    void rulesForOrdinaryBiomesAlsoApplyToOurs() {
        assertEquals("swamp", ClimatePack.familiar("inseln:moor"));
        assertEquals("swamp", ClimatePack.familiar("minecraft:swamp"));
        assertEquals("elsewhere", ClimatePack.familiar("other:elsewhere"));
    }

    /** Ein Tippfehler in der Tabelle würde sonst erst beim Start des Servers auffallen. */
    @Test
    void ownTableIsComplete() throws IOException {
        JsonObject table;
        try (InputStreamReader in = new InputStreamReader(ClimatePack.class.getResourceAsStream("/klima.json"), StandardCharsets.UTF_8)) {
            table = JsonParser.parseReader(in).getAsJsonObject();
        }
        for (Map.Entry<String, JsonElement> entry : table.getAsJsonObject("klima").entrySet()) {
            JsonObject climate = entry.getValue().getAsJsonObject();
            assertTrue(table.getAsJsonObject("himmel").has(climate.get("himmel").getAsString()), entry.getKey());
            assertTrue(climate.has("volk"), entry.getKey());
            // Der Nether bleibt zu, seine Wesen gehören auch nicht ins Schwarze Land
            assertFalse(climate.toString().matches(".*\"(blaze|ghast|magma_cube|zombified_piglin|piglin|hoglin|strider|wither_skeleton)\".*"),
                entry.getKey());
        }
    }
}
