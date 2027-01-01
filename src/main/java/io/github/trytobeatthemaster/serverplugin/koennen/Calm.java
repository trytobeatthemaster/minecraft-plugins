package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;

final class Calm extends Ability {
    Calm(SkillsModule module) {
        super(module, Talent.NAEHE);
    }

    @Override
    void second(Player player, Session session) {
        var here = player.getLocation();
        if (!module.regions.isOpen(here)) {
            return;
        }
        int paths = 0;
        for (Animals animal : player.getWorld().getNearbyEntitiesByType(Animals.class, here, 6, 3)) {
            if (!domestic(animal, player) || !animal.getPersistentDataContainer().isEmpty() || !animal.getScoreboardTags().isEmpty()
                || !animal.hasAI() || animal.isLeashed() || !animal.isEmpty() || animal.isInsideVehicle()
                || !module.regions.isOpen(animal.getLocation()) || !animal.hasLineOfSight(player)) {
                continue;
            }
            var path = animal.getPathfinder();
            double distance = animal.getLocation().distanceSquared(here);
            if (player.isSneaking() && distance > 4) {
                if (paths++ >= 4) {
                    break;
                }
                path.moveTo(here, .85);
            } else if (path.hasPath()) {
                var current = path.getCurrentPath();
                if (current != null && current.getFinalPoint() != null && current.getFinalPoint().distanceSquared(here) > distance) {
                    path.stopPathfinding();
                }
            }
        }
    }

    private static boolean domestic(Animals animal, Player player) {
        if (animal instanceof AbstractHorse horse) {
            return horse.isTamed() && player.getUniqueId().equals(horse.getOwnerUniqueId());
        }
        return switch (animal.getType()) {
            case COW, SHEEP, PIG, GOAT, MOOSHROOM -> animal.getEntitySpawnReason() == SpawnReason.BREEDING || animal.customName() != null;
            default -> false;
        };
    }
}
