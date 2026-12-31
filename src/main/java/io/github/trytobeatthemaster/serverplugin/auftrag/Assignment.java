package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.List;

/**
 * Ein Auftrag an eine Figur. Übersteht kein Neuladen: Wer ihn erteilt hat, bekommt {@link Reason#RELOADED} und erteilt
 * ihn bei Bedarf neu.
 *
 * @param id      eindeutig, vergibt der Auftraggeber
 * @param by      Auftraggeber, etwa "probe". Nur er ersetzt eigene Aufträge gleichen Rangs
 * @param purpose wozu, in einem Satz. Für Diagnose und Steckbrief, Spieler sehen das nie
 * @param role    Rolle in der Gruppe, leer wenn sie allein ist
 * @param probe   zum Ausprobieren: Die Figur merkt sich nichts und niemand bekommt etwas
 * @param seconds läuft auch weiter, wenn die Figur pausiert, damit niemand ewig gebunden bleibt. Nur solange die Welt
 *                pausiert ({@link Reason#WORLD_PAUSED}), steht die Uhr
 */
public record Assignment(String id, String by, String purpose, Rank rank, String role, boolean probe, int seconds,
                         List<Step> steps) {

    /** Reicht für einen Besucher, der wartet, bis ihn jemand anspricht. */
    public static final int LONGEST = 5400;
    public static final int MOST_STEPS = 20;

    public Assignment {
        steps = List.copyOf(steps);
        if (steps.isEmpty() || steps.size() > MOST_STEPS) {
            throw new IllegalArgumentException("Ein Auftrag braucht 1 bis " + MOST_STEPS + " Schritte, nicht " + steps.size() + ".");
        }
        if (seconds < 1 || seconds > LONGEST) {
            throw new IllegalArgumentException("Ein Auftrag dauert 1 bis " + LONGEST + " Sekunden, nicht " + seconds + ".");
        }
    }

    /** Derselbe Auftrag, der spätestens nach so vielen Sekunden endet. */
    public Assignment within(int most) {
        return seconds <= most ? this : new Assignment(id, by, purpose, rank, role, probe, most, steps);
    }
}
