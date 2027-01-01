package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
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
        Map.entry("mason", new Ware("bricks", 16, "Ziegelblöcke", 14, Good.STEIN, List.of("ziegel", "ziegelblock", "ziegelblöcke"))),
        Map.entry("cleric", new Ware("glowstone_dust", 12, "Glowstonestaub", 12, null, List.of("glowstone", "leuchtst"))),
        Map.entry("armorer", CHAINS), Map.entry("weaponsmith", CHAINS), Map.entry("toolsmith", CHAINS));
    private static final String SHEPHERD = "shepherd";
    private static final List<Ware> CARPETS = List.of(carpet("white", "weiße"), carpet("red", "rote"), carpet("green", "grüne"),
        carpet("blue", "blaue"), carpet("yellow", "gelbe"), carpet("brown", "braune"), carpet("gray", "graue"),
        carpet("light_blue", "hellblaue"));

    private static final Ware LECTERN = new Ware("lectern", 1, "Lesepult", 12, Good.HOLZ, List.of("lesepult", "pult"));
    private static final Ware TORCHES = new Ware("torch", 32, "Fackeln", 10, Good.HOLZ, List.of("fackel", "licht"));
    private static final Ware SIGNS = new Ware("oak_sign", 6, "Eichenschilder", 10, Good.HOLZ, List.of("eichenschild", "schilder"));
    private static final Ware PAINTINGS = new Ware("painting", 4, "Gemälde", 14, Good.WOLLE, List.of("gemälde", "bilder"));
    private static final Ware BARS = new Ware("iron_bars", 24, "Eisengitter", 20, Good.METALL, List.of("eisengitter", "gitter"));
    private static final Ware DOORS = new Ware("iron_door", 3, "Eisentüren", 16, Good.METALL, List.of("eisentür", "türen", "tür"));

    /** Dazu kommt die Auswahl für Freunde und auf Nachfrage. */
    private static final Map<String, List<Ware>> MORE = Map.ofEntries(
        Map.entry("farmer", List.of(
            new Ware("cake", 1, "Kuchen", 12, Good.NAHRUNG, List.of("kuchen", "torte", FOOD)),
            new Ware("beetroot_soup", 1, "Rote-Bete-Suppe", 5, Good.NAHRUNG, List.of("suppe", "rote bete suppe", FOOD)),
            new Ware("jack_o_lantern", 6, "Kürbislaternen", 14, Good.NAHRUNG, List.of("kürbislaterne", "licht")))),
        Map.entry("fisherman", List.of(
            new Ware("cooked_salmon", 12, "gebratene Lachse", 12, Good.NAHRUNG, List.of("lachs", FOOD)),
            new Ware("barrel", 4, "Fässer", 14, Good.HOLZ, List.of("fass", "fässer")))),
        Map.entry("butcher", List.of(
            new Ware("cooked_beef", 8, "Steaks", 12, Good.NAHRUNG, List.of("steak", "rindfleisch", FOOD)),
            new Ware("cooked_chicken", 12, "Brathähnchen", 10, Good.NAHRUNG, List.of("brathähnchen", "hähnchen", FOOD)),
            new Ware("cooked_mutton", 10, "Stücke Hammelfleisch", 10, Good.NAHRUNG, List.of("hammel", "lammfleisch", FOOD)))),
        Map.entry("shepherd", List.of(PAINTINGS,
            new Ware("white_banner", 3, "weiße Banner", 20, Good.WOLLE, List.of("banner", "fahne")))),
        Map.entry("fletcher", List.of(TORCHES,
            new Ware("target", 4, "Zielblöcke", 14, Good.HOLZ, List.of("zielblock", "zielblöcke", "zielscheibe")))),
        Map.entry("cartographer", List.of(SIGNS, CRAFT.get("leatherworker"),
            new Ware("cartography_table", 1, "Kartentisch", 10, Good.HOLZ, List.of("kartentisch")))),
        Map.entry("librarian", List.of(SIGNS,
            new Ware("chiseled_bookshelf", 4, "gemeißelte Bücherregale", 16, Good.HOLZ, List.of("bücherregal", "regal")))),
        Map.entry("leatherworker", List.of(PAINTINGS,
            new Ware("bundle", 1, "Bündel", 16, Good.WOLLE, List.of("bündel", "beutel")))),
        Map.entry("mason", List.of(
            new Ware("brick_stairs", 24, "Ziegeltreppen", 20, Good.STEIN, List.of("ziegeltreppe", "treppe")),
            new Ware("brick_wall", 16, "Ziegelmauern", 16, Good.STEIN, List.of("ziegelmauer", "mauer")),
            new Ware("flower_pot", 8, "Blumentöpfe", 10, Good.STEIN, List.of("blumentopf", "blumentöpfe")))),
        Map.entry("cleric", List.of(TORCHES,
            new Ware("redstone_lamp", 6, "Redstone-Lampen", 20, null, List.of("redstonelampe", "lampe", "licht")))),
        Map.entry("armorer", List.of(BARS, DOORS)),
        Map.entry("weaponsmith", List.of(BARS,
            new Ware("grindstone", 1, "Schleifstein", 10, Good.STEIN, List.of("schleifstein")))),
        Map.entry("toolsmith", List.of(DOORS,
            new Ware("iron_trapdoor", 4, "Eisenfalltüren", 20, Good.METALL, List.of("eisenfalltür", "falltür")))));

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

    /** Der Bibliothekar hat mit der Tagesauswahl sein erstes eigenes Angebot bekommen. */
    static Optional<Ware> staple(UUID villager, String profession) {
        return profession.equals("librarian") ? Optional.of(LECTERN) : of(villager, profession);
    }

    static List<Ware> more(String profession) {
        return MORE.getOrDefault(profession, List.of());
    }

    /** Alles, was es in irgendeinem Dorf zu kaufen gibt. */
    public static List<Ware> sold() {
        Map<String, Ware> all = new LinkedHashMap<>();
        all.put(LECTERN.item(), LECTERN);
        CRAFT.values().forEach(ware -> all.put(ware.item(), ware));
        MORE.values().forEach(wares -> wares.forEach(ware -> all.put(ware.item(), ware)));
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

    private static final Set<String> WORDS = Stream.concat(sold().stream().map(Ware::words), RAW.stream().map(Raw::words)).flatMap(List::stream)
        .collect(Collectors.toUnmodifiableSet());

    private static final Pattern GOODS = Pattern.compile("(?U)\\b(?:" + WORDS.stream()
        .sorted(Comparator.comparingInt(String::length).reversed())
        .map(word -> Pattern.quote(word) + (word.length() <= 4 ? "\\b" : "")).collect(Collectors.joining("|")) + ")");

    /** Bei „Eisentüren“ zählt nur die Tür, nicht auch der Rohstoff Eisen. */
    public static List<String> mentioned(String text) {
        String plain = text.toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{N}]+", " ");
        return GOODS.matcher(plain).results().map(MatchResult::group).distinct().toList();
    }

    /** Alles, womit irgendein Dorf handelt, so wie Spieler es nennen. */
    public static Set<String> words() {
        return WORDS;
    }
}
