package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TradeBookTest {

    private static final String BELL = "10,-4";
    private static final Actor TOM = TestActors.named("Tom");
    private static final UUID BERTA = new UUID(4, 2);

    private TradeBook book = new TradeBook();
    private int day = 5;
    private List<String> people = List.of("farmer", "farmer", "none");

    private EstimatedStock stock() {
        return new EstimatedStock(book, () -> day, village -> people);
    }

    private void reload() {
        Gson gson = new Gson();
        book = gson.fromJson(gson.toJson(book), TradeBook.class);
        book.repair(day);
    }

    @Test
    void professionsFillTheShelves() {
        assertEquals(7, stock().level(BELL, Good.NAHRUNG));
        assertEquals(3, stock().level(BELL, Good.HOLZ));
        people = Collections.nCopies(12, "none");
        assertEquals(2, stock().level("anderes Dorf", Good.HOLZ));
        people = Collections.nCopies(12, "armorer");
        assertEquals(9, stock().level("Schmiededorf", Good.METALL));
    }

    @Test
    void tradingMovesTheShelvesAndDaysBringThemBack() {
        EstimatedStock stock = stock();
        assertTrue(stock.move(BELL, Good.HOLZ, 6));
        assertTrue(stock.move(BELL, Good.NAHRUNG, -2));
        assertEquals(9, stock.level(BELL, Good.HOLZ));
        reload();
        day++;
        assertEquals(8, stock().level(BELL, Good.HOLZ));
        assertEquals(6, stock().level(BELL, Good.NAHRUNG));
        day += 30;
        assertEquals(3, stock().level(BELL, Good.HOLZ));
        assertEquals(7, stock().level(BELL, Good.NAHRUNG));
    }

    @Test
    void nothingBelowEmptyOrAboveFull() {
        EstimatedStock stock = stock();
        assertFalse(stock.move(BELL, Good.HOLZ, -4));
        assertFalse(stock.move(BELL, Good.HOLZ, 40));
        assertEquals(3, stock.level(BELL, Good.HOLZ));
        assertTrue(stock.move(BELL, Good.HOLZ, -3));
        assertEquals(0, stock.level(BELL, Good.HOLZ));
    }

    /** Der teuerste Tausch bringt vier Pakete auf einmal, dafür ist immer Platz. */
    @Test
    void theBiggestBarterFits() {
        assertTrue(stock().move(BELL, Good.HOLZ, Wares.Raw.LOADS * 4));
    }

    @Test
    void fourDealsADayAndVillage() {
        for (int i = 0; i < TradeBook.DEALS_PER_DAY; i++) {
            assertEquals(4 - i, book.left(TOM.id(), BELL, day));
            book.dealt(TOM, BELL, day);
        }
        reload();
        assertEquals(0, book.left(TOM.id(), BELL, day));
        assertEquals(4, book.left(TOM.id(), "anderes Dorf", day));
        assertEquals(4, book.left(BERTA, BELL, day));
        assertEquals(4, book.left(TOM.id(), BELL, day + 1));
    }

    @Test
    void oneKindWordADay() {
        book.ask(TOM, BERTA, true, day);
        reload();
        assertTrue(book.asked(TOM.id(), BERTA, day) && book.soft(TOM.id(), BERTA, day));
        assertFalse(book.asked(TOM.id(), BERTA, day + 1) || book.soft(TOM.id(), BERTA, day + 1));
        assertFalse(book.asked(BERTA, BERTA, day));
    }

    @Test
    void damagedFilesStillLoad() {
        book = new Gson().fromJson("""
            {"shelves":{"10,-4":{"day":5,"usual":{"HOLZ":3,"GOLD":2},"loads":{"HOLZ":-7,"STEIN":null}},"leer":null,
             "alt":{"day":-200,"usual":{},"loads":{}}},"days":{"%s":null}}
            """.formatted(BERTA), TradeBook.class);
        book.repair(day);
        assertEquals(1, book.shelves().size());
        assertEquals(0, stock().level(BELL, Good.HOLZ));
        day++;
        assertEquals(1, stock().level(BELL, Good.HOLZ));
        TradeBook empty = new Gson().fromJson("{\"shelves\":null,\"days\":null}", TradeBook.class);
        empty.repair(day);
        assertEquals(4, empty.left(TOM.id(), BELL, day));
    }

    @Test
    void oneRequestPerPairAndDaySurvivesReload() {
        Actor sam = TestActors.named("Sam");
        UUID otto = new UUID(3, 2);
        Wares.Ware cake = Wares.more("farmer").getFirst();
        assertTrue(book.fetch(TOM, BERTA, cake, day));
        book.dealt(TOM, BELL, day);
        reload();
        assertFalse(book.fetch(TOM, BERTA, Wares.more("farmer").getLast(), day));
        assertEquals(cake.item(), book.fetched(TOM.id(), BERTA, day));
        assertEquals(3, book.left(TOM.id(), BELL, day));
        assertTrue(book.fetch(sam, BERTA, cake, day));
        assertTrue(book.fetch(TOM, otto, cake, day));
        day++;
        assertNull(book.fetched(TOM.id(), BERTA, day));
        assertTrue(book.fetch(TOM, BERTA, cake, day));
    }

    @Test
    void repairKeepsEarlierDealsAndHaggling() {
        for (String extra : List.of("", ",\"fetched\":null")) {
            book = new Gson().fromJson("""
                {"days":{"%s":{"day":5,"deals":{"10,-4":4},"asked":["%s"],"soft":["%s"]%s}}}
                """.formatted(TOM.id(), BERTA, BERTA, extra), TradeBook.class);
            book.repair(day);
            assertEquals(0, book.left(TOM.id(), BELL, day));
            assertTrue(book.asked(TOM.id(), BERTA, day) && book.soft(TOM.id(), BERTA, day));
            assertTrue(book.fetch(TOM, BERTA, Wares.more("farmer").getFirst(), day));
        }
    }
}
