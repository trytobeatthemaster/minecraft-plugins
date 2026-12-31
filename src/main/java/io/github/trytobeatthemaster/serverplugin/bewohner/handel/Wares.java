package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Was ein Dorf verkauft und was es annimmt. Es verkauft nur Fertiges und kauft nur Rohes, sonst könnte man Waren zwischen
 * zwei Dörfern im Kreis tragen.
 *
 * <p>Neue Ware: Nichts, was ein Dorf, der Ankauf in {@code /taler} oder ein Villager für Smaragde nimmt, auch nicht nach
 * dem Verarbeiten. Lässt sie sich hinstellen, verliert sie ihre Kennung, dann darf auch keine Bitte sie wollen.
 * VillageResaleTest prüft das.
 */
public final class Wares {

    /**
     * Verkauft wird immer ein ganzes Paket, es kostet das Dorf eine Last.
     *
     * @param label Mehrzahl, wie sie nach einer Zahl steht
     * @param from  woraus es gemacht ist, null wenn das nie ausgeht
     * @param words Wörter, mit denen ein Spieler danach fragt, für {@link #speaksOf}
     */
    public record Ware(String item, int amount, String label, int price, Good from, List<String> words) {
        String pack() {
            return amount + " " + label;
        }
    }

    /**
     * Angenommen wird immer ein ganzes Paket, das sind zwei Lasten.
     *
     * @param fits  welche Gegenstände dazugehören, sie dürfen gemischt sein
     * @param kinds alle beim Namen
     * @param words wie bei {@link Ware}
     */
    public record Raw(Good good, int amount, String label, String kinds, Predicate<String> fits, Map<Supply, Integer> prices,
                      List<String> words) {

        static final int LOADS = 2;

        /** 0, wenn das Dorf genug davon hat. */
        int price(Supply supply) {
            return prices.getOrDefault(supply, 0);
        }

        public int best() {
            return prices.values().stream().mapToInt(Integer::intValue).max().orElseThrow();
        }
    }

    private static final Ware CHAINS = new Ware("iron_chain", 8, "Ketten", 12, Good.METALL, List.of("kette"));

    /** Macht satt */
    public static final String FOOD = "essen";

    /** Je Beruf ein Stück, der Schäfer hat eine eigene Farbe. */
    private static final Map<String, Ware> CRAFT = Map.ofEntries(
        Map.entry("farmer", new Ware("bread", 16, "Brote", 8, Good.NAHRUNG, List.of("brot", "brote", "brötchen", FOOD))),
        Map.entry("fisherman", new Ware("cooked_cod", 12, "gebratene Kabeljaus", 8, Good.NAHRUNG, List.of("kabeljau", "fisch", FOOD))),
        Map.entry("butcher", new Ware("cooked_porkchop", 8, "gebratene Koteletts", 8, Good.NAHRUNG,
            List.of("kotelett", "fleisch", "schnitzel", "braten", FOOD))),
        Map.entry("fletcher", new Ware("arrow", 32, "Pfeile", 10, Good.HOLZ, List.of("pfeil"))),
        Map.entry("cartographer", new Ware("map", 2, "leere Karten", 10, Good.HOLZ, List.of("karte", "landkarte"))),
        Map.entry("leatherworker", new Ware("item_frame", 4, "Rahmen", 10, Good.HOLZ, List.of("rahmen", "bilderrahmen"))),
        Map.entry("mason", new Ware("bricks", 16, "Ziegelblöcke", 14, Good.STEIN, List.of("ziegel"))),
        Map.entry("cleric", new Ware("glowstone_dust", 12, "Glowstonestaub", 12, null, List.of("glowstone", "leuchtst"))),
        Map.entry("armorer", CHAINS), Map.entry("weaponsmith", CHAINS), Map.entry("toolsmith", CHAINS));
    private static final String SHEPHERD = "shepherd";
    private static final List<Ware> CARPETS = List.of(carpet("white", "weiße"), carpet("red", "rote"), carpet("green", "grüne"),
        carpet("blue", "blaue"), carpet("yellow", "gelbe"), carpet("brown", "braune"), carpet("gray", "graue"),
        carpet("light_blue", "hellblaue"));

