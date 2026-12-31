package io.github.trytobeatthemaster.serverplugin.ki;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AiKeyTest {

    private static final String KEY = "sk-ant-" + "x".repeat(60);

    @Test
    void findsKeyWithQuotesAndSpaces() {
        for (String text : new String[] {KEY, " " + KEY + "\n", "\"" + KEY + "\"", "'" + KEY + "'"}) {
            assertEquals(KEY, AiKey.of(text).value().orElseThrow());
        }
    }

    @Test
    void refusesMissingAndForeignValues() {
        for (String text : new String[] {null, "", "  ", "\"", "sk-ant-kurz", "x".repeat(60), KEY + " " + KEY}) {
            assertTrue(AiKey.of(text).value().isEmpty(), String.valueOf(text));
        }
    }

    @Test
    void neverShowsTheKey() {
        for (String text : new String[] {KEY, "falsch-" + KEY}) {
            AiKey key = AiKey.of(text);
            assertFalse((key + key.status()).contains("xxx"));
        }
    }
}
