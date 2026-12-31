package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Flügel aus Eiskristallen am Rücken, die langsam schlagen. */
final class SnowWings {

    private static final int INTERVAL = 2;
    /** Umriss eines Flügels: Abstand vom Rücken und Höhe über den Füßen. */
    private static final double[][] FEATHERS = {
        {0.15, 1.25}, {0.35, 1.5}, {0.55, 1.75}, {0.8, 1.95}, {1.05, 2.05}, {1.3, 2.0}, {1.45, 1.8},
        {1.4, 1.5}, {1.25, 1.2}, {1.2, 0.95}, {1.0, 1.1}, {0.95, 0.75}, {0.75, 0.95}, {0.65, 0.65}, {0.45, 0.9},
        {0.25, 1.0}, {0.6, 1.4}, {0.9, 1.6}, {1.15, 1.7}};
    private static final Particle.DustOptions ICE = new Particle.DustOptions(Color.fromRGB(150, 215, 255), 0.7f);
    private static final Particle.DustOptions SNOW = new Particle.DustOptions(Color.WHITE, 0.7f);

    private final Set<UUID> wearers = new HashSet<>();
    private final Predicate<Player> busy;
    private int tick;

    SnowWings(Plugin plugin, Predicate<Player> busy) {
        this.busy = busy;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> draw(), INTERVAL, INTERVAL);
    }

    /** Liefert true, wenn die Flügel jetzt an sind. */
    boolean toggle(Player player) {
        if (wearers.remove(player.getUniqueId())) {
            return false;
        }
        return wearers.add(player.getUniqueId());
    }

    boolean isWearing(Player player) {
        return wearers.contains(player.getUniqueId());
    }

    void forget(Player player) {
        wearers.remove(player.getUniqueId());
    }

    private void draw() {
        tick++;
        for (UUID id : wearers) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && !player.isDead() && !player.isInvisible() && !player.isGliding()
                && !player.isSwimming() && !player.isSleeping() && player.getGameMode() != GameMode.SPECTATOR
                && !busy.test(player)) {
                draw(player);
            }
        }
    }

    private void draw(Player player) {
        Location feet = player.getLocation();
        feet.setYaw(player.getBodyYaw());
        Stage back = Stage.of(feet);
        double fold = 0.45 + 0.3 * Math.sin(tick * 0.16);
        double lower = player.isSneaking() ? -0.3 : 0;
        for (int i = 0; i < FEATHERS.length; i++) {
            double out = FEATHERS[i][0];
            for (int side = -1; side <= 1; side += 2) {
                Location at = back.at(side * out * Math.cos(fold), FEATHERS[i][1] + lower, -0.3 - out * Math.sin(fold));
                at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, i % 3 == 0 ? SNOW : ICE);
            }
        }
        if (tick % 4 == 0) {
            Location at = back.at(0, 1.2, -0.7);
            at.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 1, 0.5, 0.3, 0.5, 0.01);
        }
    }
}
