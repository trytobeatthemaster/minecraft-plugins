package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Cocoa;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class Sowing extends Ability {
    Sowing(SkillsModule module) {
        super(module, Talent.SAAT);
    }

    static Material seed(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case NETHER_WART -> Material.NETHER_WART;
            case TORCHFLOWER, TORCHFLOWER_CROP -> Material.TORCHFLOWER_SEEDS;
            case COCOA -> Material.COCOA_BEANS;
            case PITCHER_CROP -> Material.PITCHER_POD;
            default -> null;
        };
    }

    static boolean ripe(BlockData data) {
        return data.getMaterial() == Material.TORCHFLOWER || data.getMaterial() != Material.TORCHFLOWER_CROP && seed(data.getMaterial()) != null
            && data instanceof Ageable age && age.getAge() == age.getMaximumAge();
    }

    private NamespacedKey owner(Block block) {
        return new NamespacedKey(module.plugin, "saat_" + (block.getX() & 15) + "_" + block.getY() + "_" + (block.getZ() & 15));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void planted(BlockPlaceEvent event) {
        Block block = event.getBlock();
        if (event.canBuild() && seed(block.getType()) != null && module.playing(event.getPlayer()) != null) {
            block.getChunk().getPersistentDataContainer().set(owner(block), PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void harvest(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        Material crop = event.getBlockState().getType();
        if (module.changes.automatic || seed(crop) == null || module.playing(player) == null) {
            return;
        }
        var data = event.getBlockState().getBlockData();
        Block block = event.getBlock();
        var marks = block.getChunk().getPersistentDataContainer();
        NamespacedKey key = owner(block);
        String planter = marks.get(key, PersistentDataType.STRING);
        marks.remove(key);
        if (player.isSneaking() || !active(player) || !ripe(data)
            || planter != null && !planter.equals(player.getUniqueId().toString())) {
            return;
        }
        ItemStack seed = new ItemStack(seed(crop));
        BlockData fresh = (crop == Material.TORCHFLOWER ? Material.TORCHFLOWER_CROP : crop).createBlockData();
        Block against = block.getRelative(0, -1, 0);
        if (data instanceof Cocoa pod && fresh instanceof Cocoa small) {
            small.setFacing(pod.getFacing());
            against = block.getRelative(pod.getFacing());
        }
        Item drop = event.getItems().stream().filter(i -> i.getItemStack().isSimilar(seed)).findFirst().orElse(null);
        if (drop != null || player.getInventory().containsAtLeast(seed, 1)) {
            module.changes.place(player, block, against, fresh, seed, EquipmentSlot.HAND, () -> {
                if (drop == null) {
                    return player.getInventory().removeItem(seed).isEmpty();
                }
                if (drop.getItemStack().getAmount() == 1) {
                    return event.getItems().remove(drop);
                }
                drop.setItemStack(drop.getItemStack().subtract());
                return true;
            });
        }
    }
}
