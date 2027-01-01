package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/**
 * Eine Hand Texas Hold'em mit festem Limit, Schritt für Schritt: Ist jemand dran ({@link #turn}), wartet sie auf {@link #act},
 * sonst geht es mit {@link #next} weiter, bis sie vorbei ist. Vereinfacht ist nur, dass nach einem zu kleinen letzten Einsatz alle
 * noch einmal erhöhen dürfen.
 */
public final class Round {

    static final int SMALL_BLIND = 1;
    static final int BET = 2;
    /** So oft wird je Setzrunde höchstens erhöht */
    static final int RAISES = 3;
    private static final int NOBODY = -1;
    /** Neue Karten vor der zweiten, dritten und vierten Setzrunde */
    private static final int[] BOARD = {3, 1, 1};

    private enum Stage { GEBEN, GRUNDEINSATZ, SETZEN, AUFDECKEN, VORBEI }

    /** Gehört dem {@link Match}, wird hier verändert */
    private final int[] stacks;
    private final int dealer;
    private final int cheater;
    private final boolean[] in;
    /** Eingesetzt in dieser Hand und davon in dieser Setzrunde */
    private final int[] paid;
    private final int[] bet;
    private final boolean[] acted;
    private final double[] whims;
    private final List<List<Card>> hands = new ArrayList<>();
    private final Deque<Card> deck;
    private final List<Card> board = new ArrayList<>();
    private final Deque<Integer> shows = new ArrayDeque<>();
    private Stage stage = Stage.GEBEN;
    private int street;
    private int high;
    private int raises;
    private int turn = NOBODY;

    /**
     * @param stacks  Vorrat je Platz, wer nichts hat, spielt nicht mit. Mindestens zwei müssen etwas haben
     * @param cheater dieser Platz tauscht vor dem Aufdecken eine Karte aus, -1 für niemanden
     */
    Round(int[] stacks, int dealer, int cheater, RandomGenerator random) {
        this.stacks = stacks;
        this.dealer = dealer;
        this.cheater = cheater;
        int seats = stacks.length;
        in = new boolean[seats];
        paid = new int[seats];
        bet = new int[seats];
        acted = new boolean[seats];
        whims = random.doubles(seats).toArray();
        List<Card> cards = Card.all();
        for (int i = cards.size(); i > 1; i--) {
            Collections.swap(cards, i - 1, random.nextInt(i));
        }
        deck = new ArrayDeque<>(cards);
        for (int seat = 0; seat < seats; seat++) {
            in[seat] = stacks[seat] > 0;
            hands.add(in[seat] ? new ArrayList<>(List.of(deck.pop(), deck.pop())) : List.of());
        }
        if (live() < 2) {
            throw new IllegalArgumentException("Allein kann man nicht spielen");
        }
    }

    // ------------------------------------------------------------ Was man sieht

    /** Wer dran ist, -1 wenn niemand entscheiden muss. */
    public int turn() {
        return turn;
    }

    public boolean over() {
        return stage == Stage.VORBEI;
    }

    /** Hat Karten und noch nicht gepasst. */
    public boolean plays(int seat) {
        return in[seat];
    }

    public List<Card> hand(int seat) {
        return List.copyOf(hands.get(seat));
    }

    public List<Card> board() {
        return List.copyOf(board);
    }

    /** Was in der Mitte liegt. */
    public int pot() {
        return over() ? 0 : Arrays.stream(paid).sum();
    }

    public View view(int seat) {
        return new View(hand(seat), board(), live() - 1, Math.min(high - bet[seat], stacks[seat]), mayRaise(seat), pot(), stacks[seat],
            paid[seat], whims[seat]);
    }

    private int live() {
        return (int) players().filter(seat -> in[seat]).count();
    }

    private IntStream players() {
        return IntStream.range(0, stacks.length);
    }

    /** Alle Plätze reihum, der übergebene zuletzt. */
    private IntStream after(int seat) {
        return IntStream.rangeClosed(1, stacks.length).map(step -> (seat + step) % stacks.length);
    }

    private boolean mayRaise(int seat) {
        return raises < RAISES && stacks[seat] > high - bet[seat]
            && players().anyMatch(other -> other != seat && in[other] && stacks[other] > 0);
    }

    // ------------------------------------------------------------------ Ablauf

    /** Der nächste Schritt, bei dem niemand etwas entscheidet. */
    public Event next() {
        if (turn != NOBODY || over()) {
            throw new IllegalStateException("Erst ist jemand dran, oder es ist vorbei");
        }
        return switch (stage) {
            case GEBEN -> {
                stage = Stage.GRUNDEINSATZ;
                yield new Event.Dealt();
            }
            case GRUNDEINSATZ -> live() == 1 ? settle() : blinds();
            case SETZEN -> live() == 1 ? settle() : street <= BOARD.length ? open() : show();
            case AUFDECKEN -> show();
            case VORBEI -> throw new IllegalStateException();
        };
    }

    private Event blinds() {
        int[] order = after(dealer).filter(seat -> in[seat]).toArray();
        // Zu zweit setzt der Geber den kleinen und ist danach zuerst dran
        int small = order.length == 2 ? order[1] : order[0];
        int big = order.length == 2 ? order[0] : order[1];
        pay(small, SMALL_BLIND);
        pay(big, BET);
        stage = Stage.SETZEN;
        high = BET;
        street = 1;
        turn = following(big);
        return new Event.Blinds(small, big);
    }

