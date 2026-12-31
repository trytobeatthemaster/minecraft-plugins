package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Prüft die mitgelieferte sprueche.csv und die Auswahl daraus. */
class LinesTest {

    /** Ab so vielen Sprüchen ist die Datei keine Sammlung von Platzhaltern mehr */
    private static final int COMPLETE = 40;

    private final List<Saying> all = Sayings.load().all();
    private final Map<String, Saying> byId = all.stream().collect(Collectors.toMap(Saying::id, Function.identity()));

    @Test
    void answersFitTheLineBefore() {
        assertFalse(all.isEmpty());
        for (Saying saying : all) {
            if (saying.answerTo().isEmpty()) {
                continue;
            }
            Saying before = byId.get(saying.answerTo());
            assertNotNull(before, saying.id() + " antwortet auf etwas, das es nicht gibt");
            assertEquals(Occasion.ZU_ZWEIT, saying.occasion(), saying.id());
            assertEquals(Occasion.ZU_ZWEIT, before.occasion(), saying.id());
            assertNotEquals(before.figure(), saying.figure(), saying.id() + " antwortet sich selbst");
            int length = 2;
            for (Saying one = before; !one.answerTo().isEmpty(); one = byId.get(one.answerTo())) {
                assertTrue(++length <= 4, saying.id() + " steht in einer zu langen Kette");
                assertEquals(saying.figure() + before.figure(), one.figure() + byId.get(one.answerTo()).figure(),
                    saying.id() + ": Nur zwei reden im Wechsel");
            }
        }
    }

    @Test
    void openingsHaveAnswers() {
        for (Saying saying : all) {
            if (saying.occasion() == Occasion.ZU_ZWEIT && saying.answerTo().isEmpty()) {
                assertTrue(all.stream().anyMatch(answer -> answer.answerTo().equals(saying.id())), saying.id() + " hat keine Antwort");
            }
        }
    }

    @Test
    void everyFigureHasSomethingToSay() {
        if (all.size() < COMPLETE) {
            return;
        }
        for (int figure = 1; figure <= Saying.FIGURES; figure++) {
            for (Occasion occasion : List.of(Occasion.ALLEIN, Occasion.SPIELER, Occasion.REGEN, Occasion.NACHT)) {
                assertTrue(new Sayings(all).single(figure, occasion, new Random(1)).isPresent(), "Figur " + figure + " " + occasion);
            }
        }
    }

    @Test
    void rejectsBrokenLines() {
        for (String line : List.of("a;1;ALLEIN;Text", "A;1;ALLEIN;;Text", "a;5;ALLEIN;;Text", "a;1;IMMER;;Text", "a;1;ALLEIN;;",
            "a;1;ALLEIN;;" + "x".repeat(91))) {
            assertThrows(IllegalArgumentException.class, () -> Sayings.parse(List.of(line)), line);
        }
        assertThrows(IllegalArgumentException.class, () -> Sayings.parse(List.of("a;1;ALLEIN;;x", "a;2;ALLEIN;;y")));
        assertEquals("Ja; nein", Sayings.parse(List.of("Kennung;Figur;Anlass;Antwort auf;Text", "", "# x", "a;1;ALLEIN;;Ja; nein"))
            .getFirst().text());
    }

    @Test
    void picksDialoguesAndAvoidsRepeats() {
        Sayings sayings = new Sayings(Sayings.parse(List.of("a;1;ZU_ZWEIT;;A", "b;2;ZU_ZWEIT;a;B", "c;1;ZU_ZWEIT;b;C",
            "x;3;ALLEIN;;X", "y;3;ALLEIN;;Y")));
        Random random = new Random(3);
        assertEquals(List.of("a", "b", "c"), sayings.dialogue(1, 2, random).stream().map(Saying::id).toList());
        assertTrue(sayings.dialogue(2, 1, random).isEmpty());
        assertTrue(sayings.dialogue(1, 1, random).isEmpty());
        String last = "";
        for (int i = 0; i < 20; i++) {
            String id = sayings.single(3, Occasion.ALLEIN, random).orElseThrow().id();
            assertNotEquals(last, id);
            last = id;
        }
    }
}
