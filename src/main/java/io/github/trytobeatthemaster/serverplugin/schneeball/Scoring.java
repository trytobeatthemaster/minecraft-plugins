package io.github.trytobeatthemaster.serverplugin.schneeball;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Punkte, Treffer und Krone. Bewusst ohne Bukkit, damit die Regeln testbar sind.
 * Wer allein führt, ist Frostkönig, und Treffer auf ihn zählen doppelt.
 */
final class Scoring {

    static final int LIVES = 5;
    private static final int HIT_POINTS = 1;
    private static final int FREEZE_BONUS = 2;

    record Hit(int points, boolean frozen, boolean kingHit) {
    }

    private final Map<UUID, Integer> points = new LinkedHashMap<>();
    private final Map<UUID, Integer> hitsTaken = new HashMap<>();
    private UUID king;

    void add(UUID player) {
        points.put(player, 0);
        hitsTaken.put(player, 0);
    }

    void remove(UUID player) {
        points.remove(player);
        hitsTaken.remove(player);
        updateKing();
    }

    Hit hit(UUID attacker, UUID victim, boolean finale) {
        boolean kingHit = victim.equals(king);
        int hits = hitsTaken.merge(victim, 1, Integer::sum);
        boolean frozen = hits >= LIVES;
        if (frozen) {
            hitsTaken.put(victim, 0);
        }
        int gained = (HIT_POINTS + (frozen ? FREEZE_BONUS : 0)) * (kingHit ? 2 : 1) * (finale ? 2 : 1);
        change(attacker, gained);
        return new Hit(gained, frozen, kingHit);
    }

    /** Ändert den Punktestand, nie unter 0. */
    void change(UUID player, int amount) {
        points.computeIfPresent(player, (id, old) -> Math.max(0, old + amount));
        updateKing();
    }

    int points(UUID player) {
        return points.getOrDefault(player, 0);
    }

    int lives(UUID player) {
        return LIVES - hitsTaken.getOrDefault(player, 0);
    }

    UUID king() {
        return king;
    }

    List<UUID> ranking() {
        return points.keySet().stream()
            .sorted(Comparator.comparingInt((UUID id) -> points(id)).reversed())
            .toList();
    }

    /** Alle Spieler auf Platz eins, bei Gleichstand mehrere. */
    List<UUID> winners() {
        int best = best();
        return points.keySet().stream().filter(id -> points(id) == best).toList();
    }

    /** Bei Gleichstand haben mehrere denselben Platz. */
    int place(UUID player) {
        return 1 + (int) points.values().stream().filter(other -> other > points(player)).count();
    }

    private int best() {
        return points.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    private void updateKing() {
        if (best() == 0) {
            king = null;
            return;
        }
        List<UUID> leaders = winners();
        if (leaders.size() == 1) {
            king = leaders.getFirst();
        } else if (!leaders.contains(king)) {
            king = null;
        }
        // Bei Gleichstand behält der bisherige König die Krone
    }
}
