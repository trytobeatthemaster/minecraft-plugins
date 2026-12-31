package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Treasure;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Alles, was Figuren verschenken. */
final class Presents {

    private record Content(Material material, int min, int max, int weight) {
        ItemStack roll() {
            return new ItemStack(material, ThreadLocalRandom.current().nextInt(min, max + 1));
        }
    }

    /** Kleinigkeiten, die ein Fuchs so findet. */
    private static final List<Content> FINDS = List.of(
        new Content(Material.EMERALD, 1, 2, 3), new Content(Material.FEATHER, 1, 3, 4),
        new Content(Material.RABBIT_FOOT, 1, 1, 2), new Content(Material.GOLD_NUGGET, 3, 9, 4),
        new Content(Material.SPRUCE_SAPLING, 1, 2, 3), new Content(Material.AMETHYST_SHARD, 1, 3, 2));

    private Presents() {
    }

    /** Geschenk zum Auspacken, dasselbe wie in den Kisten der Strukturen. */
    static ItemStack gift() {
        return Treasure.WRAPPED_GIFT.item(ThreadLocalRandom.current());
    }

    static ItemStack find() {
        return pick(FINDS);
    }

    static ItemStack thanks() {
        return new ItemStack(ThreadLocalRandom.current().nextBoolean() ? Material.COOKIE : Material.BREAD,
            ThreadLocalRandom.current().nextInt(2, 5));
    }

    static ItemStack socks() {
        return Treasure.KING_SOCKS.item(ThreadLocalRandom.current());
    }

    static ItemStack coal() {
        return Treasure.KING_COAL.item(ThreadLocalRandom.current());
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
        // Brot ist für den Spieler gedacht, nicht für den nächsten Dorfbewohner
        thrown.setCanMobPickup(false);
        return thrown;
    }
}