    private Event open() {
        List<Card> fresh = new ArrayList<>();
        for (int i = 0; i < BOARD[street - 1]; i++) {
            fresh.add(deck.pop());
        }
        board.addAll(fresh);
        street++;
        Arrays.fill(bet, 0);
        Arrays.fill(acted, false);
        high = 0;
        raises = 0;
        turn = following(dealer);
        return new Event.Board(fresh);
    }

    /** Wer nach diesem Platz noch etwas zu entscheiden hat. */
    private int following(int seat) {
        if (live() == 1) {
            return NOBODY;
        }
        boolean alone = players().filter(other -> in[other] && stacks[other] > 0).count() < 2;
        return after(seat).filter(other -> in[other] && stacks[other] > 0
            && (bet[other] < high || !acted[other] && !alone)).findFirst().orElse(NOBODY);
    }

    /** Der, der dran ist, tut das. Nicht erlaubtes Erhöhen gilt als Mitgehen. */
    public Event act(Move move) {
        int seat = turn;
        int before = stacks[seat];
        boolean raise = move == Move.ERHOEHEN && mayRaise(seat);
        if (move == Move.PASSEN) {
            in[seat] = false;
        } else {
            // Ab der vierten Karte in der Mitte wird es doppelt so teuer
            pay(seat, high - bet[seat] + (raise ? street > 2 ? 2 * BET : BET : 0));
        }
        if (bet[seat] > high) {
            high = bet[seat];
            raises++;
        }
        acted[seat] = true;
        turn = following(seat);
        return new Event.Moved(seat, raise || move != Move.ERHOEHEN ? move : Move.MITGEHEN, before - stacks[seat],
            move != Move.PASSEN && stacks[seat] == 0);
    }

    private void pay(int seat, int amount) {
        int real = Math.min(amount, stacks[seat]);
        stacks[seat] -= real;
        paid[seat] += real;
        bet[seat] += real;
    }

    /** Steht mitten in der Hand auf: Seine Karten sind weg, was er gesetzt hat, bleibt. Der Letzte bekommt noch den Topf. */
    void leave(int seat) {
        if (over() || !in[seat] || live() == 1) {
            return;
        }
        in[seat] = false;
        if (turn == seat || live() == 1) {
            turn = following(seat);
        }
    }

    // --------------------------------------------------------------- Aufdecken

    private Event show() {
        if (stage != Stage.AUFDECKEN) {
            stage = Stage.AUFDECKEN;
            after(dealer).filter(seat -> in[seat]).forEach(shows::add);
            if (cheater != NOBODY && in[cheater]) {
                hands.get(cheater).set(0, Collections.max(board, Comparator.comparingInt(Card::value)));
            }
        }
        while (!shows.isEmpty()) {
            int seat = shows.pop();
            if (in[seat] && live() > 1) {
                return new Event.Shown(seat, rank(seat));
            }
        }
        if (cheater != NOBODY && in[cheater] && live() > 1) {
            players().forEach(seat -> stacks[seat] += paid[seat]);
            stage = Stage.VORBEI;
            return new Event.Cheated(cheater, hands.get(cheater).getFirst());
        }
        return settle();
    }

    private Rank rank(int seat) {
        List<Card> cards = new ArrayList<>(board);
        cards.addAll(hands.get(seat));
        return Rank.of(cards);
    }

    /** Haupttopf und Nebentöpfe: Um jede Schicht spielen nur die, die sie bezahlt haben. */
    private Event settle() {
        stage = Stage.VORBEI;
        Map<Integer, Integer> gains = new TreeMap<>();
        boolean contest = live() > 1;
        int[] levels = players().filter(seat -> in[seat]).map(seat -> paid[seat]).distinct().sorted().toArray();
        Rank best = null;
        int below = 0;
        for (int i = 0; i < levels.length; i++) {
            int from = below;
            // Wer gegangen ist, kann mehr gesetzt haben als alle, die noch da sind
            int to = i == levels.length - 1 ? Integer.MAX_VALUE : levels[i];
            int level = levels[i];
            int part = Arrays.stream(paid).map(sum -> Math.clamp(sum, from, to) - from).sum();
            int[] entitled = after(dealer).filter(seat -> in[seat] && paid[seat] >= level).toArray();
            Rank top = contest ? Arrays.stream(entitled).mapToObj(this::rank).max(Comparator.naturalOrder()).orElseThrow() : null;
            int[] winners = Arrays.stream(entitled).filter(seat -> top == null || rank(seat).equals(top)).toArray();
            for (int j = 0; j < winners.length; j++) {
                // Was sich nicht teilen lässt, bekommen die Ersten nach dem Geber
                gains.merge(winners[j], part / winners.length + (j < part % winners.length ? 1 : 0), Integer::sum);
            }
            best = best == null ? top : best;
            below = level;
        }
        gains.forEach((seat, gain) -> stacks[seat] += gain);
        return new Event.Won(gains, best);
    }
}
