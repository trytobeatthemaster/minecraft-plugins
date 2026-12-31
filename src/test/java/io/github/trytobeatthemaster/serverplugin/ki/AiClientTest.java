package io.github.trytobeatthemaster.serverplugin.ki;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AiClientTest {

    private static final String KEY = "sk-ant-nur-ein-test-0123456789012345678901234567890";

    private HttpServer server;
    private int status = 200;
    private String reply;
    private String received;
    private String authorization;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/messages", exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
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

    private String failure(int code, String type, String text) {
        status = code;
        reply = "{\"type\":\"error\",\"error\":{\"type\":\"%s\",\"message\":\"%s\"}}".formatted(type, text);
        String shown = assertThrows(AiClient.Failure.class, () -> ask(List.of())).getMessage();
        assertFalse(shown.contains(KEY));
        return shown;
    }
}
