package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.ArrayList;
import java.util.List;

/** Preise und Regeln des Ladens, die sich ohne Server prüfen lassen. */
final class ShopRules {

    static final int MAX_TEXT = 80;
    static final int LINE = 42;
    private static final int PLAN_FACTOR = 20;
    private static final int PLAN_STEP = 50;
    private static final int GOLD_FACTOR = 5;
    /** Etwas mehr, als ein Goldblock beim Verkaufen bringt. */
    private static final int GOLD_WORTH = 11;

    private ShopRules() {
    }

    /**
     * Wächst mit der Größe, aber immer langsamer, sonst bliebe der Eispalast für immer unbezahlbar.
     * Goldblöcke kosten extra und mindestens ihren Wert, sonst könnte man sie abbauen und mit Gewinn verkaufen.
     */
    static long planPrice(int blocks, int goldBlocks) {
        return Math.max(Math.round((PLAN_FACTOR * Math.sqrt(blocks) + GOLD_FACTOR * goldBlocks) / PLAN_STEP),
            Math.ceilDiv(GOLD_WORTH * goldBlocks, PLAN_STEP)) * PLAN_STEP;
    }

    /** Macht aus einer Eingabe eine einzelne Zeile ohne Farbcodes und unsichtbare Zeichen. Kann leer sein. */
    static String clean(String text) {
        String plain = text.replaceAll("§.?", "").replaceAll("[\\p{Cf}\\p{Co}\\p{Cs}\\p{Cn}]|\\p{M}{3,}", "")
            .replaceAll("[\\p{Cc}\\s\\p{Z}]+", " ").strip();
        return plain.codePointCount(0, plain.length()) <= MAX_TEXT ? plain
            : plain.substring(0, plain.offsetByCodePoints(0, MAX_TEXT)).strip();
    }

    /** Bricht einen Satz um, weil Minecraft lange Zeilen im Menü über den Bildrand laufen lässt. */
    static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && line.length() + 1 + word.length() > LINE) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        lines.add(line.toString());
        return lines;
    }

    /** Wartezeit als Text, immer aufgerundet. */
    static String minutes(long millis) {
        long seconds = Math.ceilDiv(millis, 1000);
        return seconds < 60 ? seconds + " s" : Math.ceilDiv(seconds, 60) + " min";
    }
}
