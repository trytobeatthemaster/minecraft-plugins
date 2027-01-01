package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

final class Row extends Ability {
    Row(SkillsModule module) {
        super(module, Talent.REIHE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void build(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (module.changes.automatic || !event.canBuild() || !active(player)) {
            return;
        }
        Session session = module.playing(player);
        Block first = session.placed;
        session.placed = null;
        Block second = event.getBlock();
        BlockData data = second.getBlockData();
        ItemStack item = event.getItemInHand().asOne();
        if (event instanceof BlockMultiPlaceEvent || item.getType() != second.getType() || item.hasItemMeta()
            || !event.getBlockReplacedState().getType().isAir() || data instanceof Slab slab && slab.getType() == Slab.Type.DOUBLE
            || !second.isSolid() || second.getType().hasGravity() || second.getState(false) instanceof TileState
            || data instanceof Waterlogged wet && wet.isWaterlogged() || !module.changes.allowed(player, second)) {
            return;
        }
        long now = System.currentTimeMillis();
        BlockFace face = first == null || first.getWorld() != second.getWorld() ? null : first.getFace(second);
        if (!player.isSneaking() || face == null || !face.isCartesian() || now - session.placedAt > 5000 || !data.equals(session.data)) {
            session.placed = second;
            session.placedAt = now;
            session.data = data;
            return;
        }
        // Erst jetzt ist der von Hand gesetzte Block bezahlt.
        var hand = event.getHand();
        Bukkit.getScheduler().runTask(module.plugin, () -> {
            if (active(player) && player.isSneaking() && module.changes.allowed(player, first)
                && player.getLocation().distanceSquared(second.getLocation()) < 64
                && module.changes.allowed(player, second) && first.getBlockData().equals(data) && second.getBlockData().equals(data)) {
                Block against = second;
                for (int i = 0; i < 4; i++) {
                    Block next = against.getRelative(face);
                    if (!module.changes.allowed(player, next) || !next.isEmpty()
                        || !next.getWorld().getNearbyEntities(BoundingBox.of(next)).isEmpty()
                        || !player.getInventory().containsAtLeast(item, 1)
                        || !module.changes.place(player, next, against, data, item, hand,
                            () -> player.getInventory().removeItem(item.clone()).isEmpty())) {
                        break;
                    }
                    against = next;
                }
            }
        });
    }
}
