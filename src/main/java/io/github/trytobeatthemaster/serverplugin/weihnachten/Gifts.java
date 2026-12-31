package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.bukkit.Material;
import org.bukkit.block.Chest;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Füllt die Kisten. */
final class Gifts {

    private static final List<Hoard.Gift> GIFTS = List.of(
        new Hoard.Gift(Material.COOKIE, 4, 16, 14),
        new Hoard.Gift(Material.SNOWBALL, 4, 16, 12),
        new Hoard.Gift(Material.PUMPKIN_PIE, 1, 4, 8),
        new Hoard.Gift(Material.BAKED_POTATO, 2, 6, 5),
        new Hoard.Gift(Material.SWEET_BERRIES, 3, 9, 6),
        new Hoard.Gift(Material.RED_CANDLE, 1, 4, 6),
        new Hoard.Gift(Material.SPRUCE_SAPLING, 1, 4, 6),
        new Hoard.Gift(Material.LANTERN, 1, 4, 6),
        new Hoard.Gift(Material.FIREWORK_ROCKET, 2, 8, 6),
        new Hoard.Gift(Material.COAL, 2, 8, 6),
        new Hoard.Gift(Material.IRON_INGOT, 2, 6, 6),
        new Hoard.Gift(Material.GOLD_INGOT, 1, 5, 5),
        new Hoard.Gift(Material.EMERALD, 1, 4, 5),
        new Hoard.Gift(Material.GOLDEN_CARROT, 2, 5, 4),
        new Hoard.Gift(Material.EXPERIENCE_BOTTLE, 2, 6, 4),
        new Hoard.Gift(Material.BLUE_ICE, 2, 6, 3),
        new Hoard.Gift(Material.NAME_TAG, 1, 1, 2),
        new Hoard.Gift(Material.GOLDEN_APPLE, 1, 1, 2),
        new Hoard.Gift(Material.DIAMOND, 1, 2, 2));
    private static final int MAX_FINDS = 2;
    private static final int BOOK_CHANCE = 70;

    private Gifts() {
    }

    /** first: erste Kiste der Struktur, nur dort liegen Quest-Gegenstand und Buch. */
    static void fill(Area area, int x, int y, int z, String structure, boolean first, Random random) {
        if (!(area.region().getBlockState(x, y, z) instanceof Chest chest)) {
            return;
        }
        Inventory inventory = chest.getSnapshotInventory();
        List<Integer> slots = new ArrayList<>(IntStream.range(0, inventory.getSize()).boxed().toList());
        Collections.shuffle(slots, random);
        List<ItemStack> items = choose(Hoard.of(structure), first, random);
        for (int i = 0; i < items.size(); i++) {
            inventory.setItem(slots.get(i), items.get(i));
        }
        if (area.region() instanceof LimitedRegion region) {
            region.setBlockState(x, y, z, chest);
        } else {
            chest.update(true, false);
        }
    }

    private static List<ItemStack> choose(Hoard hoard, boolean first, Random random) {
        List<ItemStack> items = new ArrayList<>();
        boolean themed = !hoard.gifts().isEmpty();
        for (int i = 3 + random.nextInt(3); themed && i > 0; i--) {
            items.add(pick(hoard.gifts(), random, Integer.MAX_VALUE));
        }
        for (int i = themed ? 2 + random.nextInt(2) : 5 + random.nextInt(4); i > 0; i--) {
            items.add(pick(GIFTS, random, Integer.MAX_VALUE));
        }
        int finds = 0;
        for (Hoard.Find find : WeightedOrder.shuffle(hoard.finds(), Hoard.Find::chance, random)) {
            if (finds < MAX_FINDS && random.nextInt(100) < find.chance()) {
                items.add(find.treasure().item(random));
                finds++;
            }
        }
        if (first && hoard.quest() != null) {
            items.add(hoard.quest().item(random));
        }
        if (first && hoard.book() != null && random.nextInt(100) < BOOK_CHANCE) {
            items.add(hoard.book().item());
        }
        return items;
    }

    /** Kleinigkeit für ein verpacktes Geschenk. */
    static ItemStack small(Random random) {
        return pick(GIFTS, random, 4);
    }

    private static ItemStack pick(List<Hoard.Gift> gifts, Random random, int most) {
        int roll = random.nextInt(gifts.stream().mapToInt(Hoard.Gift::weight).sum());
        for (Hoard.Gift gift : gifts) {
            roll -= gift.weight();
            if (roll < 0) {
                int amount = gift.min() + random.nextInt(gift.max() - gift.min() + 1);
                return new ItemStack(gift.material(), Math.min(most, amount));
            }
        }
        throw new IllegalStateException();
    }
}
