package io.github.trytobeatthemaster.serverplugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Einfaches Auswahlmenü in einer Kiste, aus der sich nichts herausnehmen lässt. */
public final class Menu implements InventoryHolder {

    /** So lange nach dem Öffnen gilt kein Klick, sonst trifft ein Doppelklick blind den Knopf des nächsten Menüs. */
    private static final long SETTLE_MILLIS = 400;

    private final Inventory inventory;
    private final Map<Integer, Consumer<Player>> actions = new HashMap<>();
    private final Map<Integer, Consumer<Player>> rightActions = new HashMap<>();
    private Consumer<InventoryClickEvent> ownItems = event -> { };
    private long opened;

    public Menu(Component title, int rows) {
        inventory = Bukkit.createInventory(this, rows * 9, title);
    }

    public void button(int slot, ItemStack icon, Component name, List<Component> lore, boolean active,
                       Consumer<Player> action) {
        icon.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
            meta.setEnchantmentGlintOverride(active);
        });
        inventory.setItem(slot, icon);
        actions.put(slot, action);
    }

    /** Wie oben, aber der Rechtsklick macht etwas anderes. */
    public void button(int slot, ItemStack icon, Component name, List<Component> lore, boolean active,
                       Consumer<Player> action, Consumer<Player> rightAction) {
        button(slot, icon, name, lore, active, action);
        rightActions.put(slot, rightAction);
    }

    public void clear(int slot) {
        inventory.setItem(slot, null);
        actions.remove(slot);
        rightActions.remove(slot);
    }

    /** Klicks ins eigene Inventar, solange das Menü offen ist. Bewegt wird dabei nichts. */
    public void onOwnItems(Consumer<InventoryClickEvent> action) {
        ownItems = action;
    }

    public void open(Player player) {
        opened = System.currentTimeMillis();
        player.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** Offene Menüs schließen, sonst wären sie nach einem Plugin-Reload ungeschützte Kisten. */
    static void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                player.closeInventory();
            }
        }
    }

    static final class Clicks implements Listener {
        @EventHandler
        public void onClick(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) {
                return;
            }
            event.setCancelled(true);
            if (event.getClickedInventory() == event.getView().getBottomInventory()) {
                menu.ownItems.accept(event);
                return;
            }
            Consumer<Player> action = event.getClickedInventory() == menu.inventory
                ? menu.actions.get(event.getSlot()) : null;
            if (action != null && event.isRightClick()) {
                action = menu.rightActions.getOrDefault(event.getSlot(), action);
            }
            if (action != null && event.getWhoClicked() instanceof Player player && isPress(event.getClick())
                && System.currentTimeMillis() - menu.opened >= SETTLE_MILLIS) {
                action.accept(player);
            }
        }

        /** Ein Doppelklick kommt zusätzlich zu seinen zwei Klicks an, und mit Zifferntasten oder Q meint niemand einen Knopf. */
        private static boolean isPress(ClickType click) {
            return switch (click) {
                case LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT -> true;
                default -> false;
            };
        }

        @EventHandler
        public void onDrag(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder(false) instanceof Menu) {
                event.setCancelled(true);
            }
        }
    }
}
