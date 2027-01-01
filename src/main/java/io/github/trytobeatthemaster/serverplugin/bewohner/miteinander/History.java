package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import java.util.LinkedHashMap;
import java.util.UUID;

/** Nur bis zum nächsten Dorftag. Bei Platzmangel weicht das am längsten ruhende Gespräch. */
final class History {

    static final int LIMIT = 512;

    private record Pair(UUID player, UUID resident) {
    }

    private final LinkedHashMap<Pair, Dialogue> conversations = new LinkedHashMap<>(16, 0.75f, true);
    private int day;

    Dialogue get(UUID player, UUID resident, int today) {
        advance(today);
        Dialogue dialogue = conversations.computeIfAbsent(new Pair(player, resident), key -> new Dialogue());
        if (conversations.size() > LIMIT) {
            conversations.pollFirstEntry();
        }
        return dialogue;
    }

    void advance(int today) {
        if (day != today) {
            clear();
            day = today;
        }
    }

    void forget(UUID player) {
        conversations.keySet().removeIf(pair -> pair.player().equals(player));
    }

    void clear() {
        conversations.clear();
    }
}
