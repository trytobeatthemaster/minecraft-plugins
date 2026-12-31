package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/** Ein Abend am Tisch: Plätze, Vorräte und eine Hand nach der anderen. Gleicher Startwert, gleicher Abend. */
public final class Match {

    /** Damit fängt jeder an */
    public static final int START = 20;
    /** In einer von so vielen Händen hat jemand etwas im Ärmel */
    private static final int CHEATS = 25;

    private final SplittableRandom random;
    private final Nature[] natures;
    private final int[] stacks;
    private int dealer;
    private Round round;

    public Match(int seats, long seed) {
        random = new SplittableRandom(seed);
        natures = new Nature[seats];
        stacks = new int[seats];
        dealer = random.nextInt(seats);
    }

    /** Setzt sich auf einen freien Platz und spielt ab der nächsten Hand mit. */
    public void sit(int seat, Nature nature) {
        natures[seat] = nature;
        stacks[seat] = START;
    }

    /** Steht auf und nimmt mit, was noch vor ihm liegt. Das ist die Antwort. */
    public int stand(int seat) {
        if (round != null) {
            round.leave(seat);
        }
        int left = stacks[seat];
        stacks[seat] = 0;
        natures[seat] = null;
        return left;
    }

    public int stack(int seat) {
        return stacks[seat];
    }

    /** Es sitzen noch zwei da, die etwas setzen können. */
    public boolean ready() {
        return seated().filter(seat -> stacks[seat] > 0).count() >= 2;
    }

    private IntStream seated() {
        return IntStream.range(0, natures.length).filter(seat -> natures[seat] != null);
    }

    /** Die nächste Hand. Die vorige muss vorbei sein. */
    public Round deal() {
        if (round != null && !round.over()) {
            throw new IllegalStateException("Die Hand läuft noch");
        }
        do {
            dealer = (dealer + 1) % stacks.length;
        } while (natures[dealer] == null || stacks[dealer] == 0);
        int[] players = seated().filter(seat -> stacks[seat] > 0).toArray();
        int cheater = random.nextInt(CHEATS) == 0 ? players[random.nextInt(players.length)] : -1;
        round = new Round(stacks, dealer, cheater, random.split());
        return round;
    }

    /** Was der, der gerade dran ist, nach seinem Wesen tun will. */
    public Move decide() {
        return natures[round.turn()].decide(round.view(round.turn()), random);
    }

    /** Alles, was gerade auf dem Tisch liegt. */
    int total() {
        return Arrays.stream(stacks).sum() + (round == null ? 0 : round.pot());
    }
}
