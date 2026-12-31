package io.github.trytobeatthemaster.serverplugin.ki;

import java.util.Optional;

/**
 * Schlüssel für das Sprachmodell. Er kommt nur aus der Umgebungsvariable, nie aus config.yml.
 * Als Text erscheint er immer verdeckt, damit er in kein Log gerät.
 */
public final class AiKey {

    public static final String VARIABLE = "ANTHROPIC_API_KEY";
    private static final String PREFIX = "sk-ant-";
    private static final int MIN_LENGTH = 40;

    private final String value;

    private AiKey(String value) {
        this.value = value;
    }

    public static AiKey load() {
        return of(System.getenv(VARIABLE));
    }

    static AiKey of(String text) {
        String key = text == null ? "" : text.strip();
        // Coolify und .env-Dateien übernehmen Anführungszeichen manchmal mit
        if (key.length() > 1 && (key.startsWith("\"") && key.endsWith("\"") || key.startsWith("'") && key.endsWith("'"))) {
            key = key.substring(1, key.length() - 1).strip();
        }
        return new AiKey(key);
    }

    /** Leer, wenn kein brauchbarer Schlüssel gesetzt ist. Nie loggen oder anzeigen. */
    public Optional<String> value() {
        return isUsable() ? Optional.of(value) : Optional.empty();
    }

    public boolean isUsable() {
        return value.length() >= MIN_LENGTH && value.startsWith(PREFIX) && value.chars().allMatch(c -> c > ' ' && c < 127);
    }

    /** Für Log und /ki, verrät nichts vom Schlüssel. */
    public String status() {
        if (value.isEmpty()) {
            return "kein Schlüssel (" + VARIABLE + " nicht gesetzt)";
        }
        return isUsable() ? "Schlüssel gefunden" : VARIABLE + " sieht nicht wie ein Schlüssel aus (beginnt mit " + PREFIX + ")";
    }

    @Override
    public String toString() {
        return "AiKey[" + status() + "]";
    }
}
