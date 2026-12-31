package io.github.trytobeatthemaster.serverplugin.ki;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Auswählbare Sprachmodelle. Ein weiteres braucht nur eine Zeile. Preise in Dollar je Million Token. */
public enum AiModel {
    HAIKU("claude-haiku-5-5", 0.10, 0.50, "klein und sehr günstig"),
    SONNET("claude-sonnet-5-6", 2, 10, "klüger, etwa 20-mal so teuer"),
    OPUS("claude-opus-5-6", 4, 20, "am klügsten, etwa 40-mal so teuer");

    /** Gilt, solange niemand mit /ki ein anderes wählt. */
    public static final AiModel DEFAULT = HAIKU;

    private final String id;
    private final double inputPrice;
    private final double outputPrice;
    private final String note;

    AiModel(String id, double inputPrice, double outputPrice, String note) {
        this.id = id;
        this.inputPrice = inputPrice;
        this.outputPrice = outputPrice;
        this.note = note;
    }

    /** Name in der API. */
    public String id() {
        return id;
    }

    /** Kurzname für Befehl und Datei. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String note() {
        return note;
    }

    public double cost(long inputTokens, long outputTokens) {
        return (inputTokens * inputPrice + outputTokens * outputPrice) / 1_000_000;
    }

    public static Optional<AiModel> find(String text) {
        return Arrays.stream(values())
            .filter(model -> model.key().equalsIgnoreCase(text) || model.id.equalsIgnoreCase(text)).findFirst();
    }
}