    /** In fester Reihenfolge, bei gleicher Not kommt das Obere zuerst. */
    static final List<Raw> RAW = List.of(
        new Raw(Good.HOLZ, 16, "Baumstämme", "Stämme aller Art, nicht entrindet",
            item -> item.endsWith("_log") && !item.startsWith("stripped_"), prices(1, 2, 3),
            List.of("baumst", "stamm", "stämme", "holz")),
        new Raw(Good.STEIN, 32, "Bruchsteine", "Bruchstein und Bruchtiefenschiefer",
            Set.of("cobblestone", "cobbled_deepslate")::contains, prices(1, 2, 3),
            List.of("bruchst", "stein", "cobble")),
        new Raw(Good.NAHRUNG, 32, "Feldfrüchte", "Weizen, Karotten, Kartoffeln und Rote Bete",
            Set.of("wheat", "carrot", "potato", "beetroot")::contains, prices(2, 3, 4),
            List.of("feldfr", "weizen", "karotte", "kartoffel", "bete", "ernte")),
        new Raw(Good.WOLLE, 16, "Blöcke weiße Wolle", "nur weiße Wolle", "white_wool"::equals, prices(2, 3, 4), List.of("wolle")),
        new Raw(Good.METALL, 8, "Eisenbarren", "nur Eisenbarren", "iron_ingot"::equals, prices(3, 4, 5), List.of("eisen", "barren")));

    /** Wer etwas davon herstellt oder heranschafft, hebt den Vorrat. */
    static final Map<String, Good> PRODUCERS = Map.of("farmer", Good.NAHRUNG, "fisherman", Good.NAHRUNG, "butcher", Good.NAHRUNG,
        SHEPHERD, Good.WOLLE, "mason", Good.STEIN, "fletcher", Good.HOLZ, "armorer", Good.METALL, "weaponsmith", Good.METALL,
        "toolsmith", Good.METALL);

    private Wares() {
    }

    private static Ware carpet(String color, String label) {
        return new Ware(color + "_carpet", 16, label + " Teppiche", 10, Good.WOLLE, List.of("teppich"));
    }

    private static Map<Supply, Integer> prices(int enough, int scarce, int none) {
        return Map.of(Supply.GENUG, enough, Supply.KNAPP, scarce, Supply.LEER, none);
    }

    /** Leer, wenn er nichts herstellt. */
    static Optional<Ware> of(UUID villager, String profession) {
        return SHEPHERD.equals(profession) ? Optional.of(CARPETS.get((int) (Dice.roll(villager, "teppich", 0) * CARPETS.size())))
            : Optional.ofNullable(CRAFT.get(profession));
    }

    /** Alles, was es in irgendeinem Dorf zu kaufen gibt. */
    public static List<Ware> sold() {
        Map<String, Ware> all = new LinkedHashMap<>();
        CRAFT.values().forEach(ware -> all.put(ware.item(), ware));
        CARPETS.forEach(ware -> all.put(ware.item(), ware));
        return List.copyOf(all.values());
    }

    public static List<Raw> bought() {
        return RAW;
    }

    /** Kommt eines dieser Wörter im Text vor? Kurze nur für sich, lange auch als Anfang: "karte" steckt in "Karten". */
    public static boolean speaksOf(String text, Collection<String> words) {
        String plain = " " + text.toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{N}]+", " ").strip() + " ";
        return words.stream().anyMatch(word -> plain.contains(word.length() <= 4 ? " " + word + " " : " " + word));
    }

    /** Alles, womit irgendein Dorf handelt, so wie Spieler es nennen. */
    public static Set<String> words() {
        return Stream.concat(sold().stream().map(Ware::words), RAW.stream().map(Raw::words)).flatMap(List::stream)
            .collect(Collectors.toUnmodifiableSet());
    }
}
