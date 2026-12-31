package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Understanding.Intent;
import org.junit.jupiter.api.Test;

class UnderstandingTest {

    @Test
    void keywordsAreUnderstood() {
        assertEquals(Intent.BEFINDEN, Understanding.of("Na, wie geht's dir?"));
        assertEquals(Intent.BEFINDEN, Understanding.of("WIE GEHT ES DIR"));
        assertEquals(Intent.NEUES, Understanding.of("Was gibt es Neues?"));
        assertEquals(Intent.TUN, Understanding.of("Was machst du da?"));
        assertEquals(Intent.HILFE, Understanding.of("Kann ich dir helfen?"));
        assertEquals(Intent.ENTSCHULDIGUNG, Understanding.of("Hey, das tut mir leid!"));
        assertEquals(Intent.WITZ, Understanding.of("Erzähl mir einen Witz"));
        assertEquals(Intent.WETTER, Understanding.of("Schneit es gleich?"));
        assertEquals(Intent.WEIHNACHTEN, Understanding.of("Freust du dich auf Weihnachten?"));
        assertEquals(Intent.WEG, Understanding.of("Wo ist Otto?"));
        assertEquals(Intent.DANK, Understanding.of("Danke!"));
        assertEquals(Intent.GRUSS, Understanding.of("Hi"));
        assertEquals(Intent.ABSCHIED, Understanding.of("Tschüss"));
        assertEquals(Intent.BELEIDIGUNG, Understanding.of("du bist doof"));
        assertEquals(Intent.MITKOMMEN, Understanding.of("Komm mit!"));
    }

    @Test
    void nonsenseStaysNonsense() {
        assertEquals(Intent.UNKLAR, Understanding.of(""));
        assertEquals(Intent.UNKLAR, Understanding.of("?!?"));
        assertEquals(Intent.UNKLAR, Understanding.of("Dahinten steht ein Schrank"));
    }

    @Test
    void namesCountOnlyAsWords() {
        assertTrue(Understanding.mentions("Was hältst du von Otto?", "Otto"));
        assertFalse(Understanding.mentions("Ein Ottomotor", "Otto"));
    }

    @Test
    void directionsAreRight() {
        assertEquals("Etwa 40 Schritte nach Osten", Compass.describe(42, 1));
        assertEquals("Etwa 20 Schritte nach Norden", Compass.describe(0, -21));
        assertEquals("Etwa 30 Schritte nach Südwesten", Compass.describe(-21, 21));
        assertEquals("Steht doch gleich hier", Compass.describe(2, 2));
    }
}
