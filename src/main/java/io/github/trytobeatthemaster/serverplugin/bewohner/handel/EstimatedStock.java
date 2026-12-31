package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import java.util.List;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * Vorräte, geschätzt aus den Berufen im Dorf. Was Spieler kaufen und bringen, zählt mit. Danach wandert der Vorrat eine Last
 * je Dorftag zurück zum Üblichen.
 */
final class EstimatedStock implements VillageStock {

    private static final int USUAL = 3;
    private static final int PER_PRODUCER = 2;
    private static final int LEAST = 1;
    private static final int MOST = 9;
    /** Ab so vielen Köpfen bleibt weniger übrig */
    private static final int CROWD = 12;
    private static final int ROOM = 16;

    private final TradeBook book;
    private final IntSupplier today;
    private final Function<String, List<String>> professions;

    /** @param professions Berufe aller, die im Dorf gerade da sind, auch "none" */
    EstimatedStock(TradeBook book, IntSupplier today, Function<String, List<String>> professions) {
        this.book = book;
        this.today = today;
        this.professions = professions;
    }

    @Override
    public double level(String village, Good good) {
        return good.raw() ? shelf(village).loads.getOrDefault(good, USUAL) : 0;
    }

    @Override
    public boolean move(String village, Good good, int loads) {
        int after = (int) level(village, good) + loads;
        if (!good.raw() || after < 0 || after > ROOM) {
            return false;
        }
        shelf(village).loads.put(good, after);
        return true;
    }

    private TradeBook.Shelf shelf(String village) {
        int day = today.getAsInt();
        TradeBook.Shelf shelf = book.shelves().computeIfAbsent(village, id -> {
            TradeBook.Shelf fresh = new TradeBook.Shelf();
            fresh.day = day;
            count(id, fresh);
            fresh.loads.putAll(fresh.usual);
            return fresh;
        });
        if (shelf.day != day) {
            count(village, shelf);
            // Läuft die Uhr nach einer verlorenen Datei wieder bei null los, bleibt der Vorrat, wie er ist
            int steps = Math.max(0, day - shelf.day);
            shelf.usual.forEach((good, usual) -> shelf.loads.merge(good, usual, (loads, target) ->
                loads < target ? Math.min(target, loads + steps) : Math.max(target, loads - steps)));
            shelf.day = day;
        }
        return shelf;
    }

    private void count(String village, TradeBook.Shelf shelf) {
        List<String> people = professions.apply(village);
        for (Good good : Good.values()) {
            if (good.raw()) {
                long producers = people.stream().filter(profession -> Wares.PRODUCERS.get(profession) == good).count();
                shelf.usual.put(good, (int) Math.clamp(USUAL + PER_PRODUCER * producers - (people.size() >= CROWD ? 1 : 0), LEAST, MOST));
            }
        }
    }
}
