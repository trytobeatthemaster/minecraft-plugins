package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Haggling;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import io.github.trytobeatthemaster.serverplugin.geld.Resale;
import io.github.trytobeatthemaster.serverplugin.siedlung.lager.Donated;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** Was es an den Buden gibt, bringt beim Verkaufen immer weniger, als es kostet. Auch ohne die Kennung "gekauft". */
class MarketResaleTest {

    @Test
    void dorfwareBringtAuchAlsMarktwareKeinenGewinn() {
        for (Wares.Ware ware : Wares.sold()) {
            double worth = Resale.taler(ware.item());
            for (List<Treats.Ware> stall : Treats.WARES.values()) {
                for (Treats.Ware treat : stall) {
                    if (treat.material().getKey().getKey().equals(ware.item())) {
                        assertEquals(0, treat.amount() * worth, treat.name());
                    }
                }
            }
            assertTrue(worth * ware.amount() < Haggling.cheapest(ware), ware.item());
        }
    }

    @Test
    void jedeBudeHatWare() {
        assertEquals(EnumSet.allOf(Goods.class), Treats.WARES.keySet());
    }

    @Test
    void ankaufBringtWenigerAlsDerBilligsteKauf() {
        for (Goods goods : Goods.values()) {
            // Eine Woche lang alle zehn Minuten, dann noch das beste Ergebnis beim Feilschen
            long cheapest = LongStream.range(0, 7 * 24 * 6)
                .map(step -> {
                    Prices prices = new Prices(Clock.fixed(Instant.EPOCH.plus(Duration.ofMinutes(10 * step)), ZoneOffset.UTC));
                    return Prices.Deal.HALF.apply(prices.quote(goods).total(), prices.highest(goods));
                }).min().orElseThrow();
            for (Treats.Ware ware : Treats.WARES.get(goods)) {
                double worth = ware.amount() * Resale.taler(ware.material());
                double donated = ware.amount() * Donated.taler(ware.material());
                assertTrue(donated < cheapest, ware + " bringt geschenkt " + donated);
                assertTrue(worth < cheapest, ware + " bringt " + worth + " und kostet mindestens " + cheapest);
            }
        }
    }
}
