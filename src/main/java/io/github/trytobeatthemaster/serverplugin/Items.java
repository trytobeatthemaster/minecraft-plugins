package io.github.trytobeatthemaster.serverplugin;

import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Gegenstände beschriften und übergeben. */
public final class Items {

    /** Steht an allem, was Taler gekostet hat. Es lässt sich dann nicht wieder verkaufen. */
    private static final NamespacedKey BOUGHT = new NamespacedKey("serverplugin", "gekauft");

    private Items() {
    }

    public static ItemStack named(ItemStack item, String name, String... lore) {
        item.editMeta(meta -> {
            meta.displayName(Component.text(name, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
            if (lore.length > 0) {
                meta.lore(Stream.of(lore).<Component>map(line -> Component.text(line, NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false)).toList());
            }
        });
        return item;
    }

    /** Kennzeichnet Ware, die der Spieler nicht wieder verkaufen darf. */
    public static ItemStack bought(ItemStack item) {
        item.editPersistentDataContainer(data -> data.set(BOUGHT, PersistentDataType.BOOLEAN, true));
        return item;
    }

    /** false: Es passte nicht alles ins Inventar, der Rest liegt vor dem Spieler und gehört nur ihm. */
    public static boolean give(Player player, ItemStack item) {
        var rests = player.getInventory().addItem(item).values();
        rests.forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest).setOwner(player.getUniqueId()));
        return rests.isEmpty();
    }
}
