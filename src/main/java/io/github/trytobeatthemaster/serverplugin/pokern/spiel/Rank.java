package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import java.util.List;

/** Was die besten fünf Karten wert sind. Oben steht die Art, darunter je vier Bit die Karten in der Reihenfolge, in der sie zählen. */
public record Rank(int score) implements Comparable<Rank> {

    public enum Kind {
        HOECHSTE_KARTE, PAAR, ZWEI_PAARE, DRILLING, STRASSE, FLUSH, FULL_HOUSE, VIERLING, STRAIGHT_FLUSH
    }

    private static final int HAND = 5;
    private static final int KIND_SHIFT = 4 * HAND;

    /** Fünf bis sieben Karten. */
    static Rank of(List<Card> cards) {
        int[] counts = new int[Card.ACE + 1];
        int[] suits = new int[Card.Suit.values().length];
        int all = 0;
        for (Card card : cards) {
            counts[card.value()]++;
            suits[card.suit().ordinal()] |= 1 << card.value();
            all |= 1 << card.value();
        }
        int flush = 0;
        for (int suit : suits) {
            flush = Integer.bitCount(suit) >= HAND ? suit : flush;
        }
        if (straight(flush) > 0) {
            return rank(Kind.STRAIGHT_FLUSH, 0, 0, straight(flush));
        }
        int four = most(counts, 4, 0);
        if (four > 0) {
            return rank(Kind.VIERLING, all & ~(1 << four), 1, four);
        }
        int three = most(counts, 3, 0);
        int pair = most(counts, 2, three);
        if (three > 0 && pair > 0) {
            return rank(Kind.FULL_HOUSE, 0, 0, three, pair);
        }
        if (flush != 0) {
            return rank(Kind.FLUSH, flush, HAND);
        }
        if (straight(all) > 0) {
            return rank(Kind.STRASSE, 0, 0, straight(all));
        }
        if (three > 0) {
            return rank(Kind.DRILLING, all & ~(1 << three), 2, three);
        }
        int second = pair == 0 ? 0 : most(counts, 2, pair);
        if (second > 0) {
            return rank(Kind.ZWEI_PAARE, all & ~(1 << pair) & ~(1 << second), 1, pair, second);
        }
        return pair > 0 ? rank(Kind.PAAR, all & ~(1 << pair), 3, pair) : rank(Kind.HOECHSTE_KARTE, all, HAND);
    }

    /** Höchster Wert, den es mindestens so oft gibt, 0 wenn keinen. */
    private static int most(int[] counts, int times, int except) {
        for (int value = Card.ACE; value >= Card.LOWEST; value--) {
            if (counts[value] >= times && value != except) {
                return value;
            }
        }
        return 0;
    }

    /** Höchste Karte der Straße, 0 ohne Straße. Das Ass zählt auch als Eins. */
    private static int straight(int values) {
        int row = values | (values >> Card.ACE & 1) << 1;
        for (int high = Card.ACE; high >= HAND; high--) {
            int needed = 0b11111 << high - HAND + 1;
            if ((row & needed) == needed) {
                return high;
            }
        }
        return 0;
    }

    /** @param rest aus diesen Werten kommen die höchsten so vielen Beikarten dazu */
    private static Rank rank(Kind kind, int rest, int kickers, int... main) {
        int score = kind.ordinal();
        int filled = 0;
        for (int value : main) {
            score = score << 4 | value;
            filled++;
        }
        int left = rest;
        for (int i = 0; i < kickers && left != 0; i++) {
            int high = 31 - Integer.numberOfLeadingZeros(left);
            left &= ~(1 << high);
            score = score << 4 | high;
            filled++;
        }
        return new Rank(score << 4 * (HAND - filled));
    }

    public Kind kind() {
        return Kind.values()[score >> KIND_SHIFT];
    }

    private int value(int place) {
        return score >> 4 * (HAND - 1 - place) & 15;
    }

    @Override
    public int compareTo(Rank other) {
        return Integer.compare(score, other.score);
    }

    /** Wie man es am Tisch ansagt. */
    public String title() {
        int first = value(0);
        return switch (kind()) {
            case HOECHSTE_KARTE -> "Höchste Karte " + Card.one(first);
            case PAAR -> "Zwei " + Card.many(first);
            case ZWEI_PAARE -> "Zwei Paare, " + Card.many(first) + " und " + Card.many(value(1));
            case DRILLING -> "Drei " + Card.many(first);
            case STRASSE -> "Straße bis " + Card.one(first);
            case FLUSH -> "Flush mit " + Card.one(first);
            case FULL_HOUSE -> "Full House, " + Card.many(first) + " und " + Card.many(value(1));
            case VIERLING -> "Vier " + Card.many(first);
            case STRAIGHT_FLUSH -> first == Card.ACE ? "Royal Flush" : "Straight Flush bis " + Card.one(first);
        };
    }
}
