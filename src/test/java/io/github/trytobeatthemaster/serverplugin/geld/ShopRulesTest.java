package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShopRulesTest {

    @Test
    void biggerPlansCostMoreButStayPayable() {
        assertEquals(450, ShopRules.planPrice(469, 0));
        assertEquals(1600, ShopRules.planPrice(6296, 0));
        assertEquals(1100, ShopRules.planPrice(100, 100));
        for (int blocks = 100; blocks < 10_000; blocks += 100) {
            assertTrue(ShopRules.planPrice(blocks, 0) <= ShopRules.planPrice(blocks + 100, 0));
            assertEquals(0, ShopRules.planPrice(blocks, 7) % 50);
        }
    }

    @Test
    void textsAreOnePlainLine() {
        assertEquals("Hallo Welt", ShopRules.clean("  Hallo\n\t Welt "));
        assertEquals("rot", ShopRules.clean("§crot§"));
        assertEquals("abc", ShopRules.clean("a\u202Eb\u200Bc"));
        assertEquals("Grüße 🎄", ShopRules.clean("Grüße 🎄"));
        assertEquals("", ShopRules.clean(" \u0000\u2028 "));
        assertEquals("<red>{\"text\":1}", ShopRules.clean("<red>{\"text\":1}"));
    }

    @Test
    void longTextsAreCutWithoutBreakingCharacters() {
        String cut = ShopRules.clean("🎄".repeat(200));
        assertEquals("🎄".repeat(ShopRules.MAX_TEXT), cut);
    }

    @Test
    void longSentencesAreWrappedAtWords() {
        String text = "Nimm es in die Hand. Es kommt auch bei Leuten an, die gerade nicht da sind.";
        var lines = ShopRules.wrap(text);
        assertEquals(text, String.join(" ", lines));
        assertTrue(lines.size() == 2 && lines.stream().allMatch(line -> line.length() <= ShopRules.LINE));
        assertEquals(1, ShopRules.wrap("x".repeat(60)).size());
    }

    @Test
    void waitingTimesAreRoundedUp() {
        assertEquals("1 s", ShopRules.minutes(1));
        assertEquals("59 s", ShopRules.minutes(59_000));
        assertEquals("1 min", ShopRules.minutes(60_000));
        assertEquals("2 min", ShopRules.minutes(60_001));
    }
}
