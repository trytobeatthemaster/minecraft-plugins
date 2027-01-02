package io.github.trytobeatthemaster.serverplugin.ki;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.ExampleLand;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.PlanningBudget;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.Situation;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.ExampleDays;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AiClientTest {

    private static final String KEY = "sk-ant-nur-ein-test-0123456789012345678901234567890";

    private HttpServer server;
    private int status = 200;
    private String reply;
    private String received;
    private String authorization;
    private long delay;
    private boolean drip;
    private boolean hangUp;
    private int requests;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/messages", exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            requests++;
            if (hangUp) {
                exchange.close();
                return;
            }
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try {
                for (byte one : drip ? body : new byte[0]) {
                    exchange.getResponseBody().write(one);
                    exchange.getResponseBody().flush();
                    Thread.sleep(20);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (!drip) {
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.setExecutor(task -> Thread.ofVirtual().start(task));
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private AiClient.Answer ask(List<AiClient.Turn> earlier) throws AiClient.Failure {
        try (AiClient client = new AiClient(KEY, "http://127.0.0.1:" + server.getAddress().getPort())) {
            return client.ask(AiModel.HAIKU, "Anweisung", earlier, "Wie geht es dir?");
        }
    }

    private static String message(String stop, String content) {
        return """
            {"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5","content":[%s],
            "stop_reason":"%s","stop_sequence":null,"usage":{"input_tokens":1000,"output_tokens":2000}}""".formatted(content, stop);
    }

    @Test
    void sendsConversationAndReadsAnswerWithoutThinking() throws AiClient.Failure {
        reply = message("end_turn", """
            {"type":"thinking","thinking":"","signature":"abc"},{"type":"text","text":"Fröhlich!"}""");
        AiClient.Answer answer = ask(List.of(new AiClient.Turn("Hallo", "Hallo du")));
        assertEquals("Fröhlich!", answer.text());
        assertEquals("claude-haiku-5-5", answer.model());
        assertEquals(0.0011, answer.cost(), 1e-9);
        assertEquals("Bearer " + KEY, authorization);
        assertTrue(received.contains("\"model\":\"claude-haiku-5-5\""), received);
        assertTrue(received.indexOf("Hallo du") < received.indexOf("Wie geht es dir?"), received);
    }

    @Test
    void showsReadableCosts() {
        assertEquals("unter 0,01 US-Cent", AiChat.cents(0.000045));
        assertEquals("0,18 US-Cent", AiChat.cents(0.0018));
    }

    @Test
    void marksCutOffAnswers() throws AiClient.Failure {
        reply = message("max_tokens", "{\"type\":\"text\",\"text\":\"Es war einmal\"}");
        assertEquals("Es war einmal …", ask(List.of()).text());
    }

    @Test
    void explainsProblemsWithoutShowingTheKey() {
        assertTrue(failure(401, "authentication_error", "invalid x-api-key " + KEY).contains("lehnt den Schlüssel ab"));
        assertTrue(failure(400, "invalid_request_error", "Your credit balance is too low").contains("Guthaben"));
        assertTrue(failure(404, "not_found_error", "model").contains("/ki modell"));
        assertTrue(failure(418, "teapot", KEY).contains("Fehler 418"));
        status = 200;
        reply = message("refusal", "");
        assertTrue(assertThrows(AiClient.Failure.class, () -> ask(List.of())).getMessage().contains("nicht antworten"));
        reply = "<html>";
        assertTrue(assertThrows(AiClient.Failure.class, () -> ask(List.of())).getMessage().contains("nicht lesbar"));
    }

    // ------------------------------------------------------- Kurze Antworten im Spiel

    private static final String JSON = "{\\\"text\\\":\\\"Hallo\\\"}";

    private AiClient.Reply reply(Duration limit) throws AiClient.Failure {
        try (AiClient client = new AiClient(KEY, "http://127.0.0.1:" + server.getAddress().getPort())) {
            return client.reply(AiModel.HAIKU, "Fester Text", Map.of("type", "object"), List.of("Lage", "<besucher>Hallo</besucher>"), limit);
        }
    }

    private AiClient.Failure trouble(Duration limit) {
        return assertThrows(AiClient.Failure.class, () -> reply(limit));
    }

    @Test
    void asksOnceWithSchemaAndCachedInstructions() throws AiClient.Failure {
        reply = message("end_turn", """
            {"type":"thinking","thinking":"","signature":"abc"},{"type":"text","text":"%s"}""".formatted(JSON))
            .replace("\"output_tokens\":2000", "\"output_tokens\":200,\"cache_read_input_tokens\":900,\"cache_creation_input_tokens\":0");
        AiClient.Reply answer = reply(Duration.ofSeconds(6));
        assertEquals("{\"text\":\"Hallo\"}", answer.json());
        assertTrue(answer.complete());
        assertEquals((1000 * 0.1 + 900 * 0.01 + 200 * 0.5) / 1_000_000, answer.cost(), 1e-12);
        var sent = JsonParser.parseString(received).getAsJsonObject();
        assertEquals("[{\"text\":\"Fester Text\",\"type\":\"text\",\"cache_control\":{\"type\":\"ephemeral\"}}]", sent.get("system").toString());
        assertEquals("low", sent.getAsJsonObject("output_config").get("effort").getAsString());
        assertEquals("json_schema", sent.getAsJsonObject("output_config").getAsJsonObject("format").get("type").getAsString());
        assertEquals(1, sent.getAsJsonArray("messages").size());
        assertEquals(2, sent.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonArray("content").size());
        assertFalse(sent.has("thinking") || sent.has("temperature") || sent.has("tools"), received);
    }

    @Test
    void sendsThePlanWithPngAndFourThousandTokens() throws AiClient.Failure {
        reply = message("end_turn", """
            {"type":"text","text":"%s"}""".formatted(JSON));
        try (AiClient client = new AiClient(KEY, "http://127.0.0.1:" + server.getAddress().getPort())) {
            var answer = client.plan(AiModel.SONNET, "Planung", Map.of("type", "object"), "Lage", new byte[]{1, 2, 3});
            assertTrue(answer.complete());
            assertEquals(0.022, answer.cost(), 1e-9);
            var sent = JsonParser.parseString(received).getAsJsonObject();
            assertEquals(8000, sent.get("max_tokens").getAsInt());
            assertEquals("low", sent.getAsJsonObject("output_config").get("effort").getAsString());
            var content = sent.getAsJsonArray("messages").get(0).getAsJsonObject().getAsJsonArray("content");
            var source = content.get(0).getAsJsonObject().getAsJsonObject("source");
            assertEquals("image/png", source.get("media_type").getAsString());
            assertEquals("AQID", source.get("data").getAsString());
            assertEquals("Lage", content.get(1).getAsJsonObject().get("text").getAsString());
            client.plan(AiModel.SONNET, "Planung", Map.of("type", "object"), "Lage", null);
            assertFalse(received.contains("image/png"));
        }
    }

    @Test
    void billsDiscardedPlansAndPausesOnBadKey(@TempDir Path folder) throws IOException {
        ExampleLand.write(folder);
        var realm = new ExampleDays().realm();
        var place = realm.state().places().getFirst();
        var plan = Drafts.load(folder, realm.catalog(), place.begun(), Set.of()).plan().orElseThrow();
        var town = Situation.capture(realm, place, plan, ExampleLand.survey(plan), Set.of());
        var budget = new PlanningBudget(folder.resolve("konto.json"), Clock.systemUTC());
        try (AiClient client = new AiClient(KEY, "http://127.0.0.1:" + server.getAddress().getPort())) {
            var planner = new AiPlanner(budget, () -> client, AiKey.of(KEY), AiModel.SONNET, 1, true);
            reply = message("max_tokens", "{\"type\":\"text\",\"text\":\"{\"}");
            assertTrue(planner.start());
            var answer = planner.ask("hafen", false, planner.generation(), town);
            assertTrue(answer.judge().apply(town).status().contains("abgeschnitten"), answer.judge().apply(town).status());
            assertEquals(0.022, budget.spent(), 1e-9);
            assertTrue(received.contains("Dorftag") && received.contains("image/png") && received.contains("schritte"));
            assertFalse(received.contains(KEY) || received.contains(place.uuid().toString()));
            assertTrue(planner.problem("hafen", false).contains("Wartezeit"));
            status = 401;
            reply = "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"" + KEY + "\"}}";
            assertTrue(planner.start());
            assertFalse(planner.ask("hafen", true, planner.generation(), town).judge().apply(town).status().contains(KEY));
            assertTrue(planner.problem("hafen", true).contains("abgelehnt"));
            assertEquals(0.022, budget.spent(), 1e-9);
            planner.switchOn(true);
            assertNull(planner.problem("hafen", true));
            assertEquals(2, requests);
        }
    }

    @Test
    void refusedAndCutOffRepliesAreNotComplete() throws AiClient.Failure {
        for (String stop : List.of("refusal", "max_tokens", "schema_enforcement_failed", "etwas_neues")) {
            reply = message(stop, "{\"type\":\"text\",\"text\":\"%s\"}".formatted(JSON));
            assertFalse(reply(Duration.ofSeconds(6)).complete(), stop);
        }
        reply = message("refusal", "");
        assertEquals("", reply(Duration.ofSeconds(6)).json());
    }

    @Test
    void givesUpInTimeWithoutAskingAgain() {
        reply = message("end_turn", "{\"type\":\"text\",\"text\":\"%s\"}".formatted(JSON));
        delay = 1500;
        long start = System.nanoTime();
        assertEquals(AiClient.Trouble.LOST, trouble(Duration.ofMillis(300)).trouble());
        // Am Netz liegt es dann nicht
        assertEquals("Die Antwort dauerte länger als 1 Sekunde.", trouble(Duration.ofSeconds(1)).getMessage());
        delay = 0;
        drip = true;
        // Auch wenn ständig ein bisschen ankommt
        assertEquals(AiClient.Trouble.LOST, trouble(Duration.ofMillis(300)).trouble());
        assertTrue(Duration.ofNanos(System.nanoTime() - start).toMillis() < 5000);
        assertEquals(3, requests);
    }

    @Test
    void tellsTroublesApart() {
        hangUp = true;
        assertEquals(AiClient.Trouble.LOST, trouble(Duration.ofSeconds(6)).trouble());
        assertTrue(trouble(Duration.ofSeconds(6)).getMessage().contains("nicht erreichbar"));
        hangUp = false;
        reply = "<html>";
        assertEquals(AiClient.Trouble.LOST, trouble(Duration.ofSeconds(6)).trouble());
        reply = "{\"type\":\"error\",\"error\":{\"type\":\"x\",\"message\":\"%s\"}}".formatted(KEY);
        for (int code : List.of(401, 403)) {
            status = code;
            assertEquals(AiClient.Trouble.KEY, trouble(Duration.ofSeconds(6)).trouble());
        }
        requests = 0;
        for (int code : List.of(400, 429, 500, 529)) {
            status = code;
            AiClient.Failure failure = trouble(Duration.ofSeconds(6));
            assertEquals(AiClient.Trouble.OTHER, failure.trouble());
            assertFalse(failure.getMessage().contains(KEY));
        }
        assertEquals(4, requests, "keine Wiederholung");
    }

    @Test
    void leadingUsesItsOwnSchemaEffortAndAccount(@TempDir Path folder) throws IOException {
        var budget = new PlanningBudget(folder.resolve("ki-leitung.json"), Clock.systemUTC());
        try (AiClient client = new AiClient(KEY, "http://127.0.0.1:" + server.getAddress().getPort())) {
            var leader = new AiLeader(budget, () -> client, AiKey.of(KEY), AiModel.SONNET, 1, true, Runnable::run);
            reply = message("max_tokens", "{\"type\":\"text\",\"text\":\"abgeschnitten\"}");
            var answer = leader.ask("Wache").join();
            assertEquals("", answer.json());
            assertEquals(0.022, answer.cost(), 1e-9);
            assertEquals(answer.cost(), budget.spent());
            var sent = JsonParser.parseString(received).getAsJsonObject();
            assertEquals(6000, sent.get("max_tokens").getAsInt());
            assertEquals(AiModel.SONNET.id(), sent.get("model").getAsString());
            var config = sent.getAsJsonObject("output_config");
            assertEquals("medium", config.get("effort").getAsString());
            var schema = config.getAsJsonObject("format").getAsJsonObject("schema");
            var role = schema.getAsJsonObject("properties").getAsJsonObject("rollen").getAsJsonObject("items");
            for (var object : List.of(schema, role)) {
                assertFalse(object.get("additionalProperties").getAsBoolean());
                assertEquals(4, object.getAsJsonArray("required").size());
            }
            leader.switchOn(false);
            assertNotNull(leader.ask("Wache").join().problem());
            assertNotNull(new AiLeader(budget, () -> client, AiKey.of(""), AiModel.SONNET, 1, true, Runnable::run).problem());
            assertNotNull(new AiLeader(budget, () -> client, AiKey.of(KEY), AiModel.SONNET, 0, true, Runnable::run).problem());
            assertEquals(1, requests);
        }
    }

    private String failure(int code, String type, String text) {
        status = code;
        reply = "{\"type\":\"error\",\"error\":{\"type\":\"%s\",\"message\":\"%s\"}}".formatted(type, text);
        String shown = assertThrows(AiClient.Failure.class, () -> ask(List.of())).getMessage();
        assertFalse(shown.contains(KEY));
        return shown;
    }
}
