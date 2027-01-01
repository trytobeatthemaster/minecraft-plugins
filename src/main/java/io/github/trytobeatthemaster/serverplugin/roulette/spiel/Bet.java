package io.github.trytobeatthemaster.serverplugin.roulette.spiel;

import java.util.List;

/** Worauf man setzt. Zwei Wetten auf dieselben Zahlen sind gleich. */
public record Bet(String title, List<Integer> numbers) {

    public Bet {
        numbers = numbers.stream().sorted().toList();
    }

    /** So viel gibt es zusätzlich zum Einsatz zurück. Alle Wetten sind gleich gut, die Null ist der Vorteil der Bank. */
    public int factor() {
        return 36 / numbers.size() - 1;
    }

    public boolean wins(int number) {
        return numbers.contains(number);
    }
}
