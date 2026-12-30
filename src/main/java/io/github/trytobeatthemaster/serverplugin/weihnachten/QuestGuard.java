package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Arrays;
import org.bukkit.block.Crafter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.inventory.ItemStack;

/** Quest-Gegenstände lassen sich nicht aus Versehen verbasteln oder vertauschen. */
final class QuestGuard implements Listener {

    private static boolean hasQuest(ItemStack... items) {
        return Arrays.stream(items).map(Treasure::of).anyMatch(treasure -> treasure != null && treasure.isQuest());
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        if (hasQuest(event.getInventory().getMatrix())) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState(false) instanceof Crafter crafter && hasQuest(crafter.getInventory().getContents())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        if (hasQuest(event.getInventory().getContents())) {
            event.setResult(null);
        }
    }

    @EventHandler
    public void onGrindstone(PrepareGrindstoneEvent event) {
        if (hasQuest(event.getInventory().getContents())) {
            event.setResult(null);
        }
    }

    @EventHandler
    public void onSmithing(PrepareSmithingEvent event) {
        if (hasQuest(event.getInventory().getContents())) {
            event.setResult(null);
        }
    }

    @EventHandler
    public void onTrade(InventoryClickEvent event) {
        if (event.getInventory().getType() == InventoryType.MERCHANT && event.getSlotType() == InventoryType.SlotType.RESULT
            && hasQuest(event.getInventory().getItem(0), event.getInventory().getItem(1))) {
            event.setCancelled(true);
        }
    }
}
