package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Rechnet aus, wie überteuert es gerade ist. Aufschläge machen nie mehr als 30 Prozent aus, an der
 * Bude des Tages 50. Pfand kommt extra dazu.
 */
final class Prices {

    private static final double MAX = 1.3;
    private static final double MAX_SPECIAL = 1.5;
    private static final double SWING = 0.08;
    private static final double RENT = 0.2;
    /** Sonst fiele die Standmiete an billigen Buden nicht auf. */
    private static final long LEAST_RENT = 3;
    private static final double CROWD_PER_SALE = 0.05;
    private static final double CROWD_HALF_LIFE_MILLIS = 4 * 60_000;
    private static final double HOUR_MILLIS = 60 * 60_000;

    /** Woraus der Preis ohne Pfand besteht. */
    record Quote(long ware, long rent, long crowd) {
        long total() {
            return ware + rent + crowd;
        }
    }

    /** Was beim Feilschen herauskommt und wie oft auf zwölf Versuche. */
    enum Deal {
        HALF(1), QUARTER(3), LITTLE(3), NOTHING(3), FEE(2);

        private final int weight;

        Deal(int weight) {
            this.weight = weight;
        }

        /** highest: mehr darf es auch mit Beratungsgebühr nicht kosten. */
        long apply(long price, long highest) {
            return Math.max(1, switch (this) {
                case HALF -> Math.round(price * 0.5);
                case QUARTER -> Math.round(price * 0.75);
                case LITTLE -> Math.round(price * 0.9);
                case NOTHING -> price;
                case FEE -> Math.min(price + 1, Math.max(price, highest));
            });
        }
    }

    private record Crowd(double size, long time) {
    }

    private final Clock clock;
    private final Map<Goods, Crowd> crowds = new EnumMap<>(Goods.class);

    Prices(Clock clock) {
        this.clock = clock;
    }

    Quote quote(Goods goods) {
        double base = goods.price();
        // Jede Bude schwankt in ihrem eigenen Takt von 3 bis 8 Stunden
        double period = (3 + 0.7 * goods.ordinal()) * HOUR_MILLIS;
        long ware = Math.round(base * (1 + SWING * Math.sin(2 * Math.PI * (clock.millis() / period + goods.ordinal() * 0.37))));
        long rent = 0;
        if (goods == special()) {
            ware = Math.max(ware, goods.price());
            rent = Math.max(LEAST_RENT, Math.round(base * RENT));
        }
        long crowd = Math.clamp(Math.round(base * CROWD_PER_SALE * crowd(goods)), 0L, highest(goods) - ware - rent);
        return new Quote(ware, rent, crowd);
    }

    /** Mehr kostet es heute auf keinen Fall. */
    long highest(Goods goods) {
        return (long) (goods.price() * (goods == special() ? MAX_SPECIAL : MAX));
    }

    void sold(Goods goods) {
        crowds.put(goods, new Crowd(crowd(goods) + 1, clock.millis()));
    }

    private double crowd(Goods goods) {
        Crowd crowd = crowds.get(goods);
        return crowd == null ? 0 : crowd.size() * Math.pow(0.5, (clock.millis() - crowd.time()) / CROWD_HALF_LIFE_MILLIS);
    }

    /** Welche Bude heute Standmiete aufschlägt. Jede kommt in acht Tagen einmal dran. */
    Goods special() {
        Goods[] all = Goods.values();
        return all[(int) Math.floorMod(today() * 3, all.length)];
    }

    /** Steht für den ganzen Tag fest, neu anmelden hilft also nicht. */
    Deal haggle(UUID player, Goods goods) {
        var random = new SplittableRandom(player.getMostSignificantBits() ^ player.getLeastSignificantBits()
            ^ today() * 1_000_003 ^ goods.ordinal() * 97L);
        int roll = random.nextInt(12);
        for (Deal deal : Deal.values()) {
            roll -= deal.weight;
            if (roll < 0) {
                return deal;
            }
        }
        throw new IllegalStateException();
    }

    long today() {
        return LocalDate.now(clock).toEpochDay();
    }
}
