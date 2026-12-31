package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import java.util.ArrayList;
import java.util.List;

/** Spielkarte. Der Wert geht von 2 bis 14, das ist das Ass. */
public record Card(int value, Suit suit) {

    public enum Suit {
        KREUZ("♣", false), PIK("♠", false), HERZ("♥", true), KARO("♦", true);

        private final String sign;
        private final boolean red;

        Suit(String sign, boolean red) {
            this.sign = sign;
            this.red = red;
        }

        public String sign() {
            return sign;
        }

        public boolean red() {
            return red;
        }
    }

    static final int LOWEST = 2;
    static final int ACE = 14;
    private static final String[] SHORT = {"B", "D", "K", "A"};
    private static final String[] ONE = {"Zwei", "Drei", "Vier", "Fünf", "Sechs", "Sieben", "Acht", "Neun", "Zehn", "Bube", "Dame",
        "König", "Ass"};
    private static final String[] MANY = {"Zweien", "Dreien", "Vieren", "Fünfen", "Sechsen", "Siebenen", "Achten", "Neunen",
        "Zehnen", "Buben", "Damen", "Könige", "Asse"};

    /** Alle 52, jedes Mal neu. */
    static List<Card> all() {
        List<Card> cards = new ArrayList<>();
        for (Suit suit : Suit.values()) {
            for (int value = LOWEST; value <= ACE; value++) {
                cards.add(new Card(value, suit));
            }
        }
        return cards;
    }

    /** Was in der Ecke der Karte steht. */
    public String corner() {
        return value <= 10 ? String.valueOf(value) : SHORT[value - 11];
    }

    static String one(int value) {
        return ONE[value - LOWEST];
    }

    static String many(int value) {
        return MANY[value - LOWEST];
    }

    @Override
    public String toString() {
        return corner() + suit.sign();
    }
}
