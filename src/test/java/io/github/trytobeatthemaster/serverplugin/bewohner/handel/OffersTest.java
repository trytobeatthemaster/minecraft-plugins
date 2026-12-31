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
}
