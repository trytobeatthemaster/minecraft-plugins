package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Ankaufspreis einer Ware in ganzen Bündeln. Wer am selben Tag viel davon verkauft, braucht für
 * denselben Preis erst doppelt, dann viermal so viele Stücke, danach ist für den Tag Schluss.
 *
 * @param size  Stücke je Bündel
 * @param price Taler je Bündel
 * @param quota so viele Bündel, bis der Preis fällt
 */
record Tariff(int size, int price, int quota) {

    private static final int STAGES = 3;
    private static final int BONUS_PERCENT = 10;

    /** Was von einer Ware genommen wird und was es dafür gibt. capped: mehr ließ die Tagesgrenze nicht zu. */
    record Line(int bundles, int items, long taler, boolean capped) {
    }

    /** bonus ist in total schon enthalten. */
    record Quote<K>(Map<K, Line> lines, long bonus, long total) {
    }

    /** Stücke für das nächste Bündel, 0 wenn heute nichts mehr genommen wird. */
    int sizeAfter(int soldToday) {
        int stage = soldToday / quota;
        return stage < STAGES ? size << stage : 0;
    }

    Line sell(int soldToday, int offered, long budget) {
        int bundles = 0;
        int items = 0;
        long taler = 0;
        while (true) {
            int next = sizeAfter(soldToday + bundles);
            boolean enough = next > 0 && items + next <= offered;
            if (!enough || taler + price > budget) {
                return new Line(bundles, items, taler, enough);
            }
            bundles++;
            items += next;
            taler += price;
        }
    }

    /** Nimmt nur so viel, wie die Tagesgrenze noch bezahlt. left: was heute noch gutgeschrieben werden darf. */
    static <K> Quote<K> quote(Map<K, Integer> offered, Function<K, Tariff> tariffs, ToIntFunction<K> soldToday,
                              long left, boolean market) {
        long budget = left;
        while (budget + bonus(budget, market) > left) {
            budget--;
        }
        Map<K, Line> lines = new LinkedHashMap<>();
        long sum = 0;
        for (Map.Entry<K, Integer> offer : offered.entrySet()) {
            K ware = offer.getKey();
            Line line = tariffs.apply(ware).sell(soldToday.applyAsInt(ware), offer.getValue(), budget - sum);
            lines.put(ware, line);
            sum += line.taler();
        }
        return new Quote<>(lines, bonus(sum, market), sum + bonus(sum, market));
    }

    // Abgerundet, sonst brächte einzeln verkauft mehr als zusammen
    private static long bonus(long sum, boolean market) {
        return market ? sum * BONUS_PERCENT / 100 : 0;
    }
}
