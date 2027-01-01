package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemConsumeEvent;

final class Soup extends Ability {
    Soup(SkillsModule module) {
        super(module, Talent.KUECHE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void eat(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (!active(player)) {
            return;
        }
        switch (event.getItem().getType()) {
            case MUSHROOM_STEW, RABBIT_STEW, SUSPICIOUS_STEW, BEETROOT_SOUP -> Bukkit.getScheduler().runTask(module.plugin, () -> {
                if (active(player) && !player.isDead()) {
                    player.setSaturation(Math.min(player.getFoodLevel(), player.getSaturation() + 2));
                }
            });
            default -> { }
        }
    }
}
