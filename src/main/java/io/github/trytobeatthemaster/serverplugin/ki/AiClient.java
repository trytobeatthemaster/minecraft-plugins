package io.github.trytobeatthemaster.serverplugin.ki;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.ObjectMappers;
import com.anthropic.core.RequestOptions;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.core.JsonProcessingException;
import java.io.InterruptedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Anfragen an Claude. Jede wartet auf die Antwort, also nie im Haupt-Thread benutzen. */
final class AiClient implements AutoCloseable {

    /** Eine Frage und was darauf kam. */
    record Turn(String question, String answer) {
    }

    record Answer(String text, String model, double cost) {
    }

    /**
     * Antwort nach einem festen Schema.
     *
     * @param json     noch ungeprüft
     * @param complete zu Ende gesprochen. Sonst ist sie abgelehnt, abgeschnitten oder passt nicht zum Schema
     */
    record Reply(String json, boolean complete, double cost) {
    }

    enum Trouble {
        /** Falscher oder gesperrter Schlüssel, das wird von selbst nicht besser */
        KEY,
        /** Es kann sein, dass die Anfrage trotzdem etwas kostet */
        LOST,
        OTHER
    }

    /** Die Nachricht ist für Admins gedacht und enthält nie den Schlüssel. */
    static final class Failure extends Exception {
        private final Trouble trouble;

        Failure(String message) {
            this(message, Trouble.OTHER);
        }

        Failure(String message, Trouble trouble) {
            super(message, null, false, false);
            this.trouble = trouble;
        }

        Trouble trouble() {
            return trouble;
        }
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    /** Nachdenken zählt mit, deshalb mehr, als eine kurze Antwort braucht. */
    private static final long MAX_TOKENS = 3000;
    static final long LEAD_TOKENS = 6000;
    static final long PLAN_TOKENS = 8000;
    private static final long REPLY_TOKENS = 1024;

    private final AnthropicClient client;
    /** Dieselbe Verbindung, aber jede Anfrage geht nur einmal hinaus */
    private final AnthropicClient once;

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
        once = client.withOptions(options -> options.maxRetries(0));
    }

    Answer ask(AiModel model, String instructions, List<Turn> earlier, String question) throws Failure {
        var params = MessageCreateParams.builder().model(model.id()).maxTokens(MAX_TOKENS).system(instructions)
            .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build());
        for (Turn turn : earlier) {
            params.addUserMessage(turn.question()).addAssistantMessage(turn.answer());
        }
        Message message = send(TIMEOUT, () -> client.messages().create(params.addUserMessage(question).build()));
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

    /**
     * Eine Anfrage ohne Wiederholung, damit die Zeitgrenze wirklich gilt.
     *
     * @param instructions für alle Anfragen gleich, liegt deshalb im Zwischenspeicher
     * @param schema       JSON-Schema der Antwort
     * @param blocks       einzelne Textblöcke der Nachricht
     */
    Reply reply(AiModel model, String instructions, Map<String, Object> schema, List<String> blocks, Duration limit) throws Failure {
        return reply(model, instructions, schema, blocks, limit, REPLY_TOKENS, OutputConfig.Effort.LOW, null);
    }

    Reply plan(AiModel model, String instructions, Map<String, Object> schema, String text, byte[] png) throws Failure {
        return reply(model, instructions, schema, List.of(text), Duration.ofSeconds(150), PLAN_TOKENS, OutputConfig.Effort.LOW, png);
    }

    Reply lead(AiModel model, String instructions, Map<String, Object> schema, String text) throws Failure {
        return reply(model, instructions, schema, List.of(text), TIMEOUT, LEAD_TOKENS, OutputConfig.Effort.MEDIUM, null);
    }

