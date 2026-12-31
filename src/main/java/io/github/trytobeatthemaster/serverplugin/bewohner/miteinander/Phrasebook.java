package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Antwortbuch. Aufbau der Datei steht in ihr selbst: bewohner/antworten.txt. */
public final class Phrasebook {

    static final int MAX_LENGTH = 140;
    private static final String FILE = "/bewohner/antworten.txt";
    private static final Pattern SLOT = Pattern.compile("\\{(\\w+)}");
    /** So viele andere Sätze kommen mindestens, bevor derselbe Bewohner einen wiederholt */
    private static final int MEMORY = 6;
    /** So lange kommt ein Satz im ganzen Dorf möglichst nicht noch einmal, egal von wem */
    private static final int VILLAGE_MEMORY = 40;
    /** Jede passende Marke macht eine Zeile so viel wahrscheinlicher */
    private static final double PRECISION = 3;

    record Phrase(String topic, List<String> tags, String text) {

        boolean fits(Situation situation) {
            for (String tag : tags) {
                if (tag.startsWith("!") == situation.tags().contains(tag.startsWith("!") ? tag.substring(1) : tag)) {
                    return false;
                }
            }
            return slots().stream().allMatch(situation.fills()::containsKey);
        }

        List<String> slots() {
            return SLOT.matcher(text).results().map(result -> result.group(1)).toList();
        }
    }

    /**
     * In welcher Lage gesprochen wird.
     *
     * @param tags  was gerade zutrifft, siehe {@link Tags}
     * @param fills Inhalt der Platzhalter
     */
    public record Situation(Set<String> tags, Map<String, String> fills) {
    }

    /** Einmal gelesen: Wird nur aus- und wieder eingeschaltet, ist die Jar für Dateien schon geschlossen */
    private static List<Phrase> delivered;

    private final Map<String, List<Phrase>> topics;
    private final Map<UUID, Deque<Phrase>> used = new HashMap<>();
    private final Deque<Phrase> lately = new ArrayDeque<>();
    private final RandomGenerator random;

    Phrasebook(List<Phrase> phrases, RandomGenerator random) {
        this.random = random;
        topics = new LinkedHashMap<>();
        phrases.forEach(phrase -> topics.computeIfAbsent(phrase.topic(), topic -> new ArrayList<>()).add(phrase));
    }

    /** Das mitgelieferte Buch. */
    public static Phrasebook load(RandomGenerator random) {
        if (delivered == null) {
            delivered = read();
        }
        return new Phrasebook(delivered, random);
    }

    private static List<Phrase> read() {
        try (InputStream in = Phrasebook.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException("Es fehlt " + FILE);
            }
            return List.copyOf(parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Phrase> parse(String file) {
        List<Phrase> phrases = new ArrayList<>();
        for (String line : file.lines().toList()) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\|", 3);
            if (parts.length < 3 || parts[0].isBlank() || parts[2].isBlank()) {
                throw new IllegalArgumentException("Zeile im Antwortbuch ist nicht lesbar: " + line);
            }
            String tags = parts[1].strip();
            phrases.add(new Phrase(parts[0].strip(), tags.isEmpty() ? List.of() : List.of(tags.split("\\s+")), parts[2].strip()));
        }
        return phrases;
    }

    public boolean has(String topic) {
        return topics.containsKey(topic);
    }

    /** Leer, wenn zu diesem Anlass nichts passt. Dann schweigt er. */
    public Optional<String> say(String topic, UUID speaker, Situation situation) {
        return say(topic, speaker, situation, MAX_LENGTH);
    }

    public Optional<String> say(String topic, UUID speaker, Situation situation, int longest) {
        List<Phrase> fitting = topics.getOrDefault(topic, List.of()).stream()
            .filter(phrase -> phrase.fits(situation) && fill(phrase, situation).length() <= longest).toList();
        if (fitting.isEmpty()) {
            return Optional.empty();
        }
        Deque<Phrase> before = used.computeIfAbsent(speaker, id -> new ArrayDeque<>());
        List<Phrase> fresh = fitting.stream().filter(phrase -> !before.contains(phrase)).toList();
        // Ist alles schon gesagt, kommt das, was am längsten her ist
        Phrase chosen = fresh.isEmpty()
            ? before.stream().filter(fitting::contains).findFirst().orElse(fitting.getFirst()) : draw(unheard(fresh));
        before.remove(chosen);
        before.addLast(chosen);
        if (before.size() > MEMORY) {
            before.removeFirst();
        }
        lately.remove(chosen);
        lately.addLast(chosen);
        if (lately.size() > VILLAGE_MEMORY) {
            lately.removeFirst();
        }
        return Optional.of(fill(chosen, situation));
    }

    /** Was lange niemand im Dorf gesagt hat, sonst alle. */
    private List<Phrase> unheard(List<Phrase> phrases) {
        List<Phrase> rare = phrases.stream().filter(phrase -> !lately.contains(phrase)).toList();
        return rare.isEmpty() ? phrases : rare;
    }

    private Phrase draw(List<Phrase> phrases) {
        double sum = phrases.stream().mapToDouble(Phrasebook::weight).sum();
        double roll = random.nextDouble() * sum;
        for (Phrase phrase : phrases) {
            roll -= weight(phrase);
            if (roll < 0) {
                return phrase;
            }
        }
        return phrases.getLast();
    }

    private static double weight(Phrase phrase) {
        return Math.pow(PRECISION, Math.min(3, phrase.tags().size()));
    }

    private static String fill(Phrase phrase, Situation situation) {
        String text = SLOT.matcher(phrase.text())
            .replaceAll(slot -> Matcher.quoteReplacement(situation.fills().get(slot.group(1))));
        return text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }

    Map<String, List<Phrase>> topics() {
        return topics;
    }
}
