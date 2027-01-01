package io.github.trytobeatthemaster.serverplugin.koennen;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;

final class Swing extends Ability {
    Swing(SkillsModule module) {
        super(module, Talent.SCHWUNG);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void fell(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        Material type = block.getType();
        if (module.changes.automatic || !Tag.LOGS.isTagged(type) || !active(player) || player.isSneaking()
            || module.changes.built(event) || !module.changes.allowed(player, block)
            || !Tag.ITEMS_AXES.isTagged(player.getInventory().getItemInMainHand().getType())
            || ThreadLocalRandom.current().nextInt(4) != 0) {
            return;
        }
        int count = module.forest.trunkAbove(block, 3);
        if (count > 0) {
            // Erst nach dem ersten Schlag. Der Förster sieht den ganzen Baum und die Axt kann bereits kaputt sein.
            Bukkit.getScheduler().runTask(module.plugin, () -> {
                for (int i = 1; i <= count; i++) {
                    if (!active(player) || player.isSneaking() || player.getWorld() != block.getWorld()
                        || player.getLocation().distanceSquared(block.getLocation()) > 64 || !block.isEmpty()
                        || !Tag.ITEMS_AXES.isTagged(player.getInventory().getItemInMainHand().getType())
                        || !module.changes.chop(player, block.getRelative(0, i, 0), type)) {
                        break;
                    }
                }
            });
        }
    }
}
