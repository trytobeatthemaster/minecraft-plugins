package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.Chest;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Füllt die Kisten. */
final class Gifts {

    private record Gift(Material material, int min, int max, int weight) {
    }

    private static final List<Gift> GIFTS = List.of(
        new Gift(Material.COOKIE, 4, 16, 14),
        new Gift(Material.SNOWBALL, 4, 16, 12),
        new Gift(Material.PUMPKIN_PIE, 1, 4, 8),
        new Gift(Material.BAKED_POTATO, 2, 6, 5),
        new Gift(Material.SWEET_BERRIES, 3, 9, 6),
        new Gift(Material.RED_CANDLE, 1, 4, 6),
        new Gift(Material.SPRUCE_SAPLING, 1, 4, 6),
        new Gift(Material.LANTERN, 1, 4, 6),
        new Gift(Material.FIREWORK_ROCKET, 2, 8, 6),
        new Gift(Material.COAL, 2, 8, 6),
        new Gift(Material.IRON_INGOT, 2, 6, 6),
        new Gift(Material.GOLD_INGOT, 1, 5, 5),
        new Gift(Material.EMERALD, 1, 4, 5),
        new Gift(Material.GOLDEN_CARROT, 2, 5, 4),
        new Gift(Material.EXPERIENCE_BOTTLE, 2, 6, 4),
        new Gift(Material.BLUE_ICE, 2, 6, 3),
        new Gift(Material.NAME_TAG, 1, 1, 2),
        new Gift(Material.GOLDEN_APPLE, 1, 1, 2),
        new Gift(Material.DIAMOND, 1, 2, 2));
    private static final int TOTAL = GIFTS.stream().mapToInt(Gift::weight).sum();

    private Gifts() {
    }

    static void fill(Area area, int x, int y, int z, Random random) {
        if (!(area.region().getBlockState(x, y, z) instanceof Chest chest)) {
            return;
        }
        Inventory inventory = chest.getSnapshotInventory();
        int count = 5 + random.nextInt(4);
        for (int i = 0; i < count; i++) {
            Gift gift = pick(random);
            int amount = gift.min() + random.nextInt(gift.max() - gift.min() + 1);
            inventory.setItem(random.nextInt(inventory.getSize()), new ItemStack(gift.material(), amount));
        }
        if (area.region() instanceof LimitedRegion region) {
            region.setBlockState(x, y, z, chest);
        } else {
            chest.update(true, false);
        }
    }

    private static Gift pick(Random random) {
        int roll = random.nextInt(TOTAL);
        for (Gift gift : GIFTS) {
            roll -= gift.weight();
            if (roll < 0) {
                return gift;
            }
        }
        throw new IllegalStateException();
    }
}
