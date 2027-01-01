package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Was ein Spieler weiß, wenn er dran ist, und nicht mehr.
 *
 * @param hand      seine zwei Karten
 * @param board     Karten für alle, null bis fünf
 * @param opponents so viele sind außer ihm noch dabei
 * @param toCall    so viel kostet das Mitgehen, höchstens sein ganzer Vorrat
 * @param mayRaise  Erhöhen ist noch erlaubt und möglich
 * @param pot       alles, was schon in der Mitte liegt
 * @param stack     was er noch vor sich hat
 * @param paid      was er in dieser Hand schon gesetzt hat
 * @param whim      seine Laune in dieser Hand, 0 bis 1
 */
public record View(List<Card> hand, List<Card> board, int opponents, int toCall, boolean mayRaise, int pot, int stack, int paid,
                   double whim) {

    private static final int SAMPLES = 40;

    /** Hat heute schon ordentlich verloren. */
    boolean behind() {
        return stack + paid <= Match.START * 3 / 4;
    }

    /**
     * Geschätzter Anteil am Topf, 0 bis 1: Der Rest wird oft genug zu Ende gemischt. Eine durchschnittliche Hand hat gegen drei
     * andere also ein Viertel.
     */
    double chance(RandomGenerator random) {
        List<Card> rest = Card.all();
        rest.removeAll(hand);
        rest.removeAll(board);
        Card[] mine = new Card[7];
        List<Card> seven = Arrays.asList(mine);
        double share = 0;
        for (int i = 0; i < SAMPLES; i++) {
            int drawn = 0;
            hand.toArray(mine);
            for (int j = 0; j < 5; j++) {
                mine[2 + j] = j < board.size() ? board.get(j) : draw(rest, drawn++, random);
            }
            Rank own = Rank.of(seven);
            int equal = 1;
            for (int other = 0; other < opponents && equal > 0; other++) {
                mine[0] = draw(rest, drawn++, random);
                mine[1] = draw(rest, drawn++, random);
                int compared = Rank.of(seven).compareTo(own);
                equal = compared > 0 ? 0 : compared == 0 ? equal + 1 : equal;
            }
            share += equal == 0 ? 0 : 1.0 / equal;
        }
        return share / SAMPLES;
    }

    private static Card draw(List<Card> cards, int place, RandomGenerator random) {
        int other = random.nextInt(place, cards.size());
        Card card = cards.set(other, cards.get(place));
        cards.set(place, card);
        return card;
    }
}
