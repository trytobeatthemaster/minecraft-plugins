package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Was Bewohner verschenken und annehmen. Alles klein und nachwachsend, damit sich Melken nicht lohnt. */
final class Gifts {

    private record Stack(Material material, int amount) {
        ItemStack item() {
            return new ItemStack(material, amount);
        }
    }

    /** Etwas aus dem eigenen Beruf. */
    private static final Map<String, Stack> CRAFT = Map.ofEntries(Map.entry("farmer", new Stack(Material.PUMPKIN_PIE, 2)),
        Map.entry("fisherman", new Stack(Material.COOKED_SALMON, 3)), Map.entry("shepherd", new Stack(Material.WHITE_CARPET, 3)),
        Map.entry("fletcher", new Stack(Material.ARROW, 8)), Map.entry("librarian", new Stack(Material.BOOK, 1)),
        Map.entry("cartographer", new Stack(Material.MAP, 1)), Map.entry("cleric", new Stack(Material.GLOWSTONE_DUST, 4)),
        Map.entry("armorer", new Stack(Material.LANTERN, 1)), Map.entry("weaponsmith", new Stack(Material.IRON_NUGGET, 9)),
        Map.entry("toolsmith", new Stack(Material.LANTERN, 1)), Map.entry("butcher", new Stack(Material.COOKED_PORKCHOP, 3)),
        Map.entry("leatherworker", new Stack(Material.ITEM_FRAME, 1)), Map.entry("mason", new Stack(Material.FLOWER_POT, 2)));
    private static final Stack OTHERS = new Stack(Material.CANDLE, 1);
    private static final Set<Material> FOOD = Set.of(Material.COOKIE, Material.BREAD, Material.PUMPKIN_PIE, Material.APPLE,
        Material.CAKE, Material.BAKED_POTATO, Material.COOKED_SALMON, Material.COOKED_COD, Material.COOKED_BEEF,
        Material.COOKED_CHICKEN, Material.COOKED_MUTTON, Material.COOKED_PORKCHOP, Material.MUSHROOM_STEW);

    private Gifts() {
    }

    /** @param big für Bitten, die Zeit gekostet haben */
    static List<ItemStack> reward(Mind mind, boolean big, RandomGenerator random) {
        List<ItemStack> items = new ArrayList<>(List.of(trifle(random)));
        if (big) {
            items.add(CRAFT.getOrDefault(mind.profession(), OTHERS).item());
        }
        return items;
    }

    static ItemStack trifle(RandomGenerator random) {
        return new ItemStack(random.nextBoolean() ? Material.COOKIE : Material.BREAD, random.nextInt(2, 5));
    }

    /** Einmal für enge Freunde. */
    static ItemStack keepsake(Mind mind, String player) {
        return Items.named(new ItemStack(CRAFT.getOrDefault(mind.profession(), OTHERS).material()), "Andenken von " + mind.name(),
            "Für " + player, "Nicht wertvoll. Nur wichtig.");
    }

    /** Ganz gewöhnlich: ohne Namen, Verzauberung, Inhalt oder Schaden. Alles andere bleibt lieber beim Spieler. */
    static boolean plain(ItemStack item) {
        return !item.isEmpty() && item.isSimilar(new ItemStack(item.getType()));
    }

    /** Trifft es genau. */
    static boolean fits(Mind mind, Material material) {
        return mind.needs().get(Need.SATT) < 60 && FOOD.contains(material) || material == Material.COOKIE && !mind.adult()
            || FavorIdeas.wanted(mind).stream().anyMatch(ware -> ware.item().equals(material.getKey().getKey()));
    }
}
