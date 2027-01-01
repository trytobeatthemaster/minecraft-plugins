package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;

final class Stone extends Ability {
    Stone(SkillsModule module) {
        super(module, Talent.STEIN);
    }

    static boolean underground(Player player) {
        var at = player.getLocation();
        return at.getY() + 5 < at.getWorld().getHighestBlockYAt(at, HeightMap.MOTION_BLOCKING_NO_LEAVES)
            && at.getBlock().getLightFromSky() < 8;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void mine(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (module.changes.automatic || !active(player) || !Tag.MINEABLE_PICKAXE.isTagged(event.getBlock().getType())
            || !underground(player)) {
            return;
        }
        Block block = event.getBlock();
        var eye = player.getEyeLocation();
        var direction = block.getLocation().add(.5, .5, .5).toVector().subtract(eye.toVector()).normalize();
        var at = block.getLocation().add(.5, .5, .5);
        boolean hollow = false;
        boolean lava = false;
        for (int step = 0; step < 4; step++) {
            at.add(direction);
            if (!at.isChunkLoaded() || at.getY() < at.getWorld().getMinHeight() || at.getY() >= at.getWorld().getMaxHeight()) {
                break;
            }
            Material type = at.getBlock().getType();
            hollow |= type.isAir();
            lava |= type == Material.LAVA;
        }
        if ((lava || hollow) && module.playing(player).ready(talent, 5)) {
            player.playSound(block.getLocation(), lava ? Sound.BLOCK_LAVA_POP : Sound.BLOCK_NOTE_BLOCK_FLUTE, .22f, lava ? .7f : 1.4f);
        }
    }
}
