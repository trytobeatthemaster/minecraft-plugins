package io.github.trytobeatthemaster.serverplugin.koennen;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

final class Requests extends Ability {
    Requests(SkillsModule module) {
        super(module, Talent.OHR);
    }

    @Override
    void second(Player player, Session session) {
        var residents = module.village.residents();
        if (residents == null || !module.plugin.getConfig().getBoolean("bewohner.bitten", true)) {
            return;
        }
        for (var favor : residents.favors().acceptedBy(player.getUniqueId())) {
            residents.of(favor.resident()).filter(Resident::alive).ifPresent(resident -> {
                var head = resident.villager().getEyeLocation();
                if (head.getWorld() == player.getWorld() && head.distanceSquared(player.getLocation()) <= 12 * 12) {
                    player.spawnParticle(Particle.HAPPY_VILLAGER, head.add(0, .55, 0), 1, 0, 0, 0, 0);
                }
            });
        }
    }
}
