package io.github.trytobeatthemaster.serverplugin.ki;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AiModelTest {

    @Test
    void findsByShortNameAndId() {
        for (AiModel model : AiModel.values()) {
            assertEquals(model, AiModel.find(model.key().toUpperCase()).orElseThrow());
            assertEquals(model, AiModel.find(model.id()).orElseThrow());
        }
        assertTrue(AiModel.find("gibtsnicht").isEmpty());
    }

    @Test
    void calculatesCost() {
        assertEquals(0.6, AiModel.HAIKU.cost(1_000_000, 1_000_000), 1e-9);
        // Aus dem Zwischenspeicher ein Zehntel, hineinschreiben ein Viertel mehr
        assertEquals(0.1 + 0.01 + 0.125 + 0.5, AiModel.HAIKU.cost(1_000_000, 1_000_000, 1_000_000, 1_000_000), 1e-9);
    }
}
