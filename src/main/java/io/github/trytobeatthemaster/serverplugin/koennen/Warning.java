package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.Sound;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;

final class Warning extends Ability {
    Warning(SkillsModule module) {
        super(module, Talent.RUECKEN);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && event.getEntity() instanceof Enemy enemy && active(player)) {
            var behind = enemy.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
            if (behind.dot(player.getLocation().getDirection()) < 0 && module.playing(player).ready(talent, 8)) {
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_HAT, .28f, .65f);
            }
        }
    }
}
