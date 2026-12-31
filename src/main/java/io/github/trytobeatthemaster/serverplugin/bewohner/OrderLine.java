package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment.Part;
import io.github.trytobeatthemaster.serverplugin.auftrag.Notation;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Ein ganzer Auftrag in einer Zeile, für den Chat:
 *
 * <pre>
 * berta: geh spieler ; sag Da bist du ja!
 * botin=berta,otto: geh spieler ; melde da // wache?=kuno: warte | bis marke da ; geste nicken
 * </pre>
 *
 * Vor dem Doppelpunkt stehen Rolle und Kandidaten, der Beste zuerst. Ein Fragezeichen heißt: Es geht auch ohne.
 */
final class OrderLine {

    static final String HELP = "<Name>: <Schritt> ; <Schritt> oder <Rolle>=<Name>,<Ersatz>: <Schritte> // <Rolle>?=<Name>: <Schritte>";

    private OrderLine() {
    }

    /**
     * @param names Ziele nach Namen, null für Unbekanntes
     * @throws IllegalArgumentException mit einem fertigen Satz
     */
    static List<Part> parse(String text, Function<String, Target> names) {
        Map<String, String[]> bodies = new LinkedHashMap<>();
        for (String part : text.split("\\s+//\\s+")) {
            // Nur der erste Doppelpunkt trennt, im Text dürfen weitere stehen
            String[] halves = part.split(":", 2);
            if (halves.length < 2 || halves[0].isBlank() || halves[1].isBlank()) {
                throw new IllegalArgumentException("So geht es: " + HELP);
            }
            String[] head = halves[0].strip().toLowerCase(Locale.ROOT).split("=", 2);
            String role = head[0].strip();
            if (bodies.put(role, new String[] {head[head.length - 1].strip(), halves[1]}) != null) {
                throw new IllegalArgumentException("Die Rolle " + role + " gibt es doppelt.");
            }
        }
        Notation notation = new Notation(names, bodies.keySet().stream().map(OrderLine::bare).collect(Collectors.toSet()));
        List<Part> parts = new ArrayList<>();
        bodies.forEach((role, body) -> parts.add(new Part(bare(role), Arrays.stream(body[0].split(",")).map(OrderLine::bare).toList(),
            !role.endsWith("?"), notation.steps(Arrays.stream(body[1].split(";")).map(String::strip).filter(step -> !step.isEmpty())
                .toList()))));
        return parts;
    }

    private static String bare(String name) {
        String stripped = name.strip();
        return stripped.endsWith("?") ? stripped.substring(0, stripped.length() - 1).strip() : stripped;
    }
}
