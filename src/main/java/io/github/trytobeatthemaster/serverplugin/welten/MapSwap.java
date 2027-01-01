package io.github.trytobeatthemaster.serverplugin.welten;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Welche Ordner beim Umzug wohin kommen, der Reihe nach. Das steht auf der Platte, bevor der erste sich bewegt: Bleibt der Server
 * mittendrin stehen, führt ihn der nächste Start zu Ende. Ein Schritt ist getan, sobald es sein Ziel gibt, denn vorher ist jedes
 * Ziel frei oder wird von einem früheren Schritt frei gemacht.
 */
record MapSwap(String next, List<Step> steps) {

    record Step(Path from, Path to) {
    }

    /** Schreibt ganz oder gar nicht, auch wenn gleich danach der Strom ausfällt. */
    static void write(Path file, String text) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.createDirectories(file.getParent());
        Files.writeString(temp, text, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE,
            StandardOpenOption.SYNC);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    void save(Path file) throws IOException {
        StringBuilder text = new StringBuilder(next).append('\n');
        steps.forEach(step -> text.append(step.from()).append('\t').append(step.to()).append('\n'));
        write(file, text.toString());
    }

    static MapSwap read(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file);
        List<Step> steps = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] parts = line.split("\t");
            steps.add(new Step(Path.of(parts[0]), Path.of(parts[1])));
        }
        return new MapSwap(lines.getFirst(), steps);
    }

    /** Legt alles aus einem Ordner in einen anderen, bis auf das Gemeinsame. */
    static List<Step> contents(Path from, Path to, Set<String> shared) throws IOException {
        try (Stream<Path> found = Files.list(from)) {
            return found.filter(entry -> !shared.contains(entry.getFileName().toString()))
                .map(entry -> new Step(entry, to.resolve(entry.getFileName()))).toList();
        }
    }

    /** Ob etwas im Weg liegt. Muss vor dem ersten Schritt geprüft sein. */
    void check() throws IOException {
        Set<Path> cleared = new HashSet<>();
        for (Step step : steps) {
            if (Files.exists(step.to()) && !cleared.contains(step.to())) {
                throw new FileAlreadyExistsException(step.to().toString());
            }
            cleared.add(step.from());
        }
    }

    /** Fängt an oder macht weiter. */
    void run() throws IOException {
        for (Step step : steps) {
            if (!Files.exists(step.to())) {
                Files.move(step.from(), step.to());
            }
        }
    }

    void undo() throws IOException {
        for (Step step : steps.reversed()) {
            if (Files.exists(step.to()) && !Files.exists(step.from())) {
                Files.move(step.to(), step.from());
            }
        }
    }
}
