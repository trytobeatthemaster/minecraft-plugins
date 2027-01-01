package io.github.trytobeatthemaster.serverplugin.koennen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Ein unbekannter oder unvollständiger Stand bleibt unangetastet. */
record ProgressFile(Path file) {
    static String text(Progress progress) {
        StringBuilder out = new StringBuilder("koennen 1\n");
        out.append(progress.last).append('\n').append(progress.letter).append('\n');
        out.append(progress.learned.stream().map(t -> t.id).collect(Collectors.joining(" "))).append('\n');
        for (Field field : Field.values()) {
            out.append(field.id()).append(' ').append(progress.millis.getOrDefault(field, 0L)).append('\n');
        }
        return out.toString();
    }

    Progress read() throws IOException {
        if (Files.notExists(file)) {
            return new Progress();
        }
        return parse(Files.readString(file));
    }

    Progress parse(String content) throws IOException {
        try {
            List<String> lines = content.lines().toList();
            Progress progress = new Progress();
            progress.last = LocalDate.parse(lines.get(1));
            progress.letter = LocalDate.parse(lines.get(2));
            if (!lines.get(3).isEmpty()) {
                for (String id : lines.get(3).split(" ")) {
                    progress.learned.add(Arrays.stream(Talent.values()).filter(t -> t.id.equals(id)).findFirst().orElseThrow());
                }
            }
            int i = 4;
            for (Field field : Field.values()) {
                long millis = Long.parseLong(lines.get(i++).split(" ")[1]);
                if (millis < 0) {
                    throw new IllegalArgumentException();
                }
                progress.millis.put(field, millis);
            }
            if (!text(progress).equals(content)) {
                throw new IllegalArgumentException();
            }
            return progress;
        } catch (RuntimeException e) {
            throw new IOException("Unbekannte oder beschädigte Datei " + file, e);
        }
    }

    void write(String content) throws IOException {
        parse(content);
        Files.createDirectories(file.getParent());
        if (!Files.notExists(file)) {
            String before = Files.readString(file);
            parse(before);
            replace(file.resolveSibling(file.getFileName() + ".alt"), before);
        }
        replace(file, content);
    }

    private static void replace(Path file, String content) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            Files.writeString(temp, content);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
