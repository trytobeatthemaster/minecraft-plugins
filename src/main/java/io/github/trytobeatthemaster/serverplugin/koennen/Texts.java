package io.github.trytobeatthemaster.serverplugin.koennen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class Texts {
    static final List<String> LETTERS = read("briefe");
    private static final Map<String, String> LINES = read("texte").stream().map(line -> line.split("=", 2))
        .collect(Collectors.toUnmodifiableMap(pair -> pair[0], pair -> pair[1]));

    private Texts() { }

    private static List<String> read(String file) {
        try (var input = Texts.class.getResourceAsStream("/koennen/" + file + ".txt")) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines()
                .filter(line -> !line.isBlank() && !line.startsWith("#")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String get(String key) {
        return java.util.Objects.requireNonNull(LINES.get(key), key);
    }
}
