package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.HashMap;
import java.util.Map;

/** Merkt sich, bis wann etwas gesperrt ist. Zeiten in Ticks, die der Aufrufer mitgibt. */
final class Cooldowns<K> {

    private final Map<K, Integer> until = new HashMap<>();

    boolean ready(K key, int now) {
        return until.getOrDefault(key, Integer.MIN_VALUE) <= now;
    }

    void block(K key, int now, int ticks) {
        until.put(key, now + ticks);
    }

    /** Sperrt und meldet true, falls gerade nicht gesperrt war. */
    boolean use(K key, int now, int ticks) {
        if (!ready(key, now)) {
            return false;
        }
        block(key, now, ticks);
        return true;
    }

    /** Regelmäßig aufrufen, damit nichts liegen bleibt. */
    void prune(int now) {
        until.values().removeIf(end -> end <= now);
    }
}
