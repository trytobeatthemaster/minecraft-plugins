package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class OffersTest {

    private static final UUID BERTA = new UUID(4, 2);
    private static final Map<Good, Supply> USUAL = supplies(Supply.GENUG, Supply.GENUG, Supply.GENUG, Supply.GENUG, Supply.GENUG);

    /** Holz, Stein, Nahrung, Wolle, Metall. */
    private static Map<Good, Supply> supplies(Supply... supplies) {
        Map<Good, Supply> map = new EnumMap<>(Good.class);
        for (int i = 0; i < supplies.length; i++) {
            map.put(Good.values()[i], supplies[i]);
        }
        return map;
    }

    private static List<Offer> offers(String profession, Standing standing, boolean word, Map<Good, Supply> supplies) {
        return Offers.of(BERTA, profession, true, standing, word, supplies::get);
    }

    private static List<String> labels(String profession, Standing standing, Map<Good, Supply> supplies) {
        return offers(profession, standing, false, supplies).stream().map(Offer::label).toList();
    }

    @Test
    void aFarmerWithFullBarns() {
        List<Offer> offers = offers("farmer", Standing.BEFREUNDET, false,
            supplies(Supply.KNAPP, Supply.GENUG, Supply.REICHLICH, Supply.GENUG, Supply.LEER));
        assertEquals(List.of("16 Brote für 7 Taler", "8 Eisenbarren abgeben, 5 Taler", "16 Baumstämme abgeben, 2 Taler",
            "32 Bruchsteine abgeben, 1 Taler", "16 Brote gegen 8 Eisenbarren"), offers.stream().map(Offer::label).toList());
        assertEquals("kauf.bread.16.7", offers.getFirst().id());
        assertEquals("tausch.bread.metall.16.8", offers.getLast().id());
        assertEquals("Du verkaufst 16 Brote für 7 Taler.", offers.getFirst().line());
        assertEquals("Du kaufst 8 Eisenbarren für 5 Taler.", offers.get(1).line());
    }

    @Test
    void barterCostsWhatTheListSays() {
        List<Offer> offers = offers("farmer", Standing.ENG_BEFREUNDET, true,
            supplies(Supply.KNAPP, Supply.GENUG, Supply.REICHLICH, Supply.GENUG, Supply.GENUG));
        assertEquals("16 Brote gegen 48 Baumstämme", offers.getLast().label());
    }

    @Test
    void emptyShelvesSellNothingAndFullOnesBuyNothing() {
        assertTrue(offers("farmer", Standing.FREMD, false, supplies(Supply.GENUG, Supply.GENUG, Supply.LEER, Supply.GENUG, Supply.GENUG))
            .stream().allMatch(offer -> offer.kind() == Offer.Kind.ABGABE));
        Map<Good, Supply> full = supplies(Supply.REICHLICH, Supply.REICHLICH, Supply.REICHLICH, Supply.REICHLICH, Supply.REICHLICH);
        assertEquals(List.of("16 Brote für 7 Taler"), labels("farmer", Standing.FREMD, full));
        assertEquals(List.of(), labels("librarian", Standing.FREMD, full));
    }

    @Test
    void whoSellsWhat() {
        assertEquals(3, labels("librarian", Standing.FREMD, USUAL).size());
        assertEquals(3, labels("none", Standing.FREMD, USUAL).size());
        assertEquals("12 Glowstonestaub für 12 Taler", labels("cleric", Standing.FREMD, USUAL).getFirst());
        assertEquals(labels("armorer", Standing.FREMD, USUAL), labels("toolsmith", Standing.FREMD, USUAL));
        assertTrue(labels("shepherd", Standing.FREMD, USUAL).getFirst().endsWith("Teppiche für 10 Taler"));
        assertEquals(List.of(), Offers.of(BERTA, "farmer", false, Standing.BEFREUNDET, false, USUAL::get));
    }

    @Test
    void enemiesGetNothingAndTheWaryNoDiscount() {
        assertEquals(List.of(), offers("farmer", Standing.VERFEINDET, true, USUAL));
        assertEquals("16 Brote für 8 Taler", offers("farmer", Standing.MISSTRAUISCH, true, USUAL).getFirst().label());
    }

    @Test
    void pricesFollowSupplyAndFriendshipWithinLimits() {
        assertEquals(10, Haggling.price(10, Supply.GENUG, Standing.FREMD, false));
        assertEquals(10, Haggling.price(10, Supply.GENUG, Standing.BEFREUNDET, false));
        assertEquals(9, Haggling.price(10, Supply.GENUG, Standing.BEFREUNDET, true));
        assertEquals(9, Haggling.price(10, Supply.GENUG, Standing.ENG_BEFREUNDET, false));
        assertEquals(9, Haggling.price(10, Supply.GENUG, Standing.ENG_BEFREUNDET, true));
        assertEquals(13, Haggling.price(10, Supply.KNAPP, Standing.FREMD, false));
        assertEquals(12, Haggling.price(10, Supply.KNAPP, Standing.ENG_BEFREUNDET, true));
        for (Wares.Ware ware : Wares.sold()) {
            for (Supply supply : List.of(Supply.KNAPP, Supply.GENUG, Supply.REICHLICH)) {
                int list = Haggling.list(ware.price(), supply);
                for (Standing standing : Standing.values()) {
                    int best = Haggling.price(ware.price(), supply, standing, true);
                    assertTrue(best * 100 >= list * 85 && best <= list, ware + " " + supply + " " + standing);
                    assertTrue(best >= Haggling.cheapest(ware), ware + " " + supply + " " + standing);
                }
            }
        }
    }

    /** Dieselbe Frage am selben Tag hat dieselbe Antwort, und weder nie noch immer. */
    @Test
    void aKindWordHelpsSometimes() {
        int soft = 0;
        int hard = 0;
        for (int day = 0; day < 1000; day++) {
            UUID tom = new UUID(day % 7, 9);
            boolean friend = Haggling.softens(BERTA, 2, tom, Standing.BEFREUNDET, day);
            assertEquals(friend, Haggling.softens(BERTA, 2, tom, Standing.BEFREUNDET, day));
            assertFalse(Haggling.softens(BERTA, 2, tom, Standing.MISSTRAUISCH, day));
            soft += friend ? 1 : 0;
            hard += Haggling.softens(BERTA, -2, tom, Standing.FREMD, day) ? 1 : 0;
        }
        assertEquals(700, soft, 50);
        assertEquals(250, hard, 50);
    }

    /** Aus der Kennung allein muss hervorgehen, was vereinbart wurde. */
    @Test
    void idsAreUnique() {
        Set<String> ids = new HashSet<>();
        Set<Offer> offers = new HashSet<>();
        Stream.of("farmer", "mason", "fletcher", "cleric", "armorer").forEach(job -> {
            for (Supply supply : Supply.values()) {
                for (Standing standing : Standing.values()) {
                    for (Offer offer : offers(job, standing, true, supplies(supply, Supply.KNAPP, supply, supply, Supply.LEER))) {
                        ids.add(offer.id());
                        offers.add(offer);
                        assertTrue(offer.id().matches("[a-z_.0-9]+"), offer.id());
                        assertTrue(offer.id().startsWith(offer.thing() + "."));
                    }
                }
            }
        });
        assertEquals(offers.size(), ids.size());
    }

    @Test
    void villagesOnlySellWhatNoVillageBuys() {
        for (Wares.Ware ware : Wares.sold()) {
            assertTrue(Wares.bought().stream().noneMatch(raw -> raw.fits().test(ware.item())), ware.item());
        }
    }

    @Test
    void natureAndWordStayWithinBothLimits() {
        assertEquals(19, Haggling.price(20, Supply.GENUG, Standing.FREMD, false, 1));
        assertEquals(21, Haggling.price(20, Supply.GENUG, Standing.FREMD, false, -2));
        assertEquals(17, Haggling.price(20, Supply.GENUG, Standing.ENG_BEFREUNDET, true, 2));
        for (Wares.Ware ware : Wares.sold()) {
            int cheapest = Integer.MAX_VALUE;
            for (Supply supply : List.of(Supply.KNAPP, Supply.GENUG, Supply.REICHLICH)) {
                int list = Haggling.list(ware.price(), supply);
                for (Standing standing : Standing.values()) {
                    for (int trait = -2; trait <= 2; trait++) {
                        for (boolean word : List.of(true, false)) {
                            int price = Haggling.price(ware.price(), supply, standing, word, trait);
                            assertTrue(price * 100 >= list * Haggling.LOWEST_PERCENT && price * 100 <= list * 105, ware.item());
                            cheapest = Math.min(cheapest, price);
                        }
                    }
                }
            }
            assertEquals(cheapest, Haggling.cheapest(ware), ware.item());
        }
    }

    private Offers desk(String job, Standing standing, int day, String fetched) {
        return new Offers(BERTA, job, true, standing, true, 1, day, fetched, USUAL::get);
    }

    private List<Offer> sales(Offers offers) {
        return offers.today().stream().filter(offer -> offer.kind() == Offer.Kind.KAUF).toList();
    }

    @Test
    void everyJobHasAStableDailySelectionAndOnlyTheRestCanBeFetched() {
        for (String job : List.of("farmer", "fisherman", "shepherd", "butcher", "fletcher", "librarian", "cartographer", "cleric",
            "mason", "leatherworker", "armorer", "weaponsmith", "toolsmith")) {
            Offers usual = desk(job, Standing.FREMD, 0, null);
            assertEquals(1, sales(usual).size(), job);
            assertTrue(usual.requests().size() >= 2 && usual.requests().size() <= 4, job);
            Set<Wares.Ware> second = new HashSet<>();
            for (int day = 0; day < 40; day++) {
                Offers friend = desk(job, Standing.BEFREUNDET, day, null);
                List<Offer> sales = sales(friend);
                assertEquals(2, sales.size(), job);
                assertEquals(sales(usual).getFirst().ware(), sales.getFirst().ware());
                assertEquals(sales.getLast().ware(), sales(desk(job, Standing.ENG_BEFREUNDET, day, null)).getLast().ware());
                second.add(sales.getLast().ware());
                assertEquals(usual.requests().size() - 1, friend.requests().size());
                for (Offer extra : friend.requests()) {
                    assertFalse(sales.contains(extra));
                    assertTrue(Wares.sold().contains(extra.ware()));
                    assertTrue(Wares.speaksOf(extra.label(), extra.words()), extra.label());
                    Offers after = desk(job, Standing.BEFREUNDET, day, extra.ware().item());
                    assertTrue(after.requests().isEmpty());
                    assertTrue(sales(after).contains(extra));
                    assertEquals(3, sales(after).size());
                    Supply stock = extra.ware().from() == null ? Supply.GENUG : USUAL.get(extra.ware().from());
                    assertEquals(Haggling.price(extra.ware().price(), stock, Standing.BEFREUNDET, true, 1), extra.price());
                }
            }
            assertTrue(second.size() > 1, job);
        }
    }

    @Test
    void requestsRespectTrustJobAndStock() {
        for (Standing low : List.of(Standing.MISSTRAUISCH, Standing.VERFEINDET)) {
            assertTrue(desk("farmer", low, 2, null).requests().isEmpty());
        }
        assertTrue(desk("none", Standing.BEFREUNDET, 2, null).requests().isEmpty());
        assertTrue(new Offers(BERTA, "farmer", false, Standing.BEFREUNDET, false, 2, 4, null, USUAL::get).requests().isEmpty());
        Offers empty = new Offers(BERTA, "farmer", true, Standing.BEFREUNDET, false, 1, 4, null, good -> Supply.LEER);
        assertTrue(empty.requests().isEmpty());
        assertTrue(sales(empty).isEmpty());
        assertEquals(2, empty.soldOut().size());
        assertEquals(List.of("eisentür"), Wares.mentioned("Hast du Eisentüren?"));
        assertEquals(List.of("ziegeltreppe"), Wares.mentioned("Ich brauche Ziegeltreppen"));
        assertEquals(List.of("kartentisch"), Wares.mentioned("Einen Kartentisch bitte"));
        assertEquals(1, sales(desk("farmer", Standing.FREMD, 2, "diamond")).size());
    }
}
