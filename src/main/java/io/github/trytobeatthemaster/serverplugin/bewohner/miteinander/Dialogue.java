package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Talk;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Verlauf eines Gesprächs. Er steht nur im Arbeitsspeicher und endet mit dem Gespräch. */
final class Dialogue {

    static final int LINES = 6;

    private final Deque<Talk.Line> lines = new ArrayDeque<>();
    private int turn;

    /** Der Spieler sagt etwas. */
    void heard(String text) {
        add(new Talk.Line(true, text));
    }

    /** Der Bewohner sagt etwas. Damit ist auch erledigt, worüber er noch nachdachte. */
    void said(String text) {
        turn++;
        add(new Talk.Line(false, text));
    }

    private void add(Talk.Line line) {
        lines.addLast(line);
        if (lines.size() > LINES) {
            lines.removeFirst();
        }
    }

    /** Alles außer dem letzten Satz, den er gerade beantwortet. */
    List<Talk.Line> before() {
        List<Talk.Line> all = List.copyOf(lines);
        return all.isEmpty() ? all : all.subList(0, all.size() - 1);
    }

    /** Er denkt über eine Antwort nach. Über eine frühere Frage dann nicht mehr. */
    int ponder() {
        return ++turn;
    }

    /** Noch dieselbe Frage. Verspätete Antworten verfallen. */
    boolean isOn(int turn) {
        return this.turn == turn;
    }
}