    private Reply reply(AiModel model, String instructions, Map<String, Object> schema, List<String> blocks, Duration limit,
                        long tokens, OutputConfig.Effort effort, byte[] png) throws Failure {
        List<ContentBlockParam> content = new ArrayList<>();
        if (png != null) {
            var source = Base64ImageSource.builder().mediaType(Base64ImageSource.MediaType.IMAGE_PNG)
                .data(Base64.getEncoder().encodeToString(png)).build();
            content.add(ContentBlockParam.ofImage(ImageBlockParam.builder().source(source).build()));
        }
        blocks.forEach(block -> content.add(ContentBlockParam.ofText(TextBlockParam.builder().text(block).build())));
        var format = JsonOutputFormat.Schema.builder();
        schema.forEach((key, value) -> format.putAdditionalProperty(key, JsonValue.from(value)));
        // Kein thinking: Haiku denkt von selbst, und die größeren Modelle lehnen Abschalten ab
        MessageCreateParams params = MessageCreateParams.builder().model(model.id()).maxTokens(tokens)
            .systemOfTextBlockParams(List.of(TextBlockParam.builder().text(instructions)
                .cacheControl(CacheControlEphemeral.builder().build()).build()))
            .outputConfig(OutputConfig.builder().effort(effort)
                .format(JsonOutputFormat.builder().schema(format.build()).build()).build())
            .addUserMessageOfContentBlockParams(content).build();
        return send(limit, () -> {
            Message message = once.messages().create(params, RequestOptions.builder().timeout(limit).build());
            var usage = message.usage();
            // Davor kann ein Block mit Nachdenken stehen, die Antwort ist der letzte Text
            String json = message.content().stream().flatMap(block -> block.text().stream())
                .map(block -> block.text()).reduce("", (earlier, last) -> last);
            return new Reply(json, StopReason.END_TURN.equals(message.stopReason().orElse(null)),
                model.cost(usage.inputTokens(), usage.cacheReadInputTokens().orElse(0L),
                    usage.cacheCreationInputTokens().orElse(0L), usage.outputTokens()));
        });
    }

    /**
     * Lädt alles, was die erste Anfrage braucht. Auf einem beschäftigten Server dauert das sonst länger, als ein Spieler wartet.
     * Es geht nichts hinaus: Die Adresse zeigt auf diesen Rechner, und dort nimmt niemand an.
     */
    static void warmUp() {
        try (AiClient trial = new AiClient("probe", "http://127.0.0.1:9")) {
            trial.reply(AiModel.DEFAULT, "-", Map.of("type", "object"), List.of("-"), Duration.ofSeconds(1));
        } catch (Failure expected) {
            // Genau so ist es gedacht
        }
        try {
            ObjectMappers.jsonMapper().readValue("""
                {"id":"-","type":"message","role":"assistant","model":"-","content":[{"type":"text","text":"-","citations":null}],
                "stop_reason":"end_turn","stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":1}}""", Message.class).validate();
        } catch (JsonProcessingException | RuntimeException e) {
            // Dann lädt es eben die erste echte Antwort
        }
    }

    /** Höchstens das kostet eine Anfrage mit so viel Text. Ein Token hat fast immer mehr als zwei Zeichen. */
    static double worstCost(AiModel model, int characters) {
        return model.cost(0, 0, characters / 2, REPLY_TOKENS);
    }

    private static <T> T send(Duration limit, Supplier<T> request) throws Failure {
        try {
            return request.get();
        } catch (AnthropicServiceException e) {
            throw new Failure(explain(e.statusCode(), String.valueOf(e.getMessage())),
                e.statusCode() == 401 || e.statusCode() == 403 ? Trouble.KEY : Trouble.OTHER);
        } catch (AnthropicIoException e) {
            throw new Failure(tookTooLong(e) ? "Die Antwort dauerte länger als " + limit.toSeconds() + (limit.toSeconds() == 1 ? " Sekunde." : " Sekunden.")
                : "Anthropic ist gerade nicht erreichbar. Kommt der Server ins Internet?", Trouble.LOST);
        } catch (RuntimeException e) {
            throw new Failure("Die Antwort war nicht lesbar (" + e.getClass().getSimpleName() + ").", Trouble.LOST);
        }
    }

    /** Auch die Zeitgrenze kommt als Verbindungsfehler an. */
    private static boolean tookTooLong(Throwable problem) {
        for (Throwable cause = problem; cause != null; cause = cause.getCause()) {
            if (cause instanceof InterruptedIOException) {
                return true;
            }
        }
        return false;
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
