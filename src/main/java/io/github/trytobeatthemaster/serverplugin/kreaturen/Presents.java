package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.util.Vector;

/** Alles, was Figuren verschenken. */
final class Presents {

    private record Content(Material material, int min, int max, int weight) {
        ItemStack roll() {
            return new ItemStack(material, ThreadLocalRandom.current().nextInt(min, max + 1));
        }
    }

    private static final List<Content> CONTENTS = List.of(
        new Content(Material.COOKIE, 4, 12, 14), new Content(Material.PUMPKIN_PIE, 1, 4, 8),
        new Content(Material.SWEET_BERRIES, 3, 9, 6), new Content(Material.RED_CANDLE, 1, 4, 6),
        new Content(Material.LANTERN, 1, 4, 6), new Content(Material.FIREWORK_ROCKET, 2, 8, 6),
        new Content(Material.IRON_INGOT, 2, 6, 6), new Content(Material.GOLD_INGOT, 1, 5, 5),
        new Content(Material.EMERALD, 1, 4, 5), new Content(Material.GOLDEN_CARROT, 2, 5, 4),
        new Content(Material.EXPERIENCE_BOTTLE, 2, 6, 4), new Content(Material.BLUE_ICE, 2, 6, 3),
        new Content(Material.NAME_TAG, 1, 1, 2), new Content(Material.GOLDEN_APPLE, 1, 1, 2),
        new Content(Material.DIAMOND, 1, 2, 2));

    /** Kleinigkeiten, die ein Fuchs so findet. */
    private static final List<Content> FINDS = List.of(
        new Content(Material.EMERALD, 1, 2, 3), new Content(Material.FEATHER, 1, 3, 4),
        new Content(Material.RABBIT_FOOT, 1, 1, 2), new Content(Material.GOLD_NUGGET, 3, 9, 4),
        new Content(Material.SPRUCE_SAPLING, 1, 2, 3), new Content(Material.AMETHYST_SHARD, 1, 3, 2));

    private Presents() {
    }

    /** Geschenk zum Auspacken: ein Bündel, das auch ohne Plugin funktioniert. */
    static ItemStack gift() {
        boolean red = ThreadLocalRandom.current().nextBoolean();
        ItemStack gift = new ItemStack(red ? Material.RED_BUNDLE : Material.GREEN_BUNDLE);
        gift.editMeta(BundleMeta.class, meta -> {
            meta.itemName(Component.text("Geschenk", red ? NamedTextColor.RED : NamedTextColor.GREEN));
            meta.lore(List.of(Component.text("Rechtsklick zum Auspacken", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
            meta.addItem(pick(CONTENTS));
            meta.addItem(pick(CONTENTS));
        });
        gift.setData(DataComponentTypes.CUSTOM_MODEL_DATA,
            CustomModelData.customModelData().addString(red ? "geschenk_rot" : "geschenk_gruen").build());
        return gift;
    }

    static ItemStack find() {
        return pick(FINDS);
    }

    static ItemStack thanks() {
        return new ItemStack(ThreadLocalRandom.current().nextBoolean() ? Material.COOKIE : Material.BREAD,
            ThreadLocalRandom.current().nextInt(2, 5));
    }

    static ItemStack socks() {
        ItemStack socks = new ItemStack(Material.LEATHER_BOOTS);
        socks.editMeta(meta -> {
            meta.itemName(Component.text("Ein Paar Socken"));
            meta.lore(List.of(Component.text("Von Klirr, ungetragen", NamedTextColor.GRAY)));
        });
        return socks;
    }

    private static ItemStack pick(List<Content> contents) {
        int roll = ThreadLocalRandom.current().nextInt(contents.stream().mapToInt(Content::weight).sum());
        for (Content content : contents) {
            roll -= content.weight();
            if (roll < 0) {
                return content.roll();
            }
        }
        throw new IllegalStateException();
    }

    /** Ins Inventar, was nicht passt, fällt vor die Füße. */
    static void give(Player player, ItemStack... items) {
        player.getInventory().addItem(items).values()
            .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
    }

    /** Wirft etwas im Bogen zu einem Ziel. */
    static Item toss(Location from, Location to, ItemStack item) {
        Item thrown = from.getWorld().dropItem(from, item);
        Vector way = to.toVector().subtract(from.toVector());
        thrown.setVelocity(way.setY(0).multiply(0.09).setY(0.25));
        thrown.setPickupDelay(15);
        return thrown;
    }
}
