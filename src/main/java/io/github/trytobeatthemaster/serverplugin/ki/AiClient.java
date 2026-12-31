package io.github.trytobeatthemaster.serverplugin.ki;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/** Anfragen an Claude. Jede wartet auf die Antwort, also nie im Haupt-Thread benutzen. */
final class AiClient implements AutoCloseable {

    /** Eine Frage und was darauf kam. */
    record Turn(String question, String answer) {
    }

    record Answer(String text, String model, double cost) {
    }

    /** Die Nachricht ist für Admins gedacht und enthält nie den Schlüssel. */
    static final class Failure extends Exception {
        Failure(String message) {
            super(message, null, false, false);
        }
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    /** Nachdenken zählt mit, deshalb mehr, als eine kurze Antwort braucht. */
    private static final long MAX_TOKENS = 3000;

    private final AnthropicClient client;

    AiClient(String key) {
        this(key, null);
    }

    /** address: nur für Tests, null ist die echte Schnittstelle. */
    AiClient(String key, String address) {
        var builder = AnthropicOkHttpClient.builder().apiKey(key).timeout(TIMEOUT).maxRetries(1);
        if (address != null) {
            builder.baseUrl(address);
        }
        client = builder.build();
    }

    Answer ask(AiModel model, String instructions, List<Turn> earlier, String question) throws Failure {
        var params = MessageCreateParams.builder().model(model.id()).maxTokens(MAX_TOKENS).system(instructions)
            .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build());
        for (Turn turn : earlier) {
            params.addUserMessage(turn.question()).addAssistantMessage(turn.answer());
        }
        Message message;
        try {
            message = client.messages().create(params.addUserMessage(question).build());
        } catch (AnthropicServiceException e) {
            throw new Failure(explain(e.statusCode(), String.valueOf(e.getMessage())));
        } catch (AnthropicIoException e) {
            throw new Failure("Anthropic ist gerade nicht erreichbar. Kommt der Server ins Internet?");
        } catch (RuntimeException e) {
            throw new Failure("Die Antwort war nicht lesbar (" + e.getClass().getSimpleName() + ").");
        }
        StopReason stop = message.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stop)) {
            throw new Failure("Darauf möchte das Modell nicht antworten. Der Schlüssel funktioniert aber.");
        }
        String text = message.content().stream().flatMap(block -> block.text().stream())
            .map(block -> block.text()).collect(Collectors.joining("\n")).strip();
        if (text.isEmpty()) {
            throw new Failure("Es kam eine leere Antwort. Der Schlüssel funktioniert aber.");
        }
        if (StopReason.MAX_TOKENS.equals(stop)) {
            text += " …";
        }
        var usage = message.usage();
        return new Answer(text, message.model().toString(), model.cost(usage.inputTokens(), usage.outputTokens()));
    }

    static String explain(int status, String details) {
        if (status == 402 || details.contains("credit balance")) {
            return "Der Schlüssel stimmt, aber das Guthaben reicht nicht. Aufladen geht in der Claude Console unter Billing.";
        }
        return switch (status) {
            case 401 -> "Anthropic lehnt den Schlüssel ab. Ist er vollständig kopiert und noch aktiv?";
            case 403 -> "Der Schlüssel darf das nicht. Rechte des Schlüssels oder Workspace in der Claude Console prüfen.";
            case 404 -> "Dieses Modell gibt es für den Schlüssel nicht. Wähle mit /ki modell ein anderes.";
            case 429 -> "Zu viele Anfragen oder das Ausgabenlimit ist erreicht. Warte kurz und versuche es noch einmal.";
            case 500, 502, 503, 504, 529 -> "Anthropic ist gerade überlastet. Versuche es gleich noch einmal.";
            default -> "Anthropic meldet Fehler " + status + ".";
        };
    }

    @Override
    public void close() {
        client.close();
    }
}
