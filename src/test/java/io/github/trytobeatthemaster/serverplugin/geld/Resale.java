package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bukkit.Material;

/**
 * Was Gekauftes höchstens wieder einbringt: am Markt oder beim Dorf, zum vollen Preis, auch nach dem Umwandeln und auch auf
 * dem Umweg über Smaragde, die ein Villager dafür gibt.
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

    /** Was man für einen Smaragd bekommt und wieder zu Talern machen kann, jeweils das beste Angebot in 26.3 */
    private static final Map<Material, Double> PER_EMERALD = Map.of(Material.SPRUCE_LOG, 8.0, Material.APPLE, 4.0,
        Material.PUMPKIN_PIE, 4.0, Material.COOKIE, 6.0, Material.WHITE_WOOL, 1.0, Material.LAPIS_LAZULI, 1.0, Material.REDSTONE, 2.0,
        Material.PACKED_ICE, 1.0, Material.PUMPKIN, 1.0);
    /** Smaragde je Stück */
    static final Map<String, Double> EMERALDS = emeralds();

    private Resale() {
    }

    /** Name wie in Bauplänen, etwa "snow[layers=2]". */
    public static double taler(String block) {
        return taler(Material.valueOf(block.replaceAll("\\[.*", "").toUpperCase(Locale.ROOT)));
    }

    public static double taler(Material item) {
        double emerald = PER_EMERALD.entrySet().stream().mapToDouble(entry -> entry.getValue() * withoutVillagers(entry.getKey()))
            .max().orElseThrow();
        Way way = way(item);
        return Stream.of(withoutVillagers(item), emeralds(item) * emerald, way == null ? 0 : way.amount() * emeralds(way.result()) * emerald)
            .max(Double::compare).orElseThrow();
    }

    private static double emeralds(Material item) {
        return EMERALDS.getOrDefault(item.getKey().getKey(), 0.0);
    }

    private static Map<String, Double> emeralds() {
        try (InputStream in = Resale.class.getResourceAsStream("/handel/smaragde.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.startsWith("#"))
                .map(line -> line.split(" ")).collect(Collectors.toMap(parts -> parts[0],
                    parts -> Double.parseDouble(parts[2]) / Double.parseDouble(parts[1])));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Was ein Dorf höchstens dafür gibt, wenn ihm genau das fehlt. */
    static double village(Material item) {
        return Wares.bought().stream().filter(raw -> raw.fits().test(item.getKey().getKey()))
            .mapToDouble(raw -> (double) raw.best() / raw.amount()).max().orElse(0);
    }

    private static double withoutVillagers(Material item) {
        Tariff tariff = PriceList.TARIFFS.get(item);
        double direct = Math.max(village(item), tariff == null ? 0
            : (double) tariff.price() / tariff.size() * (100 + Tariff.BONUS_PERCENT) / 100);
        Way way = way(item);
        return way == null ? direct : Math.max(direct, way.amount() * withoutVillagers(way.result()));
    }

    private static Way way(Material item) {
        // Jede Wolle lässt sich weiß färben
        return item != Material.WHITE_WOOL && item.name().endsWith("_WOOL") ? new Way(Material.WHITE_WOOL, 1) : WAYS.get(item);
    }
}
