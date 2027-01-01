package io.github.trytobeatthemaster.serverplugin.welten;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/** Kopiert die Karte einer laufenden Welt. Läuft außerhalb des Haupt-Threads. */
final class WorldCopy {

    /** Blöcke, Entities und Dorfdaten. Der Rest gehört zur Welt selbst, etwa ihre eindeutige ID. */
    private static final List<String> PARTS = List.of("region", "entities", "poi");
    /** Startpunkt, Seed, Grenze und Regeln. Ohne sie sucht der Server im Haupt-Thread lange nach einem Startpunkt. */
    private static final List<String> SETTINGS = List.of("data/paper/level_overrides.dat", "data/minecraft/world_gen_settings.dat",
        "data/minecraft/world_border.dat", "data/minecraft/game_rules.dat");
    private static final int ATTEMPTS = 10;
    /** So viel bleibt danach mindestens frei. */
    private static final long RESERVE = 1L << 30;

    private WorldCopy() {
    }

    static List<Path> files(Path source) throws IOException {
        List<Path> files = new ArrayList<>();
        for (String part : PARTS) {
            if (Files.isDirectory(source.resolve(part))) {
                try (Stream<Path> found = Files.list(source.resolve(part))) {
                    files.addAll(found.filter(Files::isRegularFile).toList());
                }
            }
        }
        if (!files.isEmpty()) {
            SETTINGS.stream().map(source::resolve).filter(Files::isRegularFile).forEach(files::add);
        }
        return files;
    }

    static long size(List<Path> files) throws IOException {
        long size = 0;
        for (Path file : files) {
            size += Files.exists(file) ? Files.size(file) : 0;
        }
        return size;
    }

    /** Was an Platz fehlt, als Satz für Admins. Null, wenn es reicht. */
    static String shortage(long size, Path folder) throws IOException {
        long needed = size + RESERVE;
        long free = Files.getFileStore(folder).getUsableSpace();
        return free >= needed ? null : "Auf dem Server ist zu wenig Platz: Gebraucht werden " + (needed >> 20) + " MB, davon "
            + (RESERVE >> 20) + " als Reserve, frei sind " + (free >> 20) + " MB.";
    }

    /** Erst wenn alles vollständig ist, taucht die Kopie unter ihrem richtigen Namen auf. */
    static void copy(Path source, Path temp, Path target, BooleanSupplier cancelled)
        throws IOException, InterruptedException {
        delete(temp);
        List<Path> files = files(source);
        if (files.isEmpty()) {
            throw new IOException("Keine Kartendateien in " + source);
        }
        Files.createDirectories(temp);
        String shortage = shortage(size(files), temp);
        if (shortage != null) {
            throw new IOException(shortage);
        }
        for (Path file : files) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            Path copy = temp.resolve(source.relativize(file).toString());
            Files.createDirectories(copy.getParent());
            copyStable(file, copy);
        }
        Files.move(temp, target);
    }

    /** Der Server schreibt weiter in die Karte. Deshalb so oft kopieren, bis beide Dateien gleich sind. */
    private static void copyStable(Path from, Path to) throws IOException, InterruptedException {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            try {
                Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
                if (Files.mismatch(from, to) < 0) {
                    return;
                }
            } catch (NoSuchFileException e) {
                Files.deleteIfExists(to); // Ausgelagerte große Chunks verschwinden manchmal wieder
                return;
            }
            Thread.sleep(200L * (attempt + 1));
        }
        throw new IOException(from + " ändert sich ständig");
    }

    static void delete(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException problem) throws IOException {
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
