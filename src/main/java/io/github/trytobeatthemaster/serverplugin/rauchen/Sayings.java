package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/** Alle Sprüche aus rauchen/sprueche.csv und die Auswahl daraus. Was gerade erst dran war, kommt zuletzt wieder. */
final class Sayings {

    static final String FILE = "/rauchen/sprueche.csv";
    private static final String HEADER = "Kennung;";
    private static final int MAX_CHAIN = 4;

    private final List<Saying> all;
    private final Deque<String> recent = new ArrayDeque<>();

    Sayings(List<Saying> all) {
        this.all = List.copyOf(all);
    }

    static Sayings load() {
        try (InputStream stream = Sayings.class.getResourceAsStream(FILE);
             BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return new Sayings(parse(reader.lines().toList()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Saying> parse(List<String> lines) {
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
                parts[3].strip(), parts[4].strip());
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

    /** Jeder Dorfbewohner ist immer dieselbe Figur. */
    static int figure(UUID villager) {
        return Math.floorMod(villager.hashCode(), Saying.FIGURES) + 1;
    }

    Optional<Saying> single(int figure, Occasion occasion, RandomGenerator random) {
        return pick(all.stream().filter(saying -> saying.figure() == figure && saying.occasion() == occasion
            && saying.answerTo().isEmpty()), random);
    }

    /** Wortwechsel, den first eröffnet und second beantwortet. Leer, wenn die beiden sich nichts zu sagen haben. */
    List<Saying> dialogue(int first, int second, RandomGenerator random) {
        if (first == second) {
            return List.of();
        }
        Optional<Saying> next = pick(all.stream().filter(saying -> saying.figure() == first
            && saying.occasion() == Occasion.ZU_ZWEIT && saying.answerTo().isEmpty()
            && answers(saying, second).findAny().isPresent()), random);
        List<Saying> chain = new ArrayList<>();
        while (next.isPresent() && chain.size() < MAX_CHAIN) {
            Saying said = next.get();
            chain.add(said);
            next = pick(answers(said, chain.size() % 2 == 1 ? second : first), random);
        }
        return chain;
    }

    private Stream<Saying> answers(Saying saying, int figure) {
        return all.stream().filter(answer -> answer.answerTo().equals(saying.id()) && answer.figure() == figure);
    }

    private Optional<Saying> pick(Stream<Saying> candidates, RandomGenerator random) {
        List<Saying> choice = candidates.toList();
        if (choice.isEmpty()) {
            return Optional.empty();
        }
        List<Saying> fresh = choice.stream().filter(saying -> !recent.contains(saying.id())).toList();
        // Waren alle schon dran, kommt der, der am längsten her ist
        List<String> order = List.copyOf(recent);
        Saying picked = fresh.isEmpty()
            ? choice.stream().min(Comparator.comparingInt(saying -> order.indexOf(saying.id()))).orElseThrow()
            : fresh.get(random.nextInt(fresh.size()));
        recent.remove(picked.id());
        recent.addLast(picked.id());
        if (recent.size() > all.size() / 2) {
            recent.removeFirst();
        }
        return Optional.of(picked);
    }
}
