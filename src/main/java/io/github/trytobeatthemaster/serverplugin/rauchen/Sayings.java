package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/** Alle Sprüche aus rauchen/sprueche.csv und die Auswahl daraus. Was gerade erst zu hören war, kommt zuletzt wieder. */
final class Sayings {

    static final String FILE = "/rauchen/sprueche.csv";
    private static final String HEADER = "Kennung;";
    private static final int MAX_CHAIN = 5;

    private final List<Saying> all;
    private final Deque<String> recent = new ArrayDeque<>();

    Sayings(List<Saying> all) {
        this.all = List.copyOf(all);
    }

    static Sayings load() {
        return new Sayings(parse(read(FILE), Speech.parse(read(Speech.FILE))));
    }

    private static List<String> read(String file) {
        try (InputStream stream = Sayings.class.getResourceAsStream(file)) {
            if (stream == null) {
                throw new IllegalStateException(file + " fehlt");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Saying> parse(List<String> lines, Map<String, Speech> speeches) {
        List<Saying> sayings = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith(HEADER)) {
                continue;
            }
            String[] parts = line.split(";", 5);
            if (parts.length < 5 || !parts[0].matches("[a-z0-9_]{1,32}") || !ids.add(parts[0])) {
                throw new IllegalArgumentException("Zeile unvollständig oder Kennung doppelt: " + line);
            }
            Saying saying = new Saying(parts[0], Integer.parseInt(parts[1].strip()), Occasion.valueOf(parts[2].strip()),
                parts[3].strip(), parts[4].strip(), speeches.getOrDefault(parts[0], Speech.guess(parts[4].strip())));
            if (saying.figure() < 1 || saying.figure() > Saying.FIGURES || saying.text().isEmpty()
                || saying.text().length() > Saying.MAX_LENGTH) {
                throw new IllegalArgumentException("Figur oder Länge passt nicht: " + line);
            }
            sayings.add(saying);
        }
        return sayings;
    }

    List<Saying> all() {
        return all;
    }

    /** War zu hören, also kommen erst einmal andere dran. */
    void said(Saying saying) {
        remember(saying.id());
    }

    private void remember(String id) {
        recent.remove(id);
        recent.addLast(id);
        if (recent.size() > all.size() / 2) {
            recent.removeFirst();
        }
    }

    /** Was zuletzt dran war, zum Speichern. */
    String recent() {
        return String.join(",", recent);
    }

    void restore(String saved) {
        for (String id : saved.split(",")) {
            if (all.stream().anyMatch(saying -> saying.id().equals(id))) {
                remember(id);
            }
        }
    }

    private boolean fresh(Saying saying) {
        return !recent.contains(saying.id());
    }

    Optional<Saying> single(int figure, Occasion occasion, RandomGenerator random) {
        return pick(all.stream().filter(saying -> saying.figure() == figure && saying.occasion() == occasion
            && saying.answerTo().isEmpty()), random);
    }

    /** Haben sich die beiden noch etwas Neues zu sagen? */
    boolean hasDialogue(int one, int two) {
        return openings(one, two).findAny().isPresent();
    }

    /** Wortwechsel, den einer der beiden eröffnet. Leer, wenn alle ihre Wortwechsel erst kürzlich zu hören waren. */
    List<Saying> dialogue(int one, int two, RandomGenerator random) {
        Optional<Saying> next = pick(openings(one, two), random);
        if (next.isEmpty()) {
            return List.of();
        }
        int first = next.get().figure();
        int second = first == one ? two : one;
        List<Saying> chain = new ArrayList<>();
        while (next.isPresent() && chain.size() < MAX_CHAIN) {
            Saying said = next.get();
            chain.add(said);
            next = pick(answers(said, chain.size() % 2 == 1 ? second : first), random);
        }
        return chain;
    }

    private Stream<Saying> openings(int one, int two) {
        return all.stream().filter(saying -> saying.occasion().needsTwo() && saying.answerTo().isEmpty() && fresh(saying)
            && (saying.figure() == one && answers(saying, two).findAny().isPresent()
                || saying.figure() == two && answers(saying, one).findAny().isPresent()));
    }

    private Stream<Saying> answers(Saying saying, int figure) {
        return all.stream().filter(answer -> answer.answerTo().equals(saying.id()) && answer.figure() == figure);
    }

    private Optional<Saying> pick(Stream<Saying> candidates, RandomGenerator random) {
        List<Saying> choice = candidates.toList();
        if (choice.isEmpty()) {
            return Optional.empty();
        }
        List<Saying> fresh = choice.stream().filter(this::fresh).toList();
        // Waren alle schon dran, kommt der, der am längsten her ist
        List<String> order = List.copyOf(recent);
        return Optional.of(fresh.isEmpty()
            ? choice.stream().min(Comparator.comparingInt(saying -> order.indexOf(saying.id()))).orElseThrow()
            : fresh.get(random.nextInt(fresh.size())));
    }
}
