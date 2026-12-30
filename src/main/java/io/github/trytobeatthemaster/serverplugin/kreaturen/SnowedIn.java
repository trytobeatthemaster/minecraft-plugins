package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;

/** Statt verletzt zu werden, stehen Dorfbewohner eingeschneit da, bis die Zeit um ist oder jemand hilft. */
final class SnowedIn {

    private static final int TICKS = 30 * 20;

    private final NamespacedKey key;
    private final Map<UUID, Integer> until = new HashMap<>();

    SnowedIn(Stage stage) {
        key = new NamespacedKey(stage.plugin, "eingeschneit");
    }

    void cover(Mob villager) {
        until.put(villager.getUniqueId(), Stage.now() + TICKS);
        Director.still(villager, key, true);
        Stage.particles(villager.getLocation().add(0, 1, 0), Particle.ITEM_SNOWBALL, 30, 0.4);
        Stage.sound(villager.getLocation(), Sound.BLOCK_SNOW_PLACE, 0.6f, 0.8f);
    }

    boolean covered(Entity entity) {
        return until.containsKey(entity.getUniqueId());
    }

    void free(Mob villager) {
        if (until.remove(villager.getUniqueId()) != null) {
            Director.still(villager, key, false);
            Stage.particles(villager.getLocation().add(0, 1, 0), Particle.ITEM_SNOWBALL, 20, 0.4);
            Stage.sound(villager.getLocation(), Sound.BLOCK_SNOW_BREAK, 0.6f, 1.2f);
        }
    }

    /** Alle paar Ticks. */
    void tick() {
        int now = Stage.now();
        for (UUID id : List.copyOf(until.keySet())) {
            if (!(Bukkit.getEntity(id) instanceof Mob villager)) {
                until.remove(id);
            } else if (now >= until.get(id)) {
                free(villager);
            } else {
                Stage.particles(villager.getLocation().add(0, 1, 0), Particle.SNOWFLAKE, 3, 0.4);
            }
        }
    }

    void freeAll() {
        for (UUID id : List.copyOf(until.keySet())) {
            if (Bukkit.getEntity(id) instanceof Mob villager) {
                free(villager);
            }
        }
    }
}
