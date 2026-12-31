package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Abschrift eines Inventars. Erst wenn alles passt, wird sie mit {@link #apply} echt, so ist ein Geschäft entweder ganz
 * vollzogen oder gar nicht.
 */
final class Hold {

    private final ItemStack[] slots;

    Hold(Player player) {
        slots = player.getInventory().getStorageContents();
        for (int i = 0; i < slots.length; i++) {
            slots[i] = slots[i] == null ? null : slots[i].clone();
        }
    }

    /** Ganz gewöhnliche Stücke davon. Benanntes, Verzaubertes und Gekauftes bleibt beim Spieler. */
    private static boolean counts(ItemStack item, Wares.Raw raw) {
        return item != null && !item.isEmpty() && raw.fits().test(item.getType().getKey().getKey())
            && item.isSimilar(new ItemStack(item.getType()));
    }

    private Map<Material, Integer> amounts(Wares.Raw raw) {
        Map<Material, Integer> amounts = new EnumMap<>(Material.class);
        for (ItemStack item : slots) {
            if (counts(item, raw)) {
                amounts.merge(item.getType(), item.getAmount(), Integer::sum);
            }
        }
        return amounts;
    }

    int count(Wares.Raw raw) {
        return amounts(raw).values().stream().mapToInt(Integer::intValue).sum();
    }

    /** Nimmt zuerst, wovon er am meisten hat. Vorher zählen, ob es reicht. */
    void take(Wares.Raw raw, int amount) {
        List<Material> order = amounts(raw).entrySet().stream()
            .sorted(Map.Entry.<Material, Integer>comparingByValue(Comparator.reverseOrder())).map(Map.Entry::getKey).toList();
        int missing = amount;
        for (Material material : order) {
            for (int i = 0; i < slots.length && missing > 0; i++) {
                ItemStack item = slots[i];
                if (counts(item, raw) && item.getType() == material) {
                    int taken = Math.min(missing, item.getAmount());
                    missing -= taken;
                    slots[i] = taken == item.getAmount() ? null : item.asQuantity(item.getAmount() - taken);
                }
            }
        }
    }

    /** false: Es passt nicht alles hinein. */
    boolean put(ItemStack goods) {
        int left = goods.getAmount();
        for (int i = 0; i < slots.length && left > 0; i++) {
            if (slots[i] != null && slots[i].isSimilar(goods)) {
                int more = Math.clamp(goods.getMaxStackSize() - slots[i].getAmount(), 0, left);
                slots[i] = slots[i].asQuantity(slots[i].getAmount() + more);
                left -= more;
            }
        }
        for (int i = 0; i < slots.length && left > 0; i++) {
            if (slots[i] == null || slots[i].isEmpty()) {
                int part = Math.min(left, goods.getMaxStackSize());
                slots[i] = goods.asQuantity(part);
                left -= part;
            }
        }
        return left == 0;
    }

    void apply(Player player) {
        player.getInventory().setStorageContents(slots);
    }
}
