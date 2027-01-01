package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Ein Gang je Bewohner und eine Hand je Arbeitsstelle, auch zwischen Nachbarorten. */
final class Reservations<T> {

    private record Entry<T>(Point site, T work) {
    }

    private final Map<UUID, Entry<T>> busy = new HashMap<>();

    boolean free(Point site) {
        return busy.values().stream().noneMatch(entry -> entry.site.equals(site));
    }

    boolean take(UUID citizen, Point site, T work) {
        return free(site) && busy.putIfAbsent(citizen, new Entry<>(site, work)) == null;
    }

    T get(UUID citizen) {
        Entry<T> entry = busy.get(citizen);
        return entry == null ? null : entry.work;
    }

    T release(UUID citizen) {
        Entry<T> entry = busy.remove(citizen);
        return entry == null ? null : entry.work;
    }

    List<UUID> workers() {
        return List.copyOf(busy.keySet());
    }
}
