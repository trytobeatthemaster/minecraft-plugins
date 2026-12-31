package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Arrays;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/** Persönlichkeit. Steht mit der Geburt fest und ändert sich nie. */
public final class Traits {

    public static final int MAX = 2;

    private int[] values;

    private Traits(int[] values) {
        this.values = values;
    }

    // Für das Laden aus einer Datei
    @SuppressWarnings("unused")
    private Traits() {
        this(new int[0]);
    }

    public static Traits of(int... values) {
        return new Traits(values.clone());
    }

    public static Traits of(UUID id) {
        RandomGenerator random = Dice.of(id, "wesen");
        return new Traits(Arrays.stream(Trait.values()).mapToInt(trait -> random.nextInt(2 * MAX + 1) - MAX).toArray());
    }

    /** Mittel der Eltern, um höchstens eins verschoben. */
    public static Traits child(Traits mother, Traits father, UUID id) {
        RandomGenerator random = Dice.of(id, "wesen");
        return new Traits(Arrays.stream(Trait.values())
            .mapToInt(trait -> Math.clamp(Math.round((mother.get(trait) + father.get(trait)) / 2f) + random.nextInt(3) - 1,
                -MAX, MAX)).toArray());
    }

    /** Fehlt eine Achse in einer älteren Datei, ist sie unauffällig. */
    public int get(Trait trait) {
        return trait.ordinal() < values.length ? values[trait.ordinal()] : 0;
    }

    public String describe() {
        String words = Arrays.stream(Trait.values()).map(trait -> trait.word(get(trait))).filter(word -> !word.isEmpty())
            .collect(Collectors.joining(", "));
        return words.isEmpty() ? "ausgeglichen" : words;
    }
}
