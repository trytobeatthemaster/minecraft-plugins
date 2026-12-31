package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt.Prices.Deal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PricesTest {

    private static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-24T00:00:00Z");

        void pass(Duration time) {
            now = now.plus(time);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final TestClock clock = new TestClock();
    private final Prices prices = new Prices(clock);

    @Test
    void surchargesHaveALimitEvenInACrowd() {
        for (int step = 0; step < 24 * 8; step++) {
            for (Goods goods : Goods.values()) {
                for (int sale = 0; sale < 20; sale++) {
                    prices.sold(goods);
                }
                Prices.Quote quote = prices.quote(goods);
                assertTrue(quote.total() <= goods.price() * (goods == prices.special() ? 1.5 : 1.3), () -> goods + " " + quote);
                assertTrue(quote.ware() >= goods.price() * 0.9 - 0.5, () -> goods + " " + quote);
                assertTrue(quote.rent() >= 0 && quote.crowd() >= 0, () -> goods + " " + quote);
            }
            clock.pass(Duration.ofHours(1));
        }
    }

    @Test
    void crowdRaisesPriceAndFadesAgain() {
        Goods goods = Goods.values()[(prices.special().ordinal() + 1) % Goods.values().length];
        assertEquals(0, prices.quote(goods).crowd());
        long before = 0;
        for (int sale = 0; sale < 4; sale++) {
            prices.sold(goods);
            assertTrue(prices.quote(goods).crowd() >= before);
            before = prices.quote(goods).crowd();
        }
        assertTrue(before >= 1);
        clock.pass(Duration.ofMinutes(30));
        assertEquals(0, prices.quote(goods).crowd());
    }

    @Test
    void pricesMoveDuringTheDay() {
        for (Goods goods : Goods.values()) {
            long lowest = Long.MAX_VALUE;
            long highest = 0;
            for (int hour = 0; hour < 24; hour++) {
                long ware = prices.quote(goods).ware();
                lowest = Math.min(lowest, ware);
                highest = Math.max(highest, ware);
                clock.pass(Duration.ofHours(1));
            }
            assertTrue(highest > lowest, () -> goods + " steht still");
        }
    }

    @Test
    void everyStallIsSpecialOnceInEightDays() {
        Set<Goods> seen = EnumSet.noneOf(Goods.class);
        for (int day = 0; day < 8; day++) {
            Goods special = prices.special();
            for (int hour = 0; hour < 24; hour++) {
                Prices.Quote quote = prices.quote(special);
                assertTrue(quote.total() >= special.price() * 1.2 && quote.rent() >= 3, () -> special + " " + quote);
                clock.pass(Duration.ofHours(1));
            }
            seen.add(special);
        }
        assertEquals(EnumSet.allOf(Goods.class), seen);
    }

    @Test
    void hagglingIsFixedForTheDayAndEverythingCanHappen() {
        UUID player = UUID.randomUUID();
        Deal first = prices.haggle(player, Goods.KAKAO);
        clock.pass(Duration.ofHours(23));
        assertEquals(first, new Prices(clock).haggle(player, Goods.KAKAO));
        Set<Deal> seen = EnumSet.noneOf(Deal.class);
        for (int day = 0; day < 200; day++) {
            clock.pass(Duration.ofDays(1));
            seen.add(prices.haggle(player, Goods.KAKAO));
        }
        assertEquals(EnumSet.allOf(Deal.class), seen);
    }

    @Test
    void dealsNeverGiveMoneyAway() {
        for (Goods goods : Goods.values()) {
            long highest = prices.highest(goods);
            for (long price = goods.price() - 2; price <= highest; price++) {
                for (Deal deal : Deal.values()) {
                    long result = deal.apply(price, highest);
                    assertTrue(result >= 1 && result <= highest, () -> goods + " " + deal);
                }
                assertNotEquals(price, Deal.LITTLE.apply(price, highest));
            }
        }
        assertEquals(1, Deal.HALF.apply(1, 10));
        assertEquals(13, Deal.FEE.apply(12, 15));
        assertEquals(15, Deal.FEE.apply(15, 15));
    }
}
