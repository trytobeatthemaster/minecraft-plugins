package io.github.trytobeatthemaster.serverplugin.koennen;

import io.papermc.paper.event.entity.FishHookStateChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;

final class Water extends Ability {
    Water(SkillsModule module) {
        super(module, Talent.GESPUER);
    }

    @EventHandler
    public void splash(FishHookStateChangeEvent event) {
        FishHook hook = event.getEntity();
        if (event.getNewHookState() != FishHook.HookState.BOBBING || !(hook.getShooter() instanceof Player player) || !active(player)) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(module.plugin, () -> {
            if (hook.isValid() && hook.getState() == FishHook.HookState.BOBBING && active(player)
                && hook.getWorld() == player.getWorld()) {
                var at = hook.getLocation();
                player.spawnParticle(open(hook) ? Particle.HAPPY_VILLAGER : Particle.SMOKE, at.add(0, .22, 0), 3, .1, .04, .1, 0);
            }
        }, 8);
    }

    /** Beim Auftreffen hat der Schwimmer das Wasser noch nicht für einen Biss geprüft. */
    private static boolean open(FishHook hook) {
        var center = hook.getLocation().getBlock();
        if (center.isEmpty()) {
            center = center.getRelative(0, -1, 0);
        }
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = -1; y <= 2; y++) {
                    var block = center.getRelative(x, y, z);
                    if (!block.getLocation().isChunkLoaded()) {
                        return false;
                    }
                    if (y > 0 ? !block.isEmpty() && block.getType() != Material.LILY_PAD
                        : block.getType() != Material.WATER || ((Levelled) block.getBlockData()).getLevel() != 0) {
                        return false;
                    }
                }
            }
        }
        return hook.isInOpenWater();
    }
}
