package io.github.trytobeatthemaster.serverplugin.bewohner;

import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Der Ruf von Vanilla, nach dem sich die Preise richten. Vanilla trägt jede Tat sofort ein, auch im Kreativmodus, und
 * meldet sie nicht. Deshalb wird er vorher gemerkt und gleich danach zurückgesetzt, bei allen Villagern in der Nähe.
 */
final class Repute {

    private static final double REACH = 48;
    /** Den Handel trägt Vanilla erst im nächsten Tick des Villagers ein */
    private static final int LATER = 2;

    private final JavaPlugin plugin;
    /** Je Spieler: so stand es vor seiner Tat */
    private final Map<UUID, Map<Villager, Reputation>> before = new HashMap<>();

    Repute(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** Aufrufen, bevor Vanilla die Tat einträgt. */
    void keep(Player player, Location around) {
        UUID id = player.getUniqueId();
        Map<Villager, Reputation> kept = before.get(id);
        if (kept == null) {
            kept = new HashMap<>();
            before.put(id, kept);
            Bukkit.getScheduler().runTaskLater(plugin, () -> restore(id), LATER);
        }
        for (Villager villager : around.getWorld().getNearbyEntitiesByType(Villager.class, around, REACH)) {
            kept.computeIfAbsent(villager, key -> key.getReputation(id));
        }
    }

    /** Sofort, bevor von einem Toten ein Abbild entsteht. */
    void restore(Villager villager) {
        before.forEach((player, kept) -> restore(villager, player, kept.get(villager)));
    }

    void restoreAll() {
        List.copyOf(before.keySet()).forEach(this::restore);
    }

    private void restore(UUID player) {
        Map<Villager, Reputation> kept = before.remove(player);
        if (kept != null) {
            kept.forEach((villager, old) -> restore(villager, player, old));
        }
    }

    private static void restore(Villager villager, UUID player, Reputation old) {
        if (old != null && !same(old, villager.getReputation(player))) {
            // Was nicht ausdrücklich gesetzt ist, ließe Paper stehen, auch wenn es vorher 0 war
            for (ReputationType type : ReputationType.values()) {
                old.setReputation(type, old.getReputation(type));
            }
            villager.setReputation(player, old);
        }
    }

    private static boolean same(Reputation a, Reputation b) {
        return Arrays.stream(ReputationType.values()).allMatch(type -> a.getReputation(type) == b.getReputation(type));
    }
}
