package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Prüft die mitgelieferte sprueche.csv und die Auswahl daraus. */
class LinesTest {

    /** So viele Sprüche sind es mindestens, sonst fehlt beim Einlesen etwas */
    private static final int COMPLETE = 140;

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
            assertTrue(saying.occasion().needsTwo(), saying.id());
            assertEquals(before.occasion(), saying.occasion(), saying.id());
            assertNotEquals(before.figure(), saying.figure(), saying.id() + " antwortet sich selbst");
            int length = 2;
            for (Saying one = before; !one.answerTo().isEmpty(); one = byId.get(one.answerTo())) {
                assertTrue(++length <= 5, saying.id() + " steht in einer zu langen Kette");
                assertEquals(saying.figure() + before.figure(), one.figure() + byId.get(one.answerTo()).figure(),
                    saying.id() + ": Nur zwei reden im Wechsel");
            }
        }
    }

    @Test
    void openingsHaveAnswers() {
        for (Saying saying : all) {
            if (saying.occasion().needsTwo() && saying.answerTo().isEmpty()) {
                assertTrue(all.stream().anyMatch(answer -> answer.answerTo().equals(saying.id())), saying.id() + " hat keine Antwort");
            }
        }
    }

    @Test
    void everyFigureHasSomethingToSay() {
        assertTrue(all.size() >= COMPLETE);
        for (int figure = 1; figure <= Saying.FIGURES; figure++) {
            for (Occasion occasion : List.of(Occasion.ALLEIN, Occasion.SPIELER, Occasion.REGEN, Occasion.NACHT)) {
                assertTrue(new Sayings(all).single(figure, occasion, new Random(1)).isPresent(), "Figur " + figure + " " + occasion);
            }
        }
    }

    /** Zwei Nachbarn treffen sich oft, da braucht es Auswahl. */
    @Test
    void everyPairHasItsShortDialogues() {
        Set<Saying> heard = new HashSet<>();
        for (int one = 1; one <= Saying.FIGURES; one++) {
            for (int two = one + 1; two <= Saying.FIGURES; two++) {
                Sayings sayings = new Sayings(all);
                Set<String> openings = new HashSet<>();
                while (sayings.hasDialogue(one, two)) {
                    List<Saying> chain = sayings.dialogue(one, two, new Random(openings.size()));
                    int ticks = chain.stream().mapToInt(Saying::ticks).sum();
                    assertTrue(ticks <= Script.MAX_TALK, chain.getFirst().id() + " dauert " + ticks);
                    assertTrue(openings.add(chain.getFirst().id()));
                    heard.addAll(chain);
                    chain.forEach(sayings::said);
                }
                assertTrue(openings.size() >= 2, one + " und " + two + ": " + openings);
                assertTrue(sayings.dialogue(one, two, new Random(1)).isEmpty());
            }
        }
        assertEquals(all.stream().filter(line -> line.occasion().needsTwo()).collect(Collectors.toSet()), heard);
    }

    /** Wer neben wem steht, ist Zufall, und Bewohner haben eigene Namen. */
    @Test
    void nobodyIsCalledByName() {
        for (Saying saying : all) {
            assertFalse(saying.text().matches(".*\\b(Gerold|Rosel|Hinnerk|Albrecht|Herr|Frau) ?\\b.*"), saying.id());
        }
    }

    @Test
    void figuresFitTheJob() {
        assertEquals(List.of(1), Figures.fitting("toolsmith"));
        assertEquals(List.of(3), Figures.fitting("fisherman"));
        List<Integer> village = new ArrayList<>();
        for (String job : List.of("mason", "farmer", "farmer", "shepherd", "none")) {
            village.add(Figures.choose(Figures.fitting(job), village));
        }
        assertEquals(List.of(1, 2, 3, 4, 1), village);
    }

    @Test
    void remembersAcrossRestarts() {
        Sayings before = new Sayings(all);
        all.forEach(before::said);
        assertEquals(all.size() / 2, before.recent().split(",").length);
        Sayings after = new Sayings(all);
        after.restore(before.recent() + ",gibtsnicht");
        assertEquals(before.recent(), after.recent());
        after.restore("");
        assertEquals(before.recent(), after.recent());
    }

    @Test
    void rejectsBrokenLines() {
        for (String line : List.of("a;1;ALLEIN;Text", "A;1;ALLEIN;;Text", "a;5;ALLEIN;;Text", "a;1;IMMER;;Text", "a;1;ALLEIN;;",
            "a;1;ALLEIN;;" + "x".repeat(Saying.MAX_LENGTH + 1))) {
            assertThrows(IllegalArgumentException.class, () -> Sayings.parse(List.of(line), Map.of()), line);
        }
        assertThrows(IllegalArgumentException.class, () -> Sayings.parse(List.of("a;1;ALLEIN;;x", "a;2;ALLEIN;;y"), Map.of()));
        assertEquals("Ja; nein", Sayings.parse(List.of("Kennung;Figur;Anlass;Antwort auf;Text", "", "# x", "a;1;ALLEIN;;Ja; nein"), Map.of())
            .getFirst().text());
    }

    @Test
    void picksDialoguesAndAvoidsRepeats() {
        Sayings sayings = new Sayings(Sayings.parse(List.of("a;1;ZU_ZWEIT;;A", "b;2;ZU_ZWEIT;a;B", "c;1;ZU_ZWEIT;b;C",
            "x;3;ALLEIN;;X", "y;3;ALLEIN;;Y"), Map.of()));
        Random random = new Random(3);
        assertEquals(List.of("a", "b", "c"), sayings.dialogue(1, 2, random).stream().map(Saying::id).toList());
        // Wer eröffnet, ist egal. Ungehörtes gilt nicht als gesagt
        assertEquals(List.of("a", "b", "c"), sayings.dialogue(2, 1, random).stream().map(Saying::id).toList());
        assertTrue(sayings.dialogue(1, 3, random).isEmpty());
        assertTrue(sayings.dialogue(1, 1, random).isEmpty());
        String last = "";
        for (int i = 0; i < 20; i++) {
            Saying next = sayings.single(3, Occasion.ALLEIN, random).orElseThrow();
            sayings.said(next);
            String id = next.id();
            assertNotEquals(last, id);
            last = id;
        }
    }
}
