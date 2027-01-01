package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargain;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Was ans Sprachmodell geht: ein fester Text für alle, dann die Lage und zuletzt der Satz des Spielers.
 *
 * @param facts Lage ohne den Verlauf, mit Platzhaltern
 * @param before Verlauf und was gerade erlaubt ist
 */
record Prompt(String facts, String before, String question) {

    private static final String FILE = "/bewohner/gespraech.txt";
    static final int LONGEST_QUESTION = 120;

    /** Immer gleich, damit es beim Anbieter im Zwischenspeicher bleibt. Was gerade erlaubt ist, prüft {@link ReplyRules}. */
    static final Map<String, Object> SCHEMA = schema();

    private static Map<String, Object> schema() {
        // Map.of ordnet nach jedem Start anders, dann wäre es für den Anbieter jedes Mal ein neues Schema
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("text", Map.of("type", "string"));
        Map<String, Object> intent = new LinkedHashMap<>();
        intent.put("type", "string");
        intent.put("enum", Arrays.stream(Intent.values()).map(Intent::id).toList());
        fields.put("absicht", intent);
        fields.put("geschaeft", Map.of("type", List.of("integer", "null")));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", fields);
        schema.put("required", List.copyOf(fields.keySet()));
        schema.put("additionalProperties", false);
        return schema;
    }

    /** Rolle, Ton und Regeln für alle Bewohner. Beim Start lesen: Später kann die Jar für Dateien schon geschlossen sein. */
    static String instructions() {
        try (InputStream in = Prompt.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException("Es fehlt " + FILE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Prompt of(Moment moment, Masks masks) {
        Talk talk = moment.talk();
        Page facts = new Page(masks);
        facts.line("Du", moment.title() + ". Wesen: " + moment.nature() + ". Marotte: " + moment.quirk() + ".");
        facts.line("Laune", moment.mood() + (talk.doing() == null ? "" : ". Gerade: " + talk.doing()) + ".");
        facts.line("Ort und Zeit", moment.place() + ".");
        facts.line("Gegenüber", Stream.concat(Stream.of("{besucher}", moment.standing().title()), moment.visible().stream())
            .collect(Collectors.joining(", ")) + ".");
        moment.memories().forEach(memory -> facts.line("Erinnerung", memory));
        moment.news().forEach(news -> facts.line("Neues im Dorf", news));
        moment.knows().forEach(fact -> facts.line("Du weißt", fact));
        facts.line("Gefragt nach", moment.about());
        facts.line("Vorrat", talk.stock());
        if (talk.bargains().isEmpty()) {
            facts.line("Geschäfte", talk.closed().isEmpty() ? "keine" : "keine, " + talk.closed());
        } else {
            facts.offers("Geschäfte", talk.bargains());
        }
        if (!talk.requests().isEmpty()) {
            facts.offers("Könntest du besorgen", talk.requests());
        }
        Page before = new Page(masks);
        before.line("Erlaubt", talk.allowed().stream().sorted().map(Intent::id).collect(Collectors.joining(", ")));
        if (!talk.before().isEmpty()) {
            before.line("Verlauf", " ");
            talk.before().forEach(line -> before.line(line.visitor() ? "Besucher" : "Du", line.visitor() ? question(line.text(), masks) : clean(line.text())));
        }
        return new Prompt(facts.toString(), before.toString(), question(talk.question(), masks));
    }

    /** Die Textblöcke der Nachricht. Was der Spieler sagt, steht allein und in Marken. */
    List<String> blocks() {
        return List.of("Lage\n" + facts + before, "<besucher>" + question + "</besucher>");
    }

    /** Fremder Text: ohne Marken, Platzhalter, Farbcodes und Steuerzeichen. */
    static String clean(String text) {
        return text.replaceAll("[<>{}§\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}\\s]+", " ").strip();
    }

    private static String question(String text, Masks masks) {
        String plain = clean(text);
        return masks.hideTyped(plain.length() > LONGEST_QUESTION ? plain.substring(0, LONGEST_QUESTION) : plain);
    }

    private static final class Page {
        private final StringBuilder text = new StringBuilder();
        private final Masks masks;

        private Page(Masks masks) {
            this.masks = masks;
        }

        /** Leeres fällt weg. */
        private void line(String label, String content) {
            if (!content.isEmpty()) {
                raw((label + ": " + masks.hide(content)).stripTrailing());
            }
        }

        private void offers(String title, List<Bargain> offers) {
            line(title, " ");
            for (int i = 0; i < offers.size(); i++) {
                raw((i + 1) + " " + masks.hide(offers.get(i).line()));
            }
        }

        private void raw(String line) {
            text.append(line).append('\n');
        }

        @Override
        public String toString() {
            return text.toString();
        }
    }
}
