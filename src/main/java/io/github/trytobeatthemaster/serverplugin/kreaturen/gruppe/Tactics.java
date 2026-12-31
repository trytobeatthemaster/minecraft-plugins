package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Entscheidungen im Kampf, abgestimmt innerhalb der Gruppe. */
public final class Tactics {

    /** Bewegung im Verhältnis zum Ziel. */
    public enum Move { APPROACH, HOLD, BACK_OFF }

    /** Ab so vielen gemeinsam Kämpfenden gibt es Rollen und Kommandos. */
    public static final int SQUAD_SIZE = 3;
    private static final double FLEE_HEALTH = 0.3;
    /** So lange weicht ein Schütze am Stück zurück, danach steht er, sonst holt ihn niemand ein. */
    public static final int BACK_OFF_TICKS = 30;
    private static final int STAND_TICKS = 80;

    /** Abstand eines Angreifers zu einem Spieler. */
    public record Distance<A, P>(A attacker, P player, double blocks) {
    }

    private Tactics() {
    }

    /** Hält einen Abstand zwischen min und max. */
    public static Move keep(double distance, double min, double max) {
        return distance < min ? Move.BACK_OFF : distance > max ? Move.APPROACH : Move.HOLD;
    }

    /** Wie oben, weicht aber nur in kurzen Schüben zurück. since: Ticks seit dem Beginn des letzten Schubs. */
    public static Move keep(double distance, double min, double max, int since) {
        Move move = keep(distance, min, max);
        boolean tired = since >= BACK_OFF_TICKS && since < BACK_OFF_TICKS + STAND_TICKS;
        return move == Move.BACK_OFF && tired ? Move.HOLD : move;
    }

    /** Wer allein und schwer verletzt ist, gibt auf. */
    public static boolean givesUp(double health, double maxHealth, int comrades) {
        return comrades == 0 && health > 0 && health < maxHealth * FLEE_HEALTH;
    }

    /**
     * Verteilt Angreifer auf Spieler: erst auf das vorrangige Ziel, dann auf den nächsten, nie mehr als max
     * auf denselben. Wer niemanden abbekommt, fehlt im Ergebnis.
     */
    public static <A, P> Map<A, P> assign(List<Distance<A, P>> distances, P priority, int max) {
        List<Distance<A, P>> order = new ArrayList<>(distances);
        order.sort(Comparator.comparing((Distance<A, P> entry) -> !entry.player().equals(priority))
            .thenComparingDouble(Distance::blocks));
        Map<A, P> targets = new HashMap<>();
        Map<P, Integer> load = new HashMap<>();
        for (Distance<A, P> entry : order) {
            if (!targets.containsKey(entry.attacker()) && load.getOrDefault(entry.player(), 0) < max) {
                targets.put(entry.attacker(), entry.player());
                load.merge(entry.player(), 1, Integer::sum);
            }
        }
        return targets;
    }
}
