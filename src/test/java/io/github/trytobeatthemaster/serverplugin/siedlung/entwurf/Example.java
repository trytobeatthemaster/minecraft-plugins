package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Der erfundene Ort aus den Testdaten, oder mit {@code -Dsiedlung.plan=<Ordner>} ein echter. */
public final class Example {

    private Example() {
    }

    /** Immer der erfundene Ort. */
    static JsonObject object(String name) {
        try (InputStream in = Example.class.getResourceAsStream("/siedlung/beispiel/" + name)) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String text(String name) {
        String folder = System.getProperty("siedlung.plan");
        try (InputStream in = folder == null ? Example.class.getResourceAsStream("/siedlung/beispiel/" + name)
            : Files.newInputStream(Path.of(folder, name))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
