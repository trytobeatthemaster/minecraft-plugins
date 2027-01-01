package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Nature;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/** Alle Sprüche aus pokern/sprueche.csv und die Auswahl daraus. Was gerade erst zu hören war, kommt zuletzt wieder. */
final class Sayings {

    /** Wann etwas gesagt wird. MORGEN: der Verlierer am Tag danach */
    enum Occasion {
        BEGINN, ERHOEHEN, MITGEHEN, PASSEN, ALLES, FALSCH, GEWINN, VERLUST, PLEITE, ERWISCHT, BESUCH, KIEBITZ, FORT, SCHLUSS, MORGEN
    }

    /**
     * @param nature   wer das sagt, null für jeden
     * @param answerTo Kennung des Spruchs davor, leer wenn er für sich steht
     */
    record Saying(String id, Nature nature, Occasion occasion, String answerTo, String text) {
    }

    static final int MAX_LENGTH = 90;
    private static final String FILE = "/pokern/sprueche.csv";
    private static final String HEADER = "Kennung;";
    private static final String ANYONE = "ALLE";

    private final List<Saying> all;
    private final Deque<String> recent = new ArrayDeque<>();

    Sayings(List<Saying> all) {
        this.all = List.copyOf(all);
    }

    static Sayings load() {
        try (InputStream stream = Sayings.class.getResourceAsStream(FILE)) {
            if (stream == null) {
                throw new IllegalStateException(FILE + " fehlt");
            }
            return new Sayings(parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8).lines().toList()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Saying> parse(List<String> lines) {
        List<Saying> sayings = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith(HEADER)) {
                continue;
            }
            String[] parts = line.split(";", 5);
            if (parts.length < 5 || !parts[0].matches("[a-z0-9_]{1,32}")
                || sayings.stream().anyMatch(saying -> saying.id().equals(parts[0]))) {
                throw new IllegalArgumentException("Zeile unvollständig oder Kennung doppelt: " + line);
            }
            sayings.add(new Saying(parts[0], parts[1].equals(ANYONE) ? null : Nature.valueOf(parts[1]), Occasion.valueOf(parts[2]),
                parts[3], parts[4].strip()));
        }
        return sayings;
    }

    List<Saying> all() {
        return all;
    }

    Optional<Saying> pick(Nature nature, Occasion occasion, RandomGenerator random) {
        return pick(all.stream().filter(saying -> saying.occasion() == occasion && saying.answerTo().isEmpty()), nature, random);
    }

    /** Was darauf zu sagen ist. */
    Optional<Saying> answer(Saying before, Nature nature, RandomGenerator random) {
        return pick(all.stream().filter(saying -> saying.answerTo().equals(before.id())), nature, random);
    }

    /** Waren alle schon dran, kommt der, der am längsten her ist. */
    private Optional<Saying> pick(Stream<Saying> candidates, Nature nature, RandomGenerator random) {
        List<Saying> choice = candidates.filter(saying -> saying.nature() == null || saying.nature() == nature).toList();
        if (choice.isEmpty()) {
            return Optional.empty();
        }
        List<Saying> fresh = choice.stream().filter(saying -> !recent.contains(saying.id())).toList();
        List<String> order = List.copyOf(recent);
        Saying chosen = fresh.isEmpty()
            ? choice.stream().min(Comparator.comparingInt(saying -> order.indexOf(saying.id()))).orElseThrow()
            : fresh.get(random.nextInt(fresh.size()));
        recent.remove(chosen.id());
        recent.addLast(chosen.id());
        if (recent.size() > all.size() / 2) {
            recent.removeFirst();
        }
        return Optional.of(chosen);
    }
}
