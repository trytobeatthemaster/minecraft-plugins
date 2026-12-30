package io.github.trytobeatthemaster.serverplugin.teleport;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Offene Teleport-Anfragen mit Ablaufzeit. Ohne Bukkit, damit es testbar ist. */
final class TeleportRequests {

    static final long LIFETIME_MILLIS = 60_000;

    /** here: true, wenn der Empfänger zum Absender kommen soll. */
    record Request(UUID sender, boolean here, long expires) {
    }

    /** Empfänger, darin je Absender die neueste Anfrage. */
    private final Map<UUID, LinkedHashMap<UUID, Request>> open = new HashMap<>();

    void add(UUID sender, UUID receiver, boolean here, long now) {
        var requests = open.computeIfAbsent(receiver, id -> new LinkedHashMap<>());
        requests.remove(sender);
        requests.put(sender, new Request(sender, here, now + LIFETIME_MILLIS));
    }

    /** Nimmt eine Anfrage heraus: die von sender, oder bei null die neueste. Liefert null, wenn es keine gibt. */
    Request take(UUID receiver, UUID sender, long now) {
        var requests = open.get(receiver);
        if (requests == null) {
            return null;
        }
        requests.values().removeIf(request -> request.expires() <= now);
        if (sender != null) {
            return requests.remove(sender);
        }
        var newest = requests.pollLastEntry();
        return newest == null ? null : newest.getValue();
    }

    void forget(UUID player) {
        open.remove(player);
        open.values().forEach(requests -> requests.remove(player));
    }
}
