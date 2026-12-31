package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import java.util.IntSummaryStatistics;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Vehicle;
import org.bukkit.util.BoundingBox;

/**
 * Zusätzliche Regeln für gekaufte Pläne, damit niemand anderen etwas zubaut. {@link Site} schützt nur Gebautes auf
 * dem Platz selbst, und ein Haus aus Stämmen oder Stein sieht dort aus wie Natur. Fast immer verrät es sich aber durch
 * Türen, Fackeln oder Wege, deshalb muss auch ringsum alles frei sein.
 */
final class Consideration {

    private Consideration() {
    }

    /** Was gegen den Platz spricht, oder null. site muss den Boden schon gefunden haben. */
    static String objection(World world, Site site, Building.Shape shape, int x, int floor, int z) {
        if (world.getName().equals(SnapshotStore.GAME_WORLD)) {
            return "In der Welt für Spiele wird nicht gebaut";
        }
        IntSummaryStatistics xs = shape.columns().stream().mapToInt(Building.Column::x).summaryStatistics();
        IntSummaryStatistics zs = shape.columns().stream().mapToInt(Building.Column::z).summaryStatistics();
        BoundingBox ground = new BoundingBox(x + xs.getMin(), floor - 1, z + zs.getMin(), x + xs.getMax() + 1,
            floor + shape.height() + 1, z + zs.getMax() + 1);
        Location spawn = world.getSpawnLocation();
        double distance = Math.max(Math.max(ground.getMinX() - spawn.getX(), spawn.getX() - ground.getMaxX()),
            Math.max(ground.getMinZ() - spawn.getZ(), spawn.getZ() - ground.getMaxZ()));
        if (distance <= Bukkit.getSpawnRadius()) {
            return "Direkt am Spawn wird nicht gebaut";
        }
        String neighbour = site.neighbour();
        if (neighbour != null) {
            return neighbour;
        }
        return world.getNearbyEntities(ground, Consideration::belongsToSomeone).isEmpty() ? null
            : "Hier steht etwas, das jemandem gehört";
    }

    private static boolean belongsToSomeone(Entity entity) {
        return !(entity instanceof Player) && (entity instanceof ArmorStand || entity instanceof Hanging || entity instanceof Vehicle
            && !(entity instanceof LivingEntity) || entity instanceof Tameable pet && pet.isTamed()
            || entity instanceof LivingEntity animal && (animal.isLeashed() || animal.customName() != null));
    }
}
