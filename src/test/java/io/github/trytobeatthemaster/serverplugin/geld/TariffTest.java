package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TariffTest {

    private static final Tariff IRON = new Tariff(8, 3, 2);
    private static final Tariff WHEAT = new Tariff(16, 1, 5);

    private static Tariff.Quote<String> quote(Map<String, Integer> offered, long left, boolean market) {
        return Tariff.quote(offered, ware -> ware.equals("Eisen") ? IRON : WHEAT, ware -> 0, left, market);
    }

    @Test
    void nurGanzeBuendel() {
        assertEquals(new Tariff.Line(0, 0, 0, false), WHEAT.sell(0, 15, 100));
        assertEquals(new Tariff.Line(1, 16, 1, false), WHEAT.sell(0, 31, 100));
    }

    @Test
    void preisFaelltMitDerMengeAmSelbenTag() {
        assertEquals(8, IRON.sizeAfter(1));
        assertEquals(16, IRON.sizeAfter(2));
        assertEquals(32, IRON.sizeAfter(4));
        assertEquals(0, IRON.sizeAfter(6));
        // 2 x 8, 2 x 16 und 2 x 32 Stück, mehr nimmt an einem Tag niemand
        assertEquals(new Tariff.Line(6, 112, 18, false), IRON.sell(0, 10_000, 1_000));
    }

    @Test
    void aufgeteiltVerkaufenBringtNichtMehr() {
        int items = 112;
        int sold = 0;
        long taler = 0;
        while (true) {
            Tariff.Line line = IRON.sell(sold, Math.min(items, IRON.sizeAfter(sold)), 1_000);
            if (line.bundles() == 0) {
                break;
            }
            sold += line.bundles();
            items -= line.items();
            taler += line.taler();
        }
        assertEquals(IRON.sell(0, 112, 1_000).taler(), taler);
        assertEquals(0, items);
    }

    @Test
    void nimmtNurWasDieTagesgrenzeNochBezahlt() {
        Map<String, Integer> offered = new LinkedHashMap<>();
        offered.put("Eisen", 64);
        offered.put("Weizen", 64);
        Tariff.Quote<String> quote = quote(offered, 5, false);
        assertEquals(new Tariff.Line(1, 8, 3, true), quote.lines().get("Eisen"));
        assertEquals(new Tariff.Line(2, 32, 2, true), quote.lines().get("Weizen"));
        assertEquals(5, quote.total());
        assertEquals(0, quote(offered, 0, true).total());
    }

    @Test
    void marktzuschlagBleibtUnterDerTagesgrenze() {
        assertEquals(0, quote(Map.of("Weizen", 16), 120, true).bonus());
        assertEquals(1, quote(Map.of("Eisen", 48), 120, true).bonus());
        assertEquals(13, quote(Map.of("Eisen", 48), 120, true).total());
        for (long left = 0; left <= 130; left++) {
            assertTrue(quote(Map.of("Eisen", 5_000, "Weizen", 5_000), left, true).total() <= left);
        }
    }

    @Test
    void spieleZahlenAlleinWenigerUndSiegernMehr() {
        assertEquals(5, GameReward.amount(1, 1));
        assertEquals(20, GameReward.amount(1, 2));
        assertEquals(16, GameReward.amount(2, 2));
        assertEquals(13, GameReward.amount(3, 5));
        assertEquals(10, GameReward.amount(6, 2));
    }
}
