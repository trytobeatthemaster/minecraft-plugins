package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;

/**
 * Was Gekauftes beim Verkaufen höchstens wieder einbringt: am Markt, zum vollen Preis und auch nach dem Umwandeln.
 * Alle übrigen Zutaten gelten als geschenkt. Die Tabelle ist mit allen Rezepten und Block-Drops von 26.3 abgeglichen.
 * Es fehlen nur Wege, bei denen eine andere Zutat den Wert mitbringt, etwa Stöcke für Goldwerkzeug, das man einschmilzt.
 */
public final class Resale {

    private record Way(Material result, double amount) {
    }

    private static final Map<Material, Way> WAYS = Map.ofEntries(
        Map.entry(Material.GOLD_BLOCK, new Way(Material.GOLD_INGOT, 9)),
        Map.entry(Material.GOLD_NUGGET, new Way(Material.GOLD_INGOT, 1 / 9.0)),
        Map.entry(Material.IRON_BLOCK, new Way(Material.IRON_INGOT, 9)),
        Map.entry(Material.COPPER_BLOCK, new Way(Material.COPPER_INGOT, 9)),
        Map.entry(Material.COAL_BLOCK, new Way(Material.COAL, 9)),
        Map.entry(Material.REDSTONE_BLOCK, new Way(Material.REDSTONE, 9)),
        Map.entry(Material.LAPIS_BLOCK, new Way(Material.LAPIS_LAZULI, 9)),
        Map.entry(Material.HAY_BLOCK, new Way(Material.WHEAT, 9)),
        Map.entry(Material.WHEAT, new Way(Material.COOKIE, 4)),
        Map.entry(Material.COCOA_BEANS, new Way(Material.COOKIE, 8)),
        Map.entry(Material.SUGAR, new Way(Material.PUMPKIN_PIE, 1)),
        Map.entry(Material.PUMPKIN, new Way(Material.PUMPKIN_PIE, 1)),
        Map.entry(Material.HONEY_BLOCK, new Way(Material.HONEY_BOTTLE, 4)),
        Map.entry(Material.SNOW_BLOCK, new Way(Material.SNOWBALL, 4)),
        Map.entry(Material.SNOW, new Way(Material.SNOWBALL, 8)),
        Map.entry(Material.ICE, new Way(Material.PACKED_ICE, 1 / 9.0)),
        Map.entry(Material.COBWEB, new Way(Material.STRING, 1)),
        Map.entry(Material.STRING, new Way(Material.WHITE_WOOL, 1 / 4.0)),
        Map.entry(Material.SPRUCE_LEAVES, new Way(Material.SPRUCE_SAPLING, 0.1)),
        Map.entry(Material.POTTED_SPRUCE_SAPLING, new Way(Material.SPRUCE_SAPLING, 1)));

    private Resale() {
    }

    /** Name wie in Bauplänen, etwa "snow[layers=2]". */
    public static double taler(String block) {
        return taler(Material.valueOf(block.replaceAll("\\[.*", "").toUpperCase(Locale.ROOT)));
    }

    public static double taler(Material item) {
        Tariff tariff = PriceList.TARIFFS.get(item);
        double direct = tariff == null ? 0
            : (double) tariff.price() / tariff.size() * (100 + Tariff.BONUS_PERCENT) / 100;
        // Jede Wolle lässt sich weiß färben
        Way way = item != Material.WHITE_WOOL && item.name().endsWith("_WOOL") ? new Way(Material.WHITE_WOOL, 1) : WAYS.get(item);
        return way == null ? direct : Math.max(direct, way.amount() * taler(way.result()));
    }
}
