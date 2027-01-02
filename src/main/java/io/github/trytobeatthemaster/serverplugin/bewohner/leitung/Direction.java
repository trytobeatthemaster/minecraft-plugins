package io.github.trytobeatthemaster.serverplugin.bewohner.leitung;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.google.gson.reflect.TypeToken;
import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.Notation;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.OrderLine;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.ReplyRules;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Eine geprüfte Antwort. Die Namen müssen aus genau der Lage stammen, die das Modell gesehen hat. */
public record Direction(String status, String sentence, GroupAssignment group, Set<String> ask) {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    public static final Map<String, Object> SCHEMA = JSON.fromJson("""
        {"type":"object","properties":{
          "stand":{"type":"string","enum":["auftrag","fertig","aufgeben"]},
          "satz":{"type":"string"},
          "rollen":{"type":"array","items":{"type":"object","properties":{
            "name":{"type":"string"},"kandidaten":{"type":"array","items":{"type":"string"}},
            "noetig":{"type":"boolean"},"schritte":{"type":"array","items":{"type":"string"}}},
            "required":["name","kandidaten","noetig","schritte"],"additionalProperties":false}},
          "nachfragen":{"type":"array","items":{"type":"string"}}},
          "required":["stand","satz","rollen","nachfragen"],"additionalProperties":false}
        """, new TypeToken<Map<String, Object>>() {});

    static final String FORBIDDEN = Arrays.stream(Skill.values()).filter(skill -> !allowed(skill)).map(Skill::word)
        .collect(Collectors.joining(", "));

    public static String instructions() {
        try (var in = Direction.class.getResourceAsStream("/bewohner/leitung.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8)
                .replace("{schritte}", Arrays.stream(Skill.values()).filter(Direction::allowed).map(Skill::usage)
                    .collect(Collectors.joining(", ")))
                .replace("{gesten}", Arrays.stream(Action.Gesture.values()).map(Action.Gesture::word).collect(Collectors.joining(", ")))
                .replace("{bedingungen}", Notation.CONDITIONS).replace("{ziele}", Notation.TARGETS);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static boolean allowed(Skill skill) {
        // CarryAct kann beim Sammeln echte Arbeit übernehmen, BuildAct meldet Helfer beim Bau an.
        // Beim Bringen bleibt es bei einer Anzeige in der Hand und einem Geräusch.
        return skill != Skill.ATTACK && skill != Skill.COLLECT && skill != Skill.BUILD;
    }

    static Direction check(String json, Outlook view, Predicate<String> item, UUID player, String id, int round,
                           Set<String> previous) {
        try {
            JsonObject answer = JSON.fromJson(json, JsonObject.class);
            require(answer != null && answer.keySet().equals(Set.of("stand", "satz", "rollen", "nachfragen")));
            String status = text(answer.get("stand"));
            String sentence = text(answer.get("satz"));
            if (!sentence.isEmpty()) {
                sentence = Action.clean(sentence);
                speak(sentence);
                if (sentence.matches(".*[.!?]\\s+.+")) {
                    throw new IllegalArgumentException("Bitte nur einen Satz an den Spieler.");
                }
            }
            Set<String> ask = new HashSet<>(words(answer.get("nachfragen")));
            require(answer.get("rollen").isJsonArray());
            var parts = answer.getAsJsonArray("rollen");
            if (!status.equals("auftrag")) {
                require((status.equals("fertig") || status.equals("aufgeben")) && parts.isEmpty() && ask.isEmpty());
                return new Direction(status, sentence, null, Set.of());
            }
            List<OrderLine.Role> roles = new ArrayList<>();
            Set<String> people = new HashSet<>(previous);
            for (JsonElement element : parts) {
                require(element.isJsonObject());
                JsonObject role = element.getAsJsonObject();
                require(role.keySet().equals(Set.of("name", "kandidaten", "noetig", "schritte")));
                String name = word(role.get("name"));
                List<String> candidates = words(role.get("kandidaten"));
                require(!candidates.isEmpty() && role.get("noetig").isJsonPrimitive() && role.getAsJsonPrimitive("noetig").isBoolean());
                for (String candidate : candidates) {
                    if (!(view.find(candidate) instanceof Target.Being)) {
                        throw new IllegalArgumentException("Die Figur " + candidate + " steht nicht in der Lage.");
                    }
                    people.add(candidate);
                }
                roles.add(new OrderLine.Role(name, candidates, role.get("noetig").getAsBoolean(), lines(role.get("schritte"))));
            }
            if (roles.size() > 8 || people.size() > 8) {
                throw new IllegalArgumentException("Höchstens acht Rollen und acht Figuren samt Ersatz.");
            }
            var orders = OrderLine.parse(roles, view::find, new Target.Being("spieler", player));
            var group = GroupAssignment.probe(id + "." + round, id, Leads.SECONDS, orders);
            Set<String> marks = new HashSet<>();
            for (var part : orders) {
                for (var step : part.steps()) {
                    Action action = step.action();
                    if (!allowed(action.skill())) {
                        throw new IllegalArgumentException("Der Schritt " + action.skill().word() + " ist nicht erlaubt.");
                    }
                    if (action instanceof Action.Show(String what) && !what.isEmpty() && !item.test(what)) {
                        throw new IllegalArgumentException("Den Gegenstand " + what + " gibt es nicht.");
                    }
                    if (action instanceof Action.Say say) {
                        speak(say.text());
                    }
                    if (action instanceof Action.Mark(String mark)) {
                        require(mark.matches("[\\p{L}\\d_-]{1,40}"));
                        marks.add(mark);
                    }
                }
            }
            if (!marks.containsAll(ask)) {
                throw new IllegalArgumentException("Bei nachfragen nur Marken nennen, die jemand meldet.");
            }
            return new Direction(status, sentence, group, Set.copyOf(ask));
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Die Antwort war kein vollständiges JSON nach dem vorgegebenen Schema.");
        }
    }

    private static void speak(String sentence) {
        if (!ReplyRules.suitable(sentence)) {
            throw new IllegalArgumentException("Bitte schlichte, anständige Sätze ohne Technik und Gedankenstriche.");
        }
    }

    private static String text(JsonElement value) {
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString());
        return value.getAsString();
    }

    private static String word(JsonElement value) {
        String word = text(value).toLowerCase(Locale.ROOT);
        require(word.matches("[\\p{L}\\d_-]{1,40}"));
        return word;
    }

    private static List<String> words(JsonElement array) {
        require(array.isJsonArray());
        return array.getAsJsonArray().asList().stream().map(Direction::word).toList();
    }

    private static List<String> lines(JsonElement array) {
        require(array.isJsonArray());
        List<String> lines = array.getAsJsonArray().asList().stream().map(Direction::text).toList();
        require(lines.stream().allMatch(line -> line.length() <= 512 && !line.contains("\n") && !line.contains("\r")));
        return lines;
    }

    private static void require(boolean valid) {
        if (!valid) {
            throw new IllegalArgumentException("Halte das Schema ein, mit kurzen Namen, Kandidaten und einer Zeile je Schritt.");
        }
    }
}
