package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WillTest {

    private static final Point HERE = new Point(0, 64, 0);

    private final Mind mind = new Mind(new UUID(5, 5), "berta", "Berta", true, Traits.of(0, 0, 0, 0, 0));
    private final Village village = new Village("0,0");
    private final Will will = new Will();

    private Situation at(long now, int time, boolean working, boolean soldOut) {
        return at(now, time, working, soldOut, HERE);
    }

    private Situation at(long now, int time, boolean working, boolean soldOut, Point here) {
        return new Situation(now, 0, time, 0, here, false, false, false, 100_000, true, working, false, soldOut, true,
            Map.of(Where.HIER, here, Where.EIGENE_TUER, new Point(here.x() + 5, 64, 0)), List.of());
    }

    private void hungry() {
        mind.needs().add(Need.SATT, -100);
    }

    @Test
    void hungerWinsAndIsExplained() {
        hungry();
        Choice choice = will.think(mind, at(1000, 9500, false, false), village).orElseThrow();
        assertEquals("essen", choice.deed().id());
        assertTrue(will.why().contains("Hunger 60"), will.why());
        will.end(Will.End.DONE, mind, 1200, false);
        assertEquals(50, mind.needs().get(Need.SATT));
        assertEquals(List.of("essen"), will.diary());
    }

    @Test
    void soldOutTradersAreLeftAlone() {
        hungry();
        assertTrue(will.think(mind, at(1000, 3000, true, true), village).isEmpty());
    }

    @Test
    void workLeavesAtLeast85PercentToVanilla() {
        Deed eat = Deeds.find("essen").orElseThrow();
        hungry();
        assertTrue(will.think(mind, at(1000, 3000, true, false), village).isPresent());
        will.end(Will.End.DONE, mind, 1200, true);
        // 200 Ticks sind 15 Prozent von 1333
        assertFalse(will.allows(eat, at(2320, 3000, true, false), false));
        assertTrue(will.allows(eat, at(2340, 3000, true, false), false));
    }

    @Test
    void interruptedDeedIsResumedButOnlySoon() {
        hungry();
        Choice choice = will.think(mind, at(1000, 9500, false, false), village).orElseThrow();
        will.end(Will.End.INTERRUPTED, mind, 1040, false);
        assertNull(will.current());
        assertEquals(Optional.of(choice), will.think(mind, at(1040 + Will.LONG_BREAK, 9500, false, false), village));
        will.end(Will.End.INTERRUPTED, mind, 2000, false);
        assertFalse(will.think(mind, at(2000 + 1300, 9500, false, false), village).filter(next -> next == choice).isPresent());
    }

    @Test
    void threeFailuresLeadToDoubt() {
        for (int i = 1; i <= 3; i++) {
            for (Need need : Need.values()) {
                mind.needs().add(need, -100);
            }
            assertFalse(will.takeDoubt());
            // Ein gescheiterter Ort bleibt gesperrt, deshalb jedes Mal woanders
            assertTrue(will.think(mind, at(2000L * i, 9500, false, false, new Point(i, 64, 0)), village).isPresent(), "Versuch " + i);
            will.end(Will.End.FAILED, mind, 2000L * i + 20, false);
        }
        assertTrue(will.takeDoubt());
        assertFalse(will.takeDoubt());
        assertTrue(will.think(mind, at(7000, 9500, false, false), village).isEmpty());
    }

    @Test
    void nobodyActsAtNight() {
        hungry();
        assertTrue(will.think(mind, at(1000, 12_500, false, false), village).isEmpty());
    }
}
