package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import java.util.List;
import java.util.UUID;

/** Zufall eines Orts an einem Tag. Gleiche Frage, gleiche Antwort, unabhängig von der Reihenfolge. */
record Luck(UUID place, long day) {

    double roll(String purpose) {
        return Dice.roll(place, purpose, day);
    }

    boolean chance(String purpose, double probability) {
        return roll(purpose) < probability;
    }

    int number(String purpose, int from, int to) {
        return from + (int) (roll(purpose) * (to - from + 1));
    }

    <T> T pick(String purpose, List<T> list) {
        return list.get((int) (roll(purpose) * list.size()));
    }
}
