package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Material;

/**
 * Was angekauft wird. Nichts aufnehmen, was es für Taler gibt und was seine Kennzeichnung durch Hinstellen
 * oder Verbasteln verlieren kann (Kerzen, Laternen, Raketen), sonst entsteht ein Kreislauf. ResaleTest rechnet nach.
 * Was sich endlos automatisch herstellen lässt, bekommt eine kleine Menge zum vollen Preis.
 * Höchstens 36 Waren, mehr passen nicht in das Menü.
 */
final class PriceList {

    static final Map<Material, Tariff> TARIFFS;

    static {
        Map<Material, Tariff> list = new LinkedHashMap<>();
        // Weihnachtliches
        list.put(Material.SPRUCE_LOG, new Tariff(32, 2, 4));
        list.put(Material.SPRUCE_SAPLING, new Tariff(16, 1, 4));
        list.put(Material.SNOWBALL, new Tariff(32, 1, 3));
        list.put(Material.COOKIE, new Tariff(16, 1, 4));
        list.put(Material.PUMPKIN_PIE, new Tariff(8, 2, 3));
        list.put(Material.COCOA_BEANS, new Tariff(32, 1, 3));
        list.put(Material.SUGAR, new Tariff(32, 1, 3));
        list.put(Material.HONEY_BOTTLE, new Tariff(4, 1, 3));
        list.put(Material.SWEET_BERRIES, new Tariff(32, 1, 3));
        list.put(Material.PACKED_ICE, new Tariff(16, 2, 3));
        // Vom Acker und aus dem Stall
        list.put(Material.WHEAT, new Tariff(16, 1, 5));
        list.put(Material.CARROT, new Tariff(16, 1, 5));
        list.put(Material.POTATO, new Tariff(16, 1, 5));
        list.put(Material.APPLE, new Tariff(4, 1, 4));
        list.put(Material.WHITE_WOOL, new Tariff(16, 2, 3));
        list.put(Material.LEATHER, new Tariff(8, 2, 3));
        list.put(Material.CACTUS, new Tariff(64, 1, 2));
        // Aus dem Berg
        list.put(Material.COAL, new Tariff(16, 1, 5));
        list.put(Material.COPPER_INGOT, new Tariff(16, 1, 4));
        list.put(Material.IRON_INGOT, new Tariff(8, 3, 2));
        list.put(Material.GOLD_INGOT, new Tariff(4, 4, 2));
        list.put(Material.REDSTONE, new Tariff(16, 1, 4));
        list.put(Material.LAPIS_LAZULI, new Tariff(16, 2, 3));
        list.put(Material.QUARTZ, new Tariff(16, 2, 3));
        list.put(Material.AMETHYST_SHARD, new Tariff(8, 1, 3));
        TARIFFS = Collections.unmodifiableMap(list);
    }

    private PriceList() {
    }
}
