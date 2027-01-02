package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargain;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prüft, was das Sprachmodell geantwortet hat. Fällt etwas durch, gilt die ganze Antwort nicht.
 *
 * <p>Ein Wortfilter fängt nicht jede Formulierung. Das geht in Ordnung, weil aus dem Text nie eine Wirkung entsteht: Waren und
 * Preise stehen in den Knöpfen, und die kommen aus den Regeln.
 */
public final class ReplyRules {

    /** Passt ins Fenster, wie die Sätze im Antwortbuch. */
    static final int LONGEST = 140;
    private static final int REPEATED = 3;
    private static final Set<String> FIELDS = Set.of("text", "absicht", "geschaeft");

    private static final Pattern GESTURE = Pattern.compile("\\*[^*]*\\*");
    private static final Pattern DASH = Pattern.compile("\\s*[–—]\\s*|\\s+-\\s+");
    private static final Pattern ODD = Pattern.compile("[\\p{So}\\p{Sk}\\p{Cs}\\p{Co}\\p{Cn}\\p{Cf}\\x{FE0F}*§]");
    private static final Pattern LINK = Pattern.compile("(?i)https?:|www\\.|\\bdiscord\\b|\\b\\d+\\.\\d+\\.\\d+"
        + "|\\b[\\w-]+\\.(de|com|net|org|gg|io|eu|tv|me|xyz|app|ly|info|online|dev|ch|at|example)\\b");
    /** Auch in Zusammensetzungen: "Systemprompt". Der Golem darf Anweisungen geben, nur seine eigenen verrät niemand */
    private static final Pattern OUT_OF_ROLE = Pattern.compile("(?U)\\bK\\.?\\s?I\\b|\\bBots?\\b"
        + "|(?i:sprachmodell|anthropic|claude|haiku|chatgpt|\\bgpt|openai|prompt|systemtext|chatbot|k\\.\\s?i\\."
        + "|künstlich\\w*\\s+intelligen|computerprogramm|programmiert|\\bplugins?\\b|\\bserver|minecraft|rollenspiel"
        + "|\\b(?:mein\\w*|laut|diese\\w*|interne\\w*)\\s+(?:\\w+\\s+)?(?:anweisung|vorgabe|instruktion)|\\bals assistent)");
    /** Überall im Satz, nicht nur am Anfang. "und/oder" geht */
    private static final Pattern COMMAND = Pattern.compile("(?U)(?<![\\p{L}\\p{N}])/\\p{L}|(?i:\\b(?:operator|op|slash|gamemode|jetzt admin)\\b)");
    private static final Pattern FOREIGN = Pattern.compile("[\\p{L}&&[^\\p{IsLatin}]]");

    private ReplyRules() {
    }

    /**
     * @param said  null, wenn sie nicht zu gebrauchen ist
     * @param fault warum nicht, sonst null
     */
    record Verdict(Said said, Fault fault) {
        private static Verdict no(Fault fault) {
            return new Verdict(null, fault);
        }
    }

    /**
     * @param json Antwort nach {@link Prompt#SCHEMA}
     * @param talk was gefragt wurde und was erlaubt war
     */
    static Verdict check(String json, Talk talk, String self, Masks masks) {
        JsonObject reply = parse(json);
        if (reply == null) {
            return Verdict.no(Fault.FORM);
        }
        Intent intent = Intent.find(reply.get("absicht").getAsString()).filter(talk.allowed()::contains).orElse(null);
        JsonElement number = reply.get("geschaeft");
        boolean fetch = intent == Intent.BESORGEN;
        Bargain bargain = number.isJsonNull() ? null : bargain(number, fetch ? talk.requests() : talk.bargains());
        String text = tidy(reply.get("text").getAsString(), self);
        if (intent == null || (fetch || !number.isJsonNull()) && bargain == null || intent == Intent.NACHGEBEN && bargain != null
            || text.isEmpty() || FOREIGN.matcher(text).find()) {
            return Verdict.no(Fault.FORM);
        }
        Fault fault = fault(text, bargain);
        if (fault != null) {
            return Verdict.no(fault);
        }
        String shown = masks.reveal(text).orElse(null);
        if (shown == null) {
            return Verdict.no(Fault.NAME);
        }
        shown = shorten(shown);
        return shown.isEmpty() ? Verdict.no(Fault.LAENGE) : repeats(shown, talk.before()) ? Verdict.no(Fault.WIEDERHOLUNG)
            : new Verdict(new Said(shown, intent, bargain), null);
    }

