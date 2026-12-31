package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Satzvorlagen aus {@code siedlung/saetze.txt}. Platzhalter stehen in geschweiften Klammern, {@code [er|sie]} richtet sich
 * nach der ersten Person, {@code [2:er|sie]} nach der zweiten, {@code [gegner:er|sie]} nach dem Gegner.
 * {@code {Bau}} beginnt groß. Ein Ausrufezeichen vorn
 * kennzeichnet eine Pointe.
 */
final class Phrases {

    /** @param joke Pointen stehen nie zweimal hintereinander */
    record Frame(String id, String text, boolean joke) {

        /** null, wenn für einen Platzhalter nichts bekannt ist. Lieber schweigen als etwas behaupten. */
        String fill(Map<String, String> facts) {
            Matcher gender = GENDER.matcher(text);
            StringBuilder chosen = new StringBuilder();
            while (gender.find()) {
                String whom = gender.group(1) == null ? "a" : gender.group(1).equals("2") ? "b" : gender.group(1);
                String female = facts.get(whom + ".weiblich");
                gender.appendReplacement(chosen, Matcher.quoteReplacement("ja".equals(female) ? gender.group(3) : gender.group(2)));
            }
            gender.appendTail(chosen);
            Matcher slot = SLOT.matcher(chosen);
            StringBuilder result = new StringBuilder();
            while (slot.find()) {
                String name = slot.group(1);
                boolean capital = Character.isUpperCase(name.charAt(0));
                String value = facts.get(capital ? Character.toLowerCase(name.charAt(0)) + name.substring(1) : name);
                if (value == null || value.isEmpty()) {
                    return null;
                }
                value = capital ? Character.toUpperCase(value.charAt(0)) + value.substring(1) : value;
                slot.appendReplacement(result, Matcher.quoteReplacement(value));
            }
            slot.appendTail(result);
            return START.matcher(result).replaceAll(start -> capitalized(start.group()));
        }
    }

    private static final Pattern GENDER = Pattern.compile("\\[(?:(2|gegner):)?([^|\\]]*)\\|([^\\]]*)]");
    static final Pattern SLOT = Pattern.compile("\\{([^}]+)}");

    /** Satzanfänge, auch hinter einem Punkt mitten in der Vorlage */
    private static final Pattern START = Pattern.compile("(?:^|[a-zäöüß\"][.!?] )\\p{Ll}");
    private static final Map<String, List<Frame>> ALL = load();

    private Phrases() {
    }

    private static String capitalized(String start) {
        int last = start.length() - 1;
        return start.substring(0, last) + Character.toUpperCase(start.charAt(last));
    }

    static List<Frame> of(String kind) {
        return ALL.getOrDefault(kind, List.of());
    }

    static Map<String, List<Frame>> all() {
        return ALL;
    }

    private static Map<String, List<Frame>> load() {
        Map<String, List<Frame>> frames = new LinkedHashMap<>();
        try (InputStream file = Phrases.class.getResourceAsStream("/siedlung/saetze.txt")) {
            if (file == null) {
                return frames;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8));
            String kind = "";
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.matches("\\[[\\p{Ll}0-9_.]+]")) {
                    kind = line.substring(1, line.length() - 1);
                    continue;
                }
                List<Frame> list = frames.computeIfAbsent(kind, unknown -> new ArrayList<>());
                boolean joke = line.startsWith("!");
                list.add(new Frame(kind + "#" + (list.size() + 1) + (joke ? "!" : ""),
                    joke ? line.substring(1).strip() : line, joke));
            }
            return frames;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
