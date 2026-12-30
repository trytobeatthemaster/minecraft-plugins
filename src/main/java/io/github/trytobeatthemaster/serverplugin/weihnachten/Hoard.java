package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.List;
import java.util.Map;
import org.bukkit.Material;

/**
 * Was in den Kisten einer Struktur liegt.
 *
 * @param gifts passende Gegenstände
 * @param finds besondere Fundstücke mit Chance je Kiste in Prozent
 * @param quest liegt einmal je Struktur, sonst null
 * @param book  liegt meistens einmal je Struktur, sonst null
 */
record Hoard(List<Gift> gifts, List<Find> finds, Treasure quest, Writing book) {

    record Gift(Material material, int min, int max, int weight) {
    }

    record Find(Treasure treasure, int chance) {
    }

    private static final Hoard NONE = new Hoard(List.of(), List.of(), null, null);

    private static final Map<String, Hoard> BY_STRUCTURE = Map.ofEntries(
        Map.entry("weihnachtsmarkt", new Hoard(
            List.of(
                new Gift(Material.HONEY_BOTTLE, 1, 3, 8),
                new Gift(Material.GREEN_CANDLE, 2, 6, 8),
                new Gift(Material.CAKE, 1, 1, 5),
                new Gift(Material.EMERALD, 2, 6, 6),
                new Gift(Material.PAINTING, 1, 2, 4)),
            List.of(new Find(Treasure.STAR_COOKIE, 30), new Find(Treasure.COCOA, 40), new Find(Treasure.ELF_HAT, 15)),
            null, Writing.MARKET_TALK)),
        Map.entry("riesenbaum", new Hoard(
            List.of(
                new Gift(Material.SPRUCE_LOG, 8, 24, 8),
                new Gift(Material.GLOWSTONE_DUST, 4, 12, 7),
                new Gift(Material.SPRUCE_SAPLING, 2, 6, 7),
                new Gift(Material.RED_STAINED_GLASS, 4, 12, 5),
                new Gift(Material.GOLD_NUGGET, 6, 20, 5)),
            List.of(new Find(Treasure.BAUBLE, 50), new Find(Treasure.WRAPPED_GIFT, 20)),
            null, Writing.REPORT)),
        Map.entry("werkstatt", new Hoard(
            List.of(
                new Gift(Material.REDSTONE, 4, 16, 8),
                new Gift(Material.COPPER_INGOT, 4, 12, 7),
                new Gift(Material.IRON_INGOT, 3, 8, 6),
                new Gift(Material.STRING, 4, 12, 6),
                new Gift(Material.PISTON, 1, 3, 3),
                new Gift(Material.RAIL, 8, 16, 4)),
            List.of(new Find(Treasure.GINGERBREAD_MAN, 15), new Find(Treasure.ELF_HAT, 25)),
            null, Writing.MISSING_LIST)),
        Map.entry("lebkuchenhaus", new Hoard(
            List.of(
                new Gift(Material.COOKIE, 8, 24, 10),
                new Gift(Material.SUGAR, 4, 16, 8),
                new Gift(Material.COCOA_BEANS, 3, 10, 7),
                new Gift(Material.PUMPKIN_PIE, 2, 5, 6),
                new Gift(Material.CAKE, 1, 1, 4)),
            List.of(new Find(Treasure.STAR_COOKIE, 50), new Find(Treasure.GINGERBREAD_MAN, 40), new Find(Treasure.CANDY_CANE, 25)),
            Treasure.STAR_SHARD, Writing.RECIPE)),
        Map.entry("schlitten", new Hoard(
            List.of(
                new Gift(Material.CARROT, 6, 16, 9),
                new Gift(Material.GOLDEN_CARROT, 2, 6, 5),
                new Gift(Material.LEAD, 1, 2, 6),
                new Gift(Material.SADDLE, 1, 1, 2),
                new Gift(Material.HAY_BLOCK, 2, 6, 6)),
            List.of(new Find(Treasure.CANDY_CANE, 20), new Find(Treasure.WRAPPED_GIFT, 40)),
            Treasure.REINDEER_BELL, Writing.LOGBOOK)),
        Map.entry("riesenschneemann", new Hoard(
            List.of(
                new Gift(Material.SNOW_BLOCK, 8, 24, 8),
                new Gift(Material.COAL, 4, 12, 8),
                new Gift(Material.CARROT, 3, 8, 6),
                new Gift(Material.CARVED_PUMPKIN, 1, 2, 5),
                new Gift(Material.RED_WOOL, 4, 12, 5)),
            List.of(new Find(Treasure.COCOA, 20), new Find(Treasure.KING_COAL, 30), new Find(Treasure.SNOW_SHOVEL, 20)),
            Treasure.STAR_SHARD, Writing.REMINDER)),
        Map.entry("schneekugel", new Hoard(
            List.of(
                new Gift(Material.GLASS, 8, 24, 8),
                new Gift(Material.SNOWBALL, 8, 16, 7),
                new Gift(Material.AMETHYST_SHARD, 2, 6, 5),
                new Gift(Material.SPYGLASS, 1, 1, 2)),
            List.of(new Find(Treasure.BAUBLE, 30)),
            Treasure.STAR_SHARD, null)),
        Map.entry("eisbahn", new Hoard(
            List.of(
                new Gift(Material.PACKED_ICE, 6, 16, 8),
                new Gift(Material.BLUE_ICE, 2, 6, 4),
                new Gift(Material.LEATHER, 3, 8, 7),
                new Gift(Material.BREAD, 3, 8, 7),
                new Gift(Material.RABBIT_STEW, 1, 1, 4)),
            List.of(new Find(Treasure.COCOA, 40), new Find(Treasure.ICE_SKATES, 25)),
            Treasure.STAR_SHARD, Writing.RENTAL_BOOK)),
        Map.entry("eispalast", new Hoard(
            List.of(
                new Gift(Material.BLUE_ICE, 6, 16, 8),
                new Gift(Material.DIAMOND, 1, 3, 3),
                new Gift(Material.LAPIS_LAZULI, 6, 16, 7),
                new Gift(Material.GOLD_INGOT, 3, 9, 6),
                new Gift(Material.EXPERIENCE_BOTTLE, 3, 8, 5),
                new Gift(Material.GOLDEN_APPLE, 1, 2, 2)),
            List.of(new Find(Treasure.KING_SOCKS, 35), new Find(Treasure.SNOW_SHOVEL, 15)),
            null, Writing.COMPLAINT)),
        Map.entry("krippe", new Hoard(
            List.of(
                new Gift(Material.WHEAT, 6, 16, 9),
                new Gift(Material.WHITE_WOOL, 3, 8, 7),
                new Gift(Material.BREAD, 3, 8, 7),
                new Gift(Material.MILK_BUCKET, 1, 1, 4),
                new Gift(Material.GOLD_INGOT, 1, 3, 3)),
            List.of(),
            Treasure.STAR_SHARD, null)),
        Map.entry("nussknacker", new Hoard(
            List.of(
                new Gift(Material.IRON_NUGGET, 8, 24, 7),
                new Gift(Material.FIREWORK_ROCKET, 4, 12, 7),
                new Gift(Material.GUNPOWDER, 2, 8, 6),
                new Gift(Material.SHIELD, 1, 1, 4),
                new Gift(Material.GOLD_NUGGET, 8, 20, 6)),
            List.of(new Find(Treasure.CANDY_CANE, 15), new Find(Treasure.NUTCRACKER_SABRE, 15)),
            null, Writing.DUTY_ROSTER)),
        Map.entry("geschenkeberg", new Hoard(
            List.of(
                new Gift(Material.PAPER, 4, 12, 7),
                new Gift(Material.RED_DYE, 3, 8, 6),
                new Gift(Material.EMERALD, 1, 5, 5),
                new Gift(Material.ENDER_PEARL, 1, 3, 3),
                new Gift(Material.NAME_TAG, 1, 1, 3),
                new Gift(Material.DIAMOND, 1, 1, 1)),
            List.of(new Find(Treasure.KING_COAL, 30), new Find(Treasure.KING_SOCKS, 10), new Find(Treasure.WRAPPED_GIFT, 60)),
            null, Writing.PROTOCOL)));

    static Hoard of(String structure) {
        return BY_STRUCTURE.getOrDefault(structure, NONE);
    }
}
