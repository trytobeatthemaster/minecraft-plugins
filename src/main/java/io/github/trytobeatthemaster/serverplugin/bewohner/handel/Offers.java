package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Welche Geschäfte ein Villager gerade macht. Gleiche Lage, gleiche Liste: So lässt sich ein Knopf später nachprüfen. */
final class Offers {

    private static final int PURCHASES = 3;
    private static final int MOST_PACKS = 4;
    /** Im Tausch zählt Rohes mehr, als es in Talern brächte, in Prozent */
    private static final int BARTER_PERCENT = 150;

    private Offers() {
    }

    /**
     * @param word   hat sich von diesem Spieler heute schon erweichen lassen
     * @param supply wie viel das Dorf wovon hat
     */
    static List<Offer> of(UUID villager, String profession, boolean adult, Standing standing, boolean word,
                          Function<Good, Supply> supply) {
        List<Offer> offers = new ArrayList<>();
        if (!adult || !standing.atLeast(Standing.MISSTRAUISCH)) {
            return offers;
        }
        Wares.Ware ware = Wares.of(villager, profession).orElse(null);
        Supply left = ware == null ? Supply.LEER : ware.from() == null ? Supply.GENUG : supply.apply(ware.from());
        if (left != Supply.LEER) {
            offers.add(Offer.sale(ware, Haggling.price(ware.price(), left, standing, word)));
        }
        List<Wares.Raw> missing = Wares.RAW.stream().filter(raw -> raw.price(supply.apply(raw.good())) > 0)
            .sorted(Comparator.comparing(raw -> supply.apply(raw.good()))).toList();
        missing.stream().limit(PURCHASES).forEach(raw -> offers.add(Offer.purchase(raw, raw.price(supply.apply(raw.good())))));
        if (left != Supply.LEER) {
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
