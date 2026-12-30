package io.github.trytobeatthemaster.serverplugin.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Einstellungen aus config.yml, Umgebungsvariablen haben Vorrang.
 *
 * @param tokens Zugangsschlüssel, je Anzeigename ("KI" oder "KI Tom") einer
 */
public record McpConfig(
    Map<String, String> tokens,
    String host,
    int port,
    boolean readOnly,
    Set<String> blockedCommands,
    List<String> allowedOrigins) {

    private static final int MIN_TOKEN_LENGTH = 32;
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_-]{1,32}");

    public static McpConfig load(FileConfiguration config) {
        String port = env("MCP_PORT", config.getString("mcp.port", "8765"));
        String readOnly = env("MCP_READ_ONLY", config.getString("mcp.read-only", "false"));
        return new McpConfig(
            parseTokens(env("MCP_TOKEN", config.getString("mcp.token", ""))),
            env("MCP_HOST", config.getString("mcp.host", "0.0.0.0")),
            parsePort(port),
            parseBoolean(readOnly),
            config.getStringList("mcp.blocked-commands").stream()
                .map(command -> command.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet()),
            List.copyOf(config.getStringList("mcp.allowed-origins")));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank() ? fallback : value).strip();
    }

    // "Schlüssel" oder "Tom:Schlüssel1,Anna:Schlüssel2". Fehlermeldungen nennen nie den Schlüssel
    private static Map<String, String> parseTokens(String value) {
        Map<String, String> tokens = new LinkedHashMap<>();
        if (value.isEmpty()) {
            return tokens;
        }
        int position = 0;
        for (String entry : value.split(",", -1)) {
            position++;
            int colon = entry.indexOf(':');
            String name = entry.substring(0, Math.max(colon, 0)).strip();
            String token = entry.substring(colon + 1).strip();
            String place = "MCP_TOKEN, Eintrag " + position + ": ";
            if (colon >= 0 && !NAME.matcher(name).matches()) {
                throw new IllegalArgumentException(place + "Name ungültig, erlaubt sind Buchstaben, Ziffern, _ und -");
            }
            if (token.length() < MIN_TOKEN_LENGTH) {
                throw new IllegalArgumentException(place + "Schlüssel braucht mindestens " + MIN_TOKEN_LENGTH + " Zeichen");
            }
            if (tokens.containsValue(token) || tokens.put(name.isEmpty() ? "KI" : "KI " + name, token) != null) {
                throw new IllegalArgumentException(place + "Name oder Schlüssel doppelt");
            }
        }
        return tokens;
    }

    private static int parsePort(String value) {
        try {
            int port = Integer.parseInt(value);
            if (port >= 1 && port <= 65535) {
                return port;
            }
        } catch (NumberFormatException ignored) {
            // Meldung unten
        }
        throw new IllegalArgumentException("MCP-Port ungültig: " + value);
    }

    // Streng, damit ein Tippfehler bei read-only nicht unbemerkt Schreibzugriff gibt
    private static boolean parseBoolean(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes" -> true;
            case "false", "0", "no" -> false;
            default -> throw new IllegalArgumentException("MCP read-only muss true oder false sein: " + value);
        };
    }
}
