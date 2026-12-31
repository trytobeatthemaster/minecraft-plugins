package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.ArrayDeque;
import java.util.Deque;

/** Zählt die Züge eines Spielers. Wer nicht aufhört, hustet, später wird ihm kurz schwindlig. */
final class Habit {

    enum Effect { NONE, COUGH, DIZZY }

    /** Drei Minuten */
    static final int WINDOW = 3 * 60 * 20;
    static final int COUGH_FROM = 2 * Cigarettes.DRAWS + 1;
    static final int DIZZY_FROM = 3 * Cigarettes.DRAWS;

    private final Deque<Integer> draws = new ArrayDeque<>();

    Effect draw(int now) {
        while (!draws.isEmpty() && now - draws.peekFirst() > WINDOW) {
            draws.removeFirst();
        }
        draws.addLast(now);
        int count = draws.size();
        if (count >= DIZZY_FROM) {
            // Danach geht es von vorn los, aber nicht ganz
            while (draws.size() > Cigarettes.DRAWS) {
                draws.removeFirst();
            }
            return Effect.DIZZY;
        }
        return count >= COUGH_FROM && (count - COUGH_FROM) % 2 == 0 ? Effect.COUGH : Effect.NONE;
    }
}
