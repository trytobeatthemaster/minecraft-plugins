package io.github.trytobeatthemaster.serverplugin.koennen;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;

final class Balance extends Ability {
    Balance(SkillsModule module) {
        super(module, Talent.STAND);
    }

    @EventHandler(ignoreCancelled = true)
    public void push(EntityKnockbackEvent event) {
        if (event.getEntity() instanceof Player player && active(player)) {
            event.setKnockback(event.getKnockback().multiply(.8));
        }
    }
}
