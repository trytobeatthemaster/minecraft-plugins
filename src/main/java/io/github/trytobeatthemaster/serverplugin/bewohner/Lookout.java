package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.kreaturen.CreatureModule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Player;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Slime;
import org.bukkit.plugin.Plugin;

/** Hält Ausschau nach Gegnern, lange bevor die Panik von Vanilla einsetzt. */
final class Lookout {

    private static final double SIGHT = 24;
    private static final double DEPTH = 12;
    private static final int KNOWN_TICKS = 60 * 20;

    private final CreatureModule creatures;
    /** Kennung am Mob: Eigene Kreaturen melden sich selbst, siehe kreaturen/VillageLife */
    private final NamespacedKey creature;
    private final int reach;
    private List<Mob> foes = List.of();
    private final Map<UUID, Long> reported = new HashMap<>();

    Lookout(Plugin plugin, CreatureModule creatures, int reach) {
        this.creatures = creatures;
        this.creature = new NamespacedKey(plugin, "kreatur");
        this.reach = reach;
    }

    /** Jede Sekunde: Gegner rund um alle, die zusehen. */
    void gather(List<Player> watchers, long now) {
        Set<Mob> all = new LinkedHashSet<>();
        for (Player player : watchers) {
            all.addAll(player.getWorld().getNearbyEntitiesByType(Mob.class, player.getLocation(), reach + SIGHT, SIGHT,
                reach + SIGHT, this::hostile));
        }
        foes = new ArrayList<>(all);
        reported.values().removeIf(at -> now - at > KNOWN_TICKS);
    }

    /** Gehaltene Zombies von Eisenfarmen und alles, was erst gereizt werden muss, zählen nicht. */
    private boolean hostile(Mob mob) {
        return mob instanceof Enemy && !(mob instanceof Enderman || mob instanceof PigZombie || mob instanceof Slime
            || mob instanceof Silverfish) && mob.hasAI() && mob.isAware() && mob.getRemoveWhenFarAway() && mob.customName() == null
            && !mob.isInsideVehicle() && !mob.isLeashed() && !mob.getPersistentDataContainer().has(creature)
            && !creatures.inEvent(mob);
    }

    /** Einmal je Sekunde und Bewohner. */
    void look(Resident resident, long now) {
        Location here = resident.villager().getLocation();
        Mob nearest = null;
        double best = SIGHT;
        for (Mob foe : foes) {
            if (foe.isValid() && foe.getWorld() == here.getWorld()) {
                double distance = foe.getLocation().distance(here);
                if (distance < best && Math.abs(foe.getLocation().getY() - here.getY()) < DEPTH) {
                    nearest = foe;
                    best = distance;
                }
            }
        }
        // Was er schon kennt, verliert er nicht hinter jedem Zaunpfahl aus den Augen
        resident.see(nearest != null && (nearest == resident.foe() || resident.villager().hasLineOfSight(nearest))
            ? nearest : null, now);
    }

    boolean firstToSee(Mob foe, long now) {
        return reported.putIfAbsent(foe.getUniqueId(), now) == null;
    }
}
