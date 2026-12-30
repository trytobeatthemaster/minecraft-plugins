package io.github.trytobeatthemaster.serverplugin.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/** HTTP-Teil von MCP (Streamable HTTP): ein Endpunkt {@code /mcp}, geschützt per Bearer-Token. */
public final class McpServer implements AutoCloseable {

    private static final int MAX_BODY_BYTES = 256 * 1024;

    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<String, byte[]> tokens = new LinkedHashMap<>();
    private final List<String> allowedOrigins;
    private final McpProtocol protocol;
    private final HttpServer http;

    public McpServer(McpConfig config, String version, List<Tool> tools, Logger logger) throws IOException {
        config.tokens().forEach((name, token) -> tokens.put(name, token.getBytes(StandardCharsets.UTF_8)));
        this.allowedOrigins = config.allowedOrigins();
        this.protocol = new McpProtocol(version, tools, logger);
        this.http = HttpServer.create(new InetSocketAddress(config.host(), config.port()), 0);
        http.setExecutor(executor);
        http.createContext("/", this::handle);
        http.start();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!exchange.getRequestURI().getPath().equals("/mcp")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            String origin = exchange.getRequestHeaders().getFirst("Origin");
            if (origin != null && !allowedOrigins.contains(origin)) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }
            String caller = caller(exchange.getRequestHeaders().getFirst("Authorization"));
            if (caller == null) {
                exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer");
                exchange.sendResponseHeaders(401, -1);
                return;
            }
            if (!exchange.getRequestMethod().equals("POST")) {
                exchange.getResponseHeaders().set("Allow", "POST");
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                exchange.sendResponseHeaders(413, -1);
                return;
            }

            McpProtocol.Reply reply = protocol.handle(
                new String(body, StandardCharsets.UTF_8), exchange.getRequestHeaders()::getFirst, caller);
            if (reply.body() == null) {
                exchange.sendResponseHeaders(reply.status(), -1);
                return;
            }
            byte[] response = gson.toJson(reply.body()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(reply.status(), response.length);
            exchange.getResponseBody().write(response);
        }
    }

    /** Anzeigename zum Schlüssel, null ohne gültigen Schlüssel. */
    private String caller(String header) {
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        byte[] given = header.substring(7).strip().getBytes(StandardCharsets.UTF_8);
        String caller = null;
        for (Map.Entry<String, byte[]> entry : tokens.entrySet()) {
            // Vergleich in konstanter Zeit
            if (MessageDigest.isEqual(entry.getValue(), given)) {
                caller = entry.getKey();
            }
        }
        return caller;
    }

    @Override
    public void close() {
        http.stop(0);
        executor.shutdownNow();
    }
}