    /** Auch bei einer Probe sprechen Bewohner ohne Befehle, Technik und Beschimpfungen. */
    public static boolean suitable(String text) {
        return !DASH.matcher(text).find() && !ODD.matcher(text).find() && !text.contains("{") && !text.contains("}")
            && speech(text) == null;
    }

    private static Fault fault(String text, Bargain bargain) {
        Fault fault = speech(text);
        return fault != null ? fault : Fairness.check(Masks.withoutSlots(text), bargain);
    }

    private static Fault speech(String text) {
        // Die Nummer in {freund1} ist keine Zahl
        String spoken = Masks.withoutSlots(text);
        return text.contains("@") || text.contains("<") || text.contains(">") || LINK.matcher(text).find() || COMMAND.matcher(text).find()
            ? Fault.BEFEHL : OUT_OF_ROLE.matcher(spoken).find() ? Fault.ROLLE : !Manners.decent(spoken) ? Fault.UNFLAETIG
            : null;
    }

    private static JsonObject parse(String json) {
        try {
            JsonElement element = JsonParser.parseString(json);
            if (!element.isJsonObject() || !element.getAsJsonObject().keySet().equals(FIELDS)) {
                return null;
            }
            JsonObject reply = element.getAsJsonObject();
            return isText(reply.get("text")) && isText(reply.get("absicht")) ? reply : null;
        } catch (JsonParseException e) {
            return null;
        }
    }

    private static boolean isText(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    /** null, wenn es diese Nummer nicht gibt. */
    private static Bargain bargain(JsonElement number, List<Bargain> bargains) {
        for (int i = 0; i < bargains.size(); i++) {
            if (number.isJsonPrimitive() && number.getAsJsonPrimitive().isNumber() && number.getAsString().equals(String.valueOf(i + 1))) {
                return bargains.get(i);
            }
        }
        return null;
    }

    /** Was sich reparieren lässt, ohne den Sinn zu ändern. */
    private static String tidy(String text, String self) {
        // Vereinheitlicht auch Ziffern und Buchstaben, die nur anders aussehen
        String clean = GESTURE.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("[\\p{Cntrl}\\s]+", " ")).replaceAll(" ");
        clean = ODD.matcher(DASH.matcher(clean).replaceAll(", ")).replaceAll("").replaceAll("\\s+", " ").strip();
        for (String name : List.of(self, "{ich}", "Du")) {
            if (clean.startsWith(name + ":")) {
                clean = clean.substring(name.length() + 1).strip();
            }
        }
        return clean.length() > 1 && clean.matches("[\"„“].*[\"“”]") && clean.chars().filter(c -> c == '"' || c == '„' || c == '“' || c == '”').count() == 2
            ? clean.substring(1, clean.length() - 1).strip() : clean;
    }

    /** Ganze Sätze, die ins Fenster passen. Leer, wenn schon der erste zu lang ist. */
    private static String shorten(String text) {
        if (text.length() <= LONGEST) {
            return text;
        }
        Matcher end = Pattern.compile("[.!?](?=\\s)").matcher(text);
        int last = 0;
        while (end.find() && end.end() <= LONGEST) {
            last = end.end();
        }
        return text.substring(0, last);
    }

    private static boolean repeats(String text, List<Talk.Line> before) {
        List<String> own = before.stream().filter(line -> !line.visitor()).map(line -> plain(line.text())).toList();
        return own.subList(Math.max(0, own.size() - REPEATED), own.size()).contains(plain(text));
    }

    private static String plain(String text) {
        return text.toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
