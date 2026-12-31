package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Prüft, dass jeder Spruch im Ressourcenpaket eine Stimme hat und das Paket klein bleibt. */
class VoicePackTest {

    private static final Path PACK = Path.of("ressourcenpaket/paket");
    private static final Path ASSETS = PACK.resolve("assets/serverplugin");
    private static final long MAX_BYTES = 5_000_000;

    @Test
    void everySayingHasItsSound() throws IOException {
        Set<String> ids = ids();
        try (Stream<Path> files = Files.list(ASSETS.resolve("sounds/rauchen"))) {
            assertEquals(ids, files.map(file -> file.getFileName().toString().replace(".ogg", "")).collect(Collectors.toSet()));
        }
        JsonObject sounds = JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"))).getAsJsonObject();
        assertEquals(ids.stream().map(id -> "rauchen." + id).collect(Collectors.toSet()), sounds.keySet());
        for (String id : ids) {
            JsonObject sound = sounds.getAsJsonObject("rauchen." + id);
            assertEquals("serverplugin:rauchen/" + id, sound.getAsJsonArray("sounds").get(0).getAsString());
            assertTrue(sound.has("subtitle"), id);
        }
    }

    /** Stereo hätte im Spiel keinen Raumklang. */
    @Test
    void soundsAreMonoVorbis() throws IOException {
        for (String id : ids()) {
            byte[] file = Files.readAllBytes(ASSETS.resolve("sounds/rauchen/" + id + ".ogg"));
            int head = new String(file, 0, 64, StandardCharsets.ISO_8859_1).indexOf("\u0001vorbis");
            assertTrue(head > 0, id + " ist kein ogg vorbis");
            assertEquals(1, file[head + 11], id + " ist nicht mono");
        }
    }

    @Test
    void packStaysSmall() throws IOException {
        try (Stream<Path> files = Files.walk(PACK)) {
            long bytes = files.filter(Files::isRegularFile).mapToLong(file -> file.toFile().length()).sum();
            assertTrue(bytes < MAX_BYTES, "Paket hat " + bytes + " Bytes");
        }
    }

    private static Set<String> ids() throws IOException {
        try (Stream<String> lines = Files.lines(Path.of("src/main/resources/rauchen/sprueche.csv"))) {
            return lines.filter(line -> !line.isBlank() && !line.startsWith("#")).skip(1)
                .map(line -> line.substring(0, line.indexOf(';'))).collect(Collectors.toSet());
        }
    }
}
