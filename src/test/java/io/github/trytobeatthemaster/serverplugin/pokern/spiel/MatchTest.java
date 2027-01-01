package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class MatchTest {

    private static final int EVENINGS = 1000;
    private static final int HANDS = 5;
    private static final int SEATS = 4;

    private static Match full(long seed) {
        Match match = new Match(SEATS, seed);
        Nature[] natures = Nature.values();
        for (int seat = 0; seat < SEATS; seat++) {
            match.sit(seat, natures[(int) ((seed + seat) % natures.length)]);
        }
        return match;
    }

    /** Spielt eine Hand zu Ende und prüft dabei, dass nichts entsteht oder verschwindet. */
    private static List<Event> play(Match match) {
        int total = match.total();
        Round round = match.deal();
        List<Event> events = new ArrayList<>();
        while (!round.over()) {
            events.add(round.turn() < 0 ? round.next() : round.act(match.decide()));
            assertEquals(total, match.total(), events::toString);
            assertTrue(events.size() < 100, "Die Hand hört nicht auf");
        }
        return events;
    }

    @Test
    void aThousandEveningsKeepAllStakes() {
        Set<Class<?>> seen = new HashSet<>();
        Set<Rank.Kind> kinds = new HashSet<>();
        int steps = 0;
        int most = 0;
        int hands = 0;
        for (int seed = 0; seed < EVENINGS; seed++) {
            Match match = full(seed);
            for (int hand = 0; hand < HANDS && match.ready(); hand++) {
                List<Event> events = play(match);
                hands++;
                steps += events.size();
                most = Math.max(most, events.size());
                for (Event event : events) {
                    seen.add(event.getClass());
                    if (event instanceof Event.Shown shown) {
                        kinds.add(shown.rank().kind());
                    }
                }
                Event last = events.getLast();
                assertTrue(last instanceof Event.Won || last instanceof Event.Cheated, last::toString);
            }
            assertEquals(SEATS * Match.START, match.total());
        }
        assertEquals(Set.of(Event.class.getPermittedSubclasses()), seen);
        assertTrue(kinds.size() >= 7, kinds::toString);
        // Eine Hand soll am Tisch etwa eine halbe Minute dauern
        assertTrue(steps / hands < 25, "Im Schnitt " + steps / hands + " Schritte, höchstens " + most);
    }

    @Test
    void sameSeedSameEvening() {
        for (int seed = 0; seed < 50; seed++) {
            Match one = full(seed);
            Match two = full(seed);
            assertEquals(play(one), play(two));
        }
        assertNotEquals(play(full(1)), play(full(6)));
    }

    /** Aufstehen geht jederzeit, auch mitten in der Hand und wenn man gerade dran ist. */
    @Test
    void anyoneMayLeaveAtAnyTime() {
        Random random = new Random(5);
        for (int seed = 0; seed < 3000; seed++) {
            Match match = full(seed);
            int total = match.total();
            int taken = 0;
            Round round = match.deal();
            List<Integer> seated = new ArrayList<>(List.of(0, 1, 2, 3));
            for (int step = 0; !round.over(); step++) {
                assertTrue(step < 100);
                if (random.nextInt(6) == 0 && seated.size() > 1) {
                    int seat = seated.remove(random.nextInt(seated.size()));
                    taken += match.stand(seat);
                    assertNotEquals(seat, round.turn());
                } else {
                    Event event = round.turn() < 0 ? round.next() : round.act(match.decide());
                    if (event instanceof Event.Shown shown) {
                        assertTrue(seated.contains(shown.seat()));
                    }
                }
                assertEquals(total, match.total() + taken);
            }
        }
    }

    @Test
    void onlyWhoPaidCanWinTheSidePot() {
        int sidePots = 0;
        for (int seed = 0; seed < 4000; seed++) {
            int[] stacks = {3, 9, 20, 0};
            Round round = new Round(stacks, 0, -1, new SplittableRandom(seed));
            assertFalse(round.plays(3));
            while (!round.over()) {
                Event event = round.turn() < 0 ? round.next() : round.act(Move.ERHOEHEN);
                if (event instanceof Event.Won won) {
                    assertTrue(won.gains().getOrDefault(0, 0) <= 9, "Wer 3 setzt, bekommt von jedem höchstens 3");
                    assertTrue(won.gains().getOrDefault(1, 0) <= 21);
                    sidePots += won.gains().size() > 1 ? 1 : 0;
                }
            }
            assertEquals(32, Arrays.stream(stacks).sum());
        }
        assertTrue(sidePots > 1000);
    }

    @Test
    void sharesEqualHands() {
        int shared = 0;
        for (int seed = 0; seed < 4000; seed++) {
            int[] stacks = {20, 20};
            Round round = new Round(stacks, 0, -1, new SplittableRandom(seed));
            List<Rank> shown = new ArrayList<>();
            while (!round.over()) {
                Event event = round.turn() < 0 ? round.next() : round.act(Move.MITGEHEN);
                if (event instanceof Event.Shown one) {
                    shown.add(one.rank());
                }
            }
            boolean equal = shown.getFirst().equals(shown.getLast());
            assertEquals(equal, stacks[0] == 20);
            shared += equal ? 1 : 0;
        }
        assertTrue(shared > 50);
    }

    @Test
    void blindsAndOrderFollowTheRules() {
        Round four = new Round(new int[] {20, 20, 20, 20}, 1, -1, new SplittableRandom(1));
        four.next();
        assertEquals(new Event.Blinds(2, 3), four.next());
        assertEquals(0, four.turn());
        assertEquals(2, four.view(0).toCall());
        for (int i = 0; i < 4; i++) {
            four.act(Move.MITGEHEN);
        }
        assertEquals(3, ((Event.Board) four.next()).cards().size());
        assertEquals(2, four.turn());
        for (int i = 0; i < Round.RAISES; i++) {
            assertTrue(four.view(four.turn()).mayRaise());
            assertEquals(Move.ERHOEHEN, ((Event.Moved) four.act(Move.ERHOEHEN)).move());
        }
        assertFalse(four.view(four.turn()).mayRaise());
        assertEquals(new Event.Moved(1, Move.MITGEHEN, 6, false), four.act(Move.ERHOEHEN));

        Round two = new Round(new int[] {20, 0, 20, 0}, 2, -1, new SplittableRandom(1));
        two.next();
        assertEquals(new Event.Blinds(2, 0), two.next(), "Zu zweit setzt der Geber den kleinen");
        assertEquals(2, two.turn());
        two.act(Move.MITGEHEN);
        two.act(Move.MITGEHEN);
        two.next();
        assertEquals(0, two.turn());
    }

    @Test
    void aCheatedHandDoesNotCount() {
        for (int seed = 0; seed < 200; seed++) {
            int[] stacks = {20, 20, 20};
            Round round = new Round(stacks, 0, 1, new SplittableRandom(seed));
            Event last = null;
            while (!round.over()) {
                last = round.turn() < 0 ? round.next() : round.act(Move.MITGEHEN);
            }
            Event.Cheated event = (Event.Cheated) last;
            assertTrue(round.board().contains(event.card()) && round.hand(1).contains(event.card()));
            assertEquals(List.of(20, 20, 20), Arrays.stream(stacks).boxed().toList());
        }
    }

    /** Man soll am Tisch merken, wer wer ist. */
    @Test
    void naturesPlayDifferently() {
        Map<Nature, int[]> moves = new EnumMap<>(Nature.class);
        for (int seed = 0; seed < EVENINGS; seed++) {
            Match match = full(seed);
            for (int hand = 0; hand < HANDS && match.ready(); hand++) {
                Round round = match.deal();
                while (!round.over()) {
                    if (round.turn() < 0) {
                        round.next();
                    } else {
                        Nature nature = Nature.values()[(seed + round.turn()) % Nature.values().length];
                        Event.Moved moved = (Event.Moved) round.act(match.decide());
                        moves.computeIfAbsent(nature, key -> new int[3])[moved.move().ordinal()]++;
                    }
                }
            }
        }
        assertTrue(share(moves, Nature.BLUFFER, Move.ERHOEHEN) > 1.5 * share(moves, Nature.RUHIGER, Move.ERHOEHEN));
        assertTrue(share(moves, Nature.ANGSTHASE, Move.PASSEN) > 1.5 * share(moves, Nature.RUHIGER, Move.PASSEN));
        assertTrue(share(moves, Nature.SCHLECHTER_VERLIERER, Move.ERHOEHEN) > share(moves, Nature.RUHIGER, Move.ERHOEHEN));
        assertTrue(share(moves, Nature.AHNUNGSLOSER, Move.PASSEN) < 0.2);
    }

    private static double share(Map<Nature, int[]> moves, Nature nature, Move move) {
        return moves.get(nature)[move.ordinal()] / (double) Arrays.stream(moves.get(nature)).sum();
    }

    @Test
    void everyNatureOccurs() {
        Map<Nature, Integer> counts = new EnumMap<>(Nature.class);
        for (int brave = -2; brave <= 2; brave++) {
            for (int generous = -2; generous <= 2; generous++) {
                for (int silly = -2; silly <= 2; silly++) {
                    counts.merge(Nature.of(brave, generous, silly), 1, Integer::sum);
                }
            }
        }
        assertEquals(Nature.values().length, counts.size());
        // Keiner soll in jeder Runde gleich mehrfach sitzen
        assertTrue(counts.values().stream().allMatch(count -> count <= 50), counts::toString);
        assertEquals(Nature.BLUFFER, Nature.of(2, 0, 0));
        assertEquals(Nature.ANGSTHASE, Nature.of(-2, -1, 1));
        assertEquals(Nature.RUHIGER, Nature.of(0, 2, -2));
    }
}
