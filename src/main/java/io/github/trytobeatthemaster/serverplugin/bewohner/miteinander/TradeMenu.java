package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargain;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargains;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;

/** Die Kiste gehört genau einem Gespräch. Beim Umblättern endet das Gespräch nicht. */
final class TradeMenu {

    private final Kit kit;
    private final Bargains bargains;
    private final TalkDesk desk;
    private final Resident resident;
    private Menu current;
    /** Seit die Kiste offen ist, kam ein Geschäft zustande */
    private boolean dealt;

    TradeMenu(Kit kit, Bargains bargains, TalkDesk desk, Resident resident) {
        this.kit = kit;
        this.bargains = bargains;
        this.desk = desk;
        this.resident = resident;
    }

    boolean open() {
        return current != null;
    }

    boolean owns(Inventory inventory) {
        return open() && inventory.getHolder(false) == current;
    }

    boolean valid(Player player) {
        return owns(player.getOpenInventory().getTopInventory()) && desk.present(player, resident)
            && kit.actor(player).isPresent() && bargains.trades(resident);
    }

    void close(Player player, boolean close) {
        boolean showing = owns(player.getOpenInventory().getTopInventory());
        current = null;
        dealt = false;
        if (showing && close) {
            player.closeInventory();
        }
    }

    void show(Player player, String text, Bargains.Occasion occasion) {
        dealt |= occasion.deal();
        Menu menu = new Menu(Component.text("Handeln mit " + resident.mind().name(), NamedTextColor.DARK_GREEN), 5);
        menu.button(3, new ItemStack(Material.VILLAGER_SPAWN_EGG), Component.text(resident.mind().title(), NamedTextColor.GOLD),
            lines(text, NamedTextColor.WHITE), false, visitor -> { });
        menu.button(5, new ItemStack(Material.GOLD_NUGGET), Component.text("Taler und Geschäfte", NamedTextColor.GOLD),
            lines(bargains.note(resident, player), NamedTextColor.WHITE), false, visitor -> { });
        heading(menu, 9, Material.CHEST, "Kaufen");
        heading(menu, 18, Material.HOPPER, "Abgeben");
        heading(menu, 27, Material.BUNDLE, "Tauschen");
        int sale = 11;
        int give = 20;
        int swap = 29;
        for (Bargain bargain : bargains.display(resident, player)) {
            Bargain.Icon icon = bargain.icon();
            int slot = switch (icon.kind()) {
                case KAUF -> sale++;
                case ABGABE -> give++;
                case TAUSCH -> swap++;
            };
            ItemStack stack = new ItemStack(Material.matchMaterial(icon.item()), icon.amount());
            List<Component> lore = lines(bargain.hint(), bargain.ready() ? NamedTextColor.GRAY : NamedTextColor.RED);
            if (icon.fetched()) {
                lore.addFirst(Component.text("Für dich besorgt", NamedTextColor.AQUA));
            }
            menu.button(slot, stack, Component.text(bargain.label(), bargain.ready() ? NamedTextColor.GREEN : NamedTextColor.GRAY),
                lore, false, click(menu, visitor -> {
                    if (bargain.ready()) {
                        desk.heard(visitor, bargain.label());
                    }
                    desk.trade(visitor, resident, bargain.ready() ? bargains.close(resident, visitor, bargain.id())
                        : bargains.opening(resident, visitor));
                }));
        }
        menu.button(36, new ItemStack(Material.ARROW), Component.text("Zurück zum Gespräch", NamedTextColor.WHITE),
            List.of(), false, click(menu, visitor -> {
                String back = dealt ? "gehandelt" : "umgesehen";
                close(visitor, true);
                desk.answer(visitor, resident, back, null);
            }));
        if (bargains.mayHaggle(resident, player)) {
            menu.button(40, new ItemStack(Material.GOLD_INGOT), Component.text("Feilschen", NamedTextColor.YELLOW),
                List.of(Component.text("Geht das auch günstiger?", NamedTextColor.GRAY)), true, click(menu, visitor -> {
                    desk.heard(visitor, "Geht das auch günstiger?");
                    desk.answer(visitor, resident, "feilschen", null);
                }));
        } else if (occasion == Bargains.Occasion.GIBT_NACH || occasion == Bargains.Occasion.BLEIBT_HART) {
            // Steht gleich unter dem Mauszeiger, der noch auf Feilschen zeigt
            menu.button(40, new ItemStack(Material.GOLD_INGOT), Component.text(resident.mind().name() + " sagt", NamedTextColor.YELLOW),
                lines(text, NamedTextColor.WHITE), false, visitor -> { });
        }
        if (TalkDesk.trades(resident.villager())) {
            menu.button(44, new ItemStack(Material.EMERALD), Component.text("Mit Smaragden handeln", NamedTextColor.GREEN),
                List.of(), false, click(menu, visitor -> {
                    if (TalkDesk.trades(resident.villager())) {
                        desk.leave(visitor, true);
                        MenuType.MERCHANT.builder().merchant(resident.villager()).checkReachable(true).build(visitor).open();
                    }
                }));
        }
        if (!open()) {
            player.closeDialog();
        }
        // Erst die neue Kiste merken, dann schließt Paper die alte.
        current = menu;
        menu.open(player);
        if (!owns(player.getOpenInventory().getTopInventory())) {
            desk.leave(player, false);
        }
    }

    /** Erst nach dem Klick das Inventar wechseln. Ein zweiter Klick trifft noch die alte Kiste. */
    private Consumer<Player> click(Menu menu, Consumer<Player> action) {
        return player -> Bukkit.getScheduler().runTask(kit.plugin(), () -> {
            if (current == menu && player.isOnline()) {
                if (valid(player)) {
                    action.accept(player);
                } else {
                    desk.leave(player, true);
                }
            }
        });
    }

    private static void heading(Menu menu, int slot, Material item, String label) {
        menu.button(slot, new ItemStack(item), Component.text(label, NamedTextColor.GOLD), List.of(), false, player -> { });
    }

    private static List<Component> lines(String text, NamedTextColor color) {
        List<Component> lore = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            if (line.length() + word.length() > 36 && !line.isEmpty()) {
                lore.add(Component.text(line, color));
                line = "";
            }
            line += (line.isEmpty() ? "" : " ") + word;
        }
        lore.add(Component.text(line, color));
        return lore;
    }
}
