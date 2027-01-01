package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Card.Suit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class RankTest {

    /** Zum Beispiel "Ah 10d 3c", h ist Herz, d Karo, c Kreuz, s Pik. */
    static List<Card> cards(String text) {
        return Stream.of(text.split(" ")).map(one -> {
            String value = one.substring(0, one.length() - 1);
            Suit suit = Suit.values()["cshd".indexOf(one.charAt(one.length() - 1))];
            int number = "BDKA".contains(value) ? 11 + "BDKA".indexOf(value) : Integer.parseInt(value);
            return new Card(number, suit);
        }).toList();
    }

    private static Rank rank(String text) {
        return Rank.of(cards(text));
    }

    private static void beats(String better, String worse) {
        assertTrue(rank(better).compareTo(rank(worse)) > 0, better + " schlägt " + worse);
    }

    @Test
    void namesWhatIsOnTheTable() {
        assertEquals("Höchste Karte König", rank("Kh 10d 3c 5s 7h 9c 2d").title());
        assertEquals("Zwei Damen", rank("Dh Dd 3c 5s 7h 9c 2d").title());
        assertEquals("Zwei Paare, Damen und Achten", rank("Dh Dd 8c 8s 7h 7c 2d").title());
        assertEquals("Drei Vieren", rank("4h 4d 4c 5s Kh 9c 2d").title());
        assertEquals("Straße bis Fünf", rank("Ah 2d 3c 4s 5h Kc Kd").title());
        assertEquals("Straße bis Ass", rank("Ah Kd Dc Bs 10h 2c 2d").title());
        assertEquals("Flush mit Bube", rank("Bh 9h 7h 3h 2h Ac Ad").title());
        assertEquals("Full House, Zehnen und Asse", rank("10h 10d 10c As Ah Kc Kd").title());
        assertEquals("Full House, Asse und Könige", rank("Kh Kd Kc As Ah Ac 2d").title());
        assertEquals("Vier Siebenen", rank("7h 7d 7c 7s Ah Ac 2d").title());
        assertEquals("Straight Flush bis Fünf", rank("Ah 2h 3h 4h 5h 6c 7d").title());
        assertEquals("Royal Flush", rank("As Ks Ds Bs 10s 9s 2d").title());
        // Keine Straße um die Ecke
        assertEquals("Höchste Karte Ass", rank("Dh Kd Ac 2s 3h 9c 7d").title());
    }

    @Test
    void sideCardsDecide() {
        beats("Dh Dd Ac 5s 4h", "Dc Ds Kc Bs 10h");
        beats("Dh Dd 8c 8s 7h", "Dc Ds 8h 8d 6h");
        beats("9h 9d 9c 9s 3h", "9h 9d 9c 9s 2h");
        beats("Ah 9h 7h 5h 3h", "Ac 9c 7c 5c 2c");
        beats("6h 5d 4c 3s 2h", "Ah 2d 3c 4s 5h");
        assertEquals(rank("Ah Kd 9c 8s 7h 3c 2d"), rank("Ac Ks 9h 8d 7c 4h 2s"));
    }

    /** Wie oft es jede Hand unter allen 2 598 960 gibt, ist bekannt. */
    @Test
    void countsEveryHand() {
        List<Card> deck = Card.all();
        int[] found = new int[Rank.Kind.values().length];
        for (int a = 0; a < 52; a++) {
            for (int b = 0; b < a; b++) {
                for (int c = 0; c < b; c++) {
                    for (int d = 0; d < c; d++) {
                        for (int e = 0; e < d; e++) {
                            found[Rank.of(List.of(deck.get(a), deck.get(b), deck.get(c), deck.get(d), deck.get(e))).kind().ordinal()]++;
                        }
                    }
                }
            }
        }
        assertArrayEquals(new int[] {1_302_540, 1_098_240, 123_552, 54_912, 10_200, 5_108, 3_744, 624, 40}, found);
    }

    @Test
    void sevenCardsAreWorthTheirBestFive() {
        Random random = new Random(3);
        List<Card> deck = Card.all();
        for (int i = 0; i < 20_000; i++) {
            Collections.shuffle(deck, random);
            List<Card> seven = deck.subList(0, 7);
            Rank best = new Rank(0);
            for (int a = 0; a < 7; a++) {
                for (int b = 0; b < a; b++) {
                    List<Card> five = new ArrayList<>(seven);
                    five.remove(a);
                    five.remove(b);
                    best = Collections.max(List.of(best, Rank.of(five)));
                }
            }
            assertEquals(best, Rank.of(seven), seven.toString());
        }
    }
}
