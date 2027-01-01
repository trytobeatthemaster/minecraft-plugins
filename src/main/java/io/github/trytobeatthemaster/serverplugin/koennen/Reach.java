package io.github.trytobeatthemaster.serverplugin.koennen;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.ItemStack;

final class Reach extends Ability {
    Reach(SkillsModule module) {
        super(module, Talent.ARM);
    }

    private final NamespacedKey key = new NamespacedKey(module.plugin, "langer_arm");

    private static boolean block(ItemStack item) {
        return item != null && !item.isEmpty() && item.getType().isBlock();
    }

    @Override
    void second(Player player, Session session) {
        var bag = player.getInventory();
        update(player, block(bag.getItemInMainHand()) || block(bag.getItemInOffHand()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void held(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        var bag = player.getInventory();
        update(player, active(player) && (block(bag.getItem(event.getNewSlot())) || block(bag.getItemInOffHand())));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void inventory(PlayerInventorySlotChangeEvent event) {
        Player player = event.getPlayer();
        var bag = player.getInventory();
        if (event.getSlot() == bag.getHeldItemSlot() || event.getSlot() == 40) {
            update(player, active(player) && (block(bag.getItemInMainHand()) || block(bag.getItemInOffHand())));
        }
    }

    @Override
    void clear(Player player) {
        update(player, false);
    }

    private void update(Player player, boolean on) {
        var reach = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        if (reach != null && (reach.getModifier(key) != null) != on) {
            if (on) {
                reach.addTransientModifier(new AttributeModifier(key, 1, AttributeModifier.Operation.ADD_NUMBER));
            } else {
                reach.removeModifier(key);
            }
        }
    }
}
