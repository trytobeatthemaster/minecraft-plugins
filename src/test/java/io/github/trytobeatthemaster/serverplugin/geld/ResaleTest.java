package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Haggling;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import io.github.trytobeatthemaster.serverplugin.siedlung.lager.Donated;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Design;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Designs;
import io.github.trytobeatthemaster.serverplugin.weihnachten.PlanStore;
import java.util.Random;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/** Kaufen, umwandeln und wieder verkaufen darf sich nie lohnen. Die Buden prüft MarketResaleTest. */
class ResaleTest {

    @Test
    void dorfwareBringtAuchPaketweiseKeinenGewinn() {
        for (Wares.Ware ware : Wares.sold()) {
            assertTrue(ware.amount() * Resale.taler(ware.item()) < Haggling.cheapest(ware), ware.item());
        }
    }

    @Test
    void umwandelnZaehltMit() {
        assertEquals(1.1, Resale.taler(Material.GOLD_INGOT), 0.001);
        assertEquals(9.9, Resale.taler("gold_block"), 0.001);
        assertEquals(Resale.taler("white_wool"), Resale.taler("red_wool"));
        assertEquals(36 * Resale.taler(Material.COOKIE), Resale.taler("hay_block"), 0.001);
        assertEquals(0, Resale.taler("spruce_planks"));
    }

    @Test
    void abgebauteBauplaeneBringenWenigerAlsSieKosten() {
        for (Design design : Designs.ALL) {
            PlanStore.Offer offer = PlanStore.Offer.of(design);
            long price = ShopRules.planPrice(offer.blocks(), offer.goldBlocks());
            for (int seed = 0; seed < 25; seed++) {
                double worth = design.plan(new Random(seed)).blocks().values().stream().mapToDouble(Resale::taler).sum();
                assertTrue(worth < price, design.id() + " bringt " + worth + " und kostet " + price);
            }
        }
    }

    /** Auch wer Gekauftes zerlegt und einem Ort schenkt, macht keinen Gewinn. */
    @Test
    void gekauftesSchenkenLohntSichNicht() {
        for (Design design : Designs.ALL) {
            PlanStore.Offer offer = PlanStore.Offer.of(design);
            long price = ShopRules.planPrice(offer.blocks(), offer.goldBlocks());
            for (int seed = 0; seed < 25; seed++) {
                double worth = design.plan(new Random(seed)).blocks().values().stream().mapToDouble(Donated::taler).sum();
                assertTrue(worth < price, design.id() + " bringt geschenkt " + worth + " und kostet " + price);
            }
        }
        for (Decoration decoration : Decoration.values()) {
            double worth = decoration.contents().stream().mapToDouble(part -> part.getValue() * Donated.taler(part.getKey())).sum();
            assertTrue(worth < decoration.price(), decoration + " bringt geschenkt " + worth);
        }
    }

    @Test
    void schmuckBringtWenigerAlsErKostet() {
        for (Decoration decoration : Decoration.values()) {
            double worth = decoration.contents().stream().mapToDouble(part -> part.getValue() * Resale.taler(part.getKey())).sum();
            assertTrue(worth < decoration.price(), decoration + " bringt " + worth);
        }
    }
}
