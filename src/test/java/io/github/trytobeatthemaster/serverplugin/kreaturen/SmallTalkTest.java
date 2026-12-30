package io.github.trytobeatthemaster.serverplugin.kreaturen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Phase;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Plans;
import io.github.trytobeatthemaster.serverplugin.weihnachten.ChristmasModule.Place;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SmallTalkTest {

    @Test
    void linesFitIntoABubble() {
        for (Line line : Line.values()) {
            line.texts().forEach(text -> assertTrue(text.length() <= Line.MAX_LENGTH, text));
        }
        Plans.ALL.forEach(plan -> plan.phases().stream().map(Phase::hint)
            .forEach(hint -> assertTrue(!hint.isBlank() && hint.length() <= Line.MAX_LENGTH, hint)));
    }

    @Test
    void sameLineNeverTwiceInARow() {
        Random random = new Random(7);
        String last = null;
        for (int i = 0; i < 300; i++) {
            String next = Line.EVERYDAY.pick(last, random);
            assertNotEquals(last, next);
            last = next;
        }
        assertEquals("Psst. Ich weiß da einen Ort.", Line.TRADER_RUMOR.pick("Psst. Ich weiß da einen Ort.", random));
    }

    @Test
    void cooldownBlocksUntilItEnds() {
        Cooldowns<String> cooldowns = new Cooldowns<>();
        assertTrue(cooldowns.use("a", 100, 20));
        assertFalse(cooldowns.use("a", 119, 20));
        assertTrue(cooldowns.ready("b", 100));
        cooldowns.prune(120);
        assertTrue(cooldowns.use("a", 120, 20));
    }

    @Test
    void rumorsPickTheNearestUnknownPlace() {
        List<Place> places = List.of(new Place("eispalast", "Eispalast", "world", 300, -300),
            new Place("krippe", "Krippe", "world", 100, 0), new Place("schlitten", "Rentierschlitten", "world_nether", 60, 0),
            new Place("schneekugel", "Schneekugel", "world", 5000, 0));
        Place first = Rumors.next(places, Set.of(), "world", 0, 0, 1500).orElseThrow();
        assertEquals("krippe", first.id());
        Place second = Rumors.next(places, Set.of(Rumors.key(first)), "world", 0, 0, 1500).orElseThrow();
        assertEquals("Eispalast, Nordosten, 420 Blöcke", Rumors.describe(second, 0, 0));
        assertTrue(Rumors.next(places, Set.of(Rumors.key(first), Rumors.key(second)), "world", 0, 0, 1500).isEmpty());
        // Wer schon davor steht, braucht kein Gerücht
        assertEquals("eispalast", Rumors.next(places, Set.of(), "world", 90, 0, 1500).orElseThrow().id());
    }

    @Test
    void directionsMatchTheMap() {
        assertEquals("Osten", Rumors.direction(10, 0));
        assertEquals("Süden", Rumors.direction(0, 10));
        assertEquals("Norden", Rumors.direction(0, -10));
        assertEquals("Westen", Rumors.direction(-10, 1));
    }

    @Test
    void hagglingMostlyHelps() {
        assertEquals(-1, Haggle.outcome(0.49));
        assertEquals(0, Haggle.outcome(0.6));
        assertEquals(1, Haggle.outcome(0.95));
    }
}
