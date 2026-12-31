package io.github.trytobeatthemaster.serverplugin.bewohner;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

/** Liest und schreibt die Dateien der Bewohner. Unbekannte Felder werden überlesen, fehlende bekommen Startwerte. */
final class MindFile {

    private static final Gson GSON = new Gson();

    private MindFile() {
    }

    static String write(Object state) {
        return GSON.toJson(state);
    }

    /** Leer, wenn der Inhalt nicht zu retten ist. */
    static Optional<Mind> mind(String json) {
        return read(json, Mind.class).filter(Mind::repair);
    }

    static <T> Optional<T> read(String json, Class<T> type) {
        try {
            return Optional.ofNullable(GSON.fromJson(json, type));
        } catch (JsonParseException | IllegalStateException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** Erst vollständig daneben schreiben, dann tauschen: Ein Absturz lässt immer eine ganze Datei zurück. */
    static void save(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
            StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) {
                channel.write(bytes);
            }
            channel.force(true);
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
