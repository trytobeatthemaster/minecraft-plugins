package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MasksTest {

    private final Masks masks = new Masks();

    @BeforeEach
    void names() {
        masks.visitor(UUID.randomUUID(), "Alex_99");
        masks.player(UUID.randomUUID(), "Anna");
        masks.player(UUID.randomUUID(), "Annabell");
        masks.self(UUID.randomUUID(), "Schatz (von Alex_99)");
        masks.neighbour(UUID.randomUUID(), "$1 [Boss]");
    }

    @Test
    void hidesEveryNameWhateverTheSpelling() {
        assertEquals("{besucher} und {besucher}s Axt, {besucher}!", masks.hide("ALEX_99 und Alex_99s Axt, alex!"));
        assertEquals("{freund1} mag {freund2}, {freund1}s Hund auch", masks.hide("Anna mag annabell, Annas Hund auch"));
        assertEquals("{ich} trifft {nachbar1}", masks.hide("Schatz (von Alex_99) trifft $1 [Boss]"));
    }

    @Test
    void typedNamesMayLookDifferent() {
        Masks masks = new Masks();
        masks.visitor(UUID.randomUUID(), "Der_Tom");
        masks.player(UUID.randomUUID(), "MaxMuster");
        masks.player(UUID.randomUUID(), "Freund");
        assertEquals("Hey {besucher}, {besucher} und {besucher}s Hund, der {freund1} und Frau {freund1}!",
            masks.hideTyped("Hey tom_, xTomx und Toms Hund, der max99 und Frau Muster!"));
        assertEquals("Tomate, Automat, der Maxl {freund2}", masks.hideTyped("Tomate, Automat, der Maxl freund"));
    }

    @Test
    void hidesTheAccountBehindANickToo() {
        Masks masks = new Masks();
        UUID visitor = UUID.randomUUID();
        masks.visitor(visitor, "Schneehase");
        masks.alsoKnownAs(visitor, "Tom_07");
        assertEquals("{besucher}, also {besucher} und {besucher}", masks.hideTyped("Schneehase, also tom und Tom_07"));
        assertEquals(Optional.of("Na, Schneehase?"), masks.reveal("Na, {besucher}?"));
    }

    @Test
    void leavesOtherWordsAlone() {
        assertEquals("Annanas, Alexander, hannah", masks.hide("Annanas, Alexander, hannah"));
    }

    @Test
    void putsNamesBackAndRefusesInventedOnes() {
        assertEquals(Optional.of("Alex_99, grüß Annabell und $1 [Boss]!"), masks.reveal("{besucher}, grüß {freund2} und {nachbar1}!"));
        assertTrue(masks.reveal("Hallo {freund3}").isEmpty());
        assertTrue(masks.reveal("Hallo {Admin}").isEmpty());
        assertTrue(masks.reveal("Hallo {besucher").isEmpty());
    }

    @Test
    void keepsOneSlotForEachPerson() {
        UUID id = UUID.randomUUID();
        masks.player(id, "Ben");
        masks.player(id, "Ben");
        assertEquals("{freund3}", masks.slot(id));
    }
}
