package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.EntityDamageEvent;

final class Landing extends Ability {
    Landing(SkillsModule module) {
        super(module, Talent.TRITT);
    }

    @EventHandler(ignoreCancelled = true)
    public void fall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && event.getEntity() instanceof Player player
            && active(player) && Stone.underground(player)) {
            event.setDamage(event.getDamage() - Math.min(8, event.getDamage() * .3));
        }
    }
}
