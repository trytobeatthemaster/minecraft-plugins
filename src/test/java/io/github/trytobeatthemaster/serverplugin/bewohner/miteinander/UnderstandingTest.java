package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Understanding.Intent;
import java.util.List;
import java.util.Set;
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
        assertEquals(Intent.HANDELN, Understanding.of("Kann ich bitte etwas kaufen?"));
        assertEquals(Intent.HANDELN, Understanding.of("Hast du was zu essen?"));
        assertEquals(Intent.FEILSCHEN, Understanding.of("Geht das auch etwas günstiger, bitte?"));
        assertEquals(Intent.FEILSCHEN, Understanding.of("Kann ich das billiger kaufen?"));
    }

    private static final Set<String> GOODS = Wares.words();

    @Test
    void askingForGoodsIsTrading() {
        for (String text : List.of("Hast du Brot für mich?", "Kann ich bitte 4 Rahmen haben?", "Ich brauche Rahmen", "Ich will was einkaufen",
            "Zeig mal deine Ware", "Was verkaufst du so?", "Hast du was für mich?", "Brot bitte", "Brauchst du Holz?", "Ich hab dir Eisenbarren mitgebracht",
            "Wo gibt es hier Karten?", "Was hast du im Angebot?")) {
            assertEquals(Intent.HANDELN, Understanding.of(text, GOODS), text);
        }
        for (String text : List.of("13 Taler sind mir zu viel", "Kannst du mit dem Preis runtergehen?", "Geh mal mit dem Preis runter", "Gib mir die Rahmen für 2 Taler!")) {
            assertEquals(Intent.FEILSCHEN, Understanding.of(text, GOODS), text);
        }
        for (String text : List.of("Mein ganzes Haus ist aus Holz gebaut", "Gestern waren wir am Fluss", "Hast du den Fischer gesehen?",
            "Die Kartoffeln auf dem Feld sehen gut aus")) {
            assertFalse(Intent.HANDELN == Understanding.of(text, GOODS), text);
        }
        assertEquals(Intent.SCHENKEN, Understanding.of("Schenkst du mir einen Rahmen?", GOODS));
        assertEquals(Intent.SCHENKEN, Understanding.of("Gib mir 100 Taler", GOODS));
    }

    @Test
    void requestsNameTheFinishedProduct() {
        for (String text : List.of("Kannst du mir Eisentüren besorgen?", "Ich suche Licht", "Hast du Ziegeltreppen?",
            "Ich hätte gern eine Kürbislaterne", "Ein Kuchen bitte")) {
            assertEquals(Intent.HANDELN, Understanding.of(text, GOODS), text);
        }
        assertFalse(Understanding.of("Die Eisentüren vor dem Haus sind schön", GOODS) == Intent.HANDELN);
    }

    @Test
    void smallTalkHasItsOwnTopics() {
        assertEquals(Intent.WER, Understanding.of("Wer bist du eigentlich?"));
        assertEquals(Intent.ALTER, Understanding.of("Wie alt bist du?"));
        assertEquals(Intent.WOHNEN, Understanding.of("Wo wohnst du?"));
        assertEquals(Intent.GOLEM, Understanding.of("Was weißt du über den Golem?"));
        assertEquals(Intent.MONSTER, Understanding.of("Gestern hat mich ein Creeper gesprengt"));
        assertEquals(Intent.HUNGER, Understanding.of("Ich habe Hunger"));
        assertEquals(Intent.LACHEN, Understanding.of("Haha, der war gut"));
        assertEquals(Intent.LOB, Understanding.of("Du bist der beste Gerber der Welt"));
        assertEquals(Intent.LIEBE, Understanding.of("Bist du verheiratet?"));
        assertEquals(Intent.WEG, Understanding.of("Wo ist hier der Weihnachtsmarkt?"));
        assertEquals(Intent.NECKEN, Understanding.of("Beleidige mich!"));
        assertEquals(Intent.JA, Understanding.of("Ja!"));
        assertEquals(Intent.NEIN, Understanding.of("Nein, danke."));
        assertEquals(Intent.UNKLAR, Understanding.of("Ja, das Dach ist neu gedeckt"));
        assertEquals(Intent.FRAGE, Understanding.of("Kannst du fliegen"));
        assertEquals(Intent.HILFE, Understanding.of("Hast du eine Bitte?"));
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
