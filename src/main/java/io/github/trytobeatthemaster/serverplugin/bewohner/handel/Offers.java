package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Welche Geschäfte ein Villager gerade macht. Gleiche Lage, gleiche Liste: So lässt sich ein Knopf später nachprüfen. */
record Offers(UUID villager, String profession, boolean adult, Standing standing, boolean word, int generous,
              int day, String fetched, Function<Good, Supply> supply) {

    private static final int PURCHASES = 3;
    private static final int MOST_PACKS = 4;
    /** Im Tausch zählt Rohes mehr, als es in Talern brächte, in Prozent */
    private static final int BARTER_PERCENT = 150;

    /** Stammangebot ohne Tagesauswahl. */
    static List<Offer> of(UUID villager, String profession, boolean adult, Standing standing, boolean word,
                          Function<Good, Supply> supply) {
        return new Offers(villager, profession, adult, standing, word, 0, 0, null, supply).offers(Wares.of(villager, profession).stream().toList());
    }

    private Supply left(Wares.Ware ware) {
        return ware.from() == null ? Supply.GENUG : supply.apply(ware.from());
    }

    private Offer sale(Wares.Ware ware) {
        return Offer.sale(ware, Haggling.price(ware.price(), left(ware), standing, word, generous));
    }

    /** Einmal gewürfelt für alle Freunde, auch wenn der Vorrat inzwischen aus ist. */
    private Wares.Ware second() {
        List<Wares.Ware> more = Wares.more(profession);
        return more.isEmpty() || !standing.atLeast(Standing.BEFREUNDET) ? null
            : more.get((int) (Dice.roll(villager, "zweite Ware", day) * more.size()));
    }

    /** Auch Ausverkauftes bleibt in der Auslage. */
    private List<Wares.Ware> display() {
        List<Wares.Ware> wares = new ArrayList<>();
        if (adult && standing.atLeast(Standing.MISSTRAUISCH)) {
            Wares.staple(villager, profession).ifPresent(wares::add);
            Wares.Ware second = second();
            Wares.more(profession).stream().filter(ware -> ware == second || ware.item().equals(fetched)).forEach(wares::add);
        }
        return wares;
    }

    List<Offer> today() {
        return offers(display());
    }

    List<Wares.Ware> soldOut() {
        return display().stream().filter(ware -> left(ware) == Supply.LEER).toList();
    }

    List<Offer> requests() {
        if (!adult || !standing.atLeast(Standing.FREMD) || fetched != null) {
            return List.of();
        }
        Wares.Ware second = second();
        return Wares.more(profession).stream().filter(ware -> ware != second && left(ware) != Supply.LEER)
            .map(this::sale).toList();
    }

    private List<Offer> offers(List<Wares.Ware> wares) {
        List<Offer> offers = new ArrayList<>();
        if (!adult || !standing.atLeast(Standing.MISSTRAUISCH)) {
            return offers;
        }
        wares.stream().filter(ware -> left(ware) != Supply.LEER).map(this::sale).forEach(offers::add);
        List<Wares.Raw> missing = Wares.RAW.stream().filter(raw -> raw.price(supply.apply(raw.good())) > 0)
            .sorted(Comparator.comparing(raw -> supply.apply(raw.good()))).toList();
        missing.stream().limit(PURCHASES).forEach(raw -> offers.add(Offer.purchase(raw, raw.price(supply.apply(raw.good())))));
        if (!wares.isEmpty() && left(wares.getFirst()) != Supply.LEER) {
            Wares.Ware ware = wares.getFirst();
            Supply left = left(ware);
            missing.stream().filter(raw -> raw.good() != ware.from() && supply.apply(raw.good()).lacking()).findFirst().ifPresent(raw -> {
                int worth = raw.price(supply.apply(raw.good())) * BARTER_PERCENT;
                int packs = Math.ceilDiv(Haggling.list(ware.price(), left) * 100, worth);
                if (packs <= MOST_PACKS) {
                    offers.add(Offer.barter(ware, raw, packs));
                }
            });
        }
        return offers;
    }
}
