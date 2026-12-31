package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Ein gerechneter Tag, auf die Arbeitszeit verteilt. Die Rechnung kennt am Morgen schon das Ergebnis, in der Welt entsteht es bis
 * zum Abend.
 *
 * @param morning Soll vor der Rechnung
 * @param evening Soll danach
 */
public record Shift(List<Goal> morning, List<Goal> evening) {

    public Shift {
        morning = List.copyOf(morning);
        evening = List.copyOf(evening);
    }

    /** Nichts zu tun, alles soll sein, wie es ist. */
    public static Shift resting(List<Goal> goals) {
        return new Shift(goals, goals);
    }

    /** @param part so viel der Arbeitszeit ist um. Erst bei 1 ist etwas fertig, das heute fertig wird */
    public List<Goal> at(double part) {
        if (part >= 1) {
            return evening;
        }
        Map<Integer, Goal> before = morning.stream().collect(Collectors.toMap(Goal::number, Function.identity()));
        double done = Math.max(0, part);
        List<Goal> goals = new ArrayList<>();
        for (Goal goal : evening) {
            Goal old = before.get(goal.number());
            if (old == null) {
                // Heute beschlossen, im schnellsten Fall auch gleich fertig
                old = new Goal(goal.number(), goal.work(), goal.lot(), goal.x(), goal.z(), 0, false,
                    goal.stage() > 0 ? 1 : goal.next(), 0);
            }
            if (old.stage() != goal.stage() || old.ruin() != goal.ruin()) {
                goals.add(old.toward(old.ruin() ? old.stage() : old.stage() + 1, between(old.share(), 1, done)));
            } else if (goal.underway()) {
                goals.add(goal.toward(goal.next(), between(old.next() == goal.next() ? old.share() : 0, goal.share(), done)));
            } else {
                goals.add(goal);
            }
        }
        return goals;
    }

    private static double between(double from, double to, double part) {
        return from + (to - from) * part;
    }
}
