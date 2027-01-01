package io.github.trytobeatthemaster.serverplugin.pokern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.pokern.Sayings.Occasion;
import io.github.trytobeatthemaster.serverplugin.pokern.Sayings.Saying;
import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Nature;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Prüft die mitgelieferte sprueche.csv und die Auswahl daraus. */
class SayingsTest {

    /** Das sagen nur bestimmte, bei allen anderen Anlässen hat jeder etwas zu sagen */
    private static final Set<Occasion> SPECIAL = EnumSet.of(Occasion.FALSCH);

    private final Sayings sayings = Sayings.load();

    @Test
    void linesAreShortAndSayNothingAboutTheStake() {
        assertTrue(sayings.all().size() >= 80);
        for (Saying saying : sayings.all()) {
            assertFalse(saying.text().isEmpty(), saying.id());
            assertTrue(saying.text().length() <= Sayings.MAX_LENGTH, saying.id());
            assertFalse(saying.text().matches(".*(Keks|Kohle|Knopf|Knöpf|Taler|Smaragd).*"), saying.id() + " verrät den Einsatz");
        }
    }

    @Test
    void everyoneHasSomethingToSay() {
        for (Nature nature : Nature.values()) {
            for (Occasion occasion : EnumSet.complementOf(EnumSet.copyOf(SPECIAL))) {
                Optional<Saying> saying = sayings.pick(nature, occasion, new Random(1));
                assertTrue(saying.isPresent(), nature + " " + occasion);
                if (occasion == Occasion.BESUCH || occasion == Occasion.ERWISCHT) {
                    assertTrue(sayings.answer(saying.get(), nature, new Random(1)).isPresent(), saying.get().id() + " ohne Antwort");
                }
            }
        }
        assertTrue(sayings.pick(Nature.AHNUNGSLOSER, Occasion.FALSCH, new Random(1)).isPresent());
    }

    @Test
    void answersBelongToALine() {
        for (Saying saying : sayings.all()) {
            if (!saying.answerTo().isEmpty()) {
                Saying before = sayings.all().stream().filter(other -> other.id().equals(saying.answerTo())).findFirst().orElseThrow();
                assertEquals(before.occasion(), saying.occasion(), saying.id());
            }
        }
    }

    @Test
    void doesNotRepeatItselfAtOnce() {
        Random random = new Random(2);
        Saying first = sayings.pick(Nature.BLUFFER, Occasion.ERHOEHEN, random).orElseThrow();
        for (int i = 0; i < 20; i++) {
            Saying next = sayings.pick(Nature.BLUFFER, Occasion.ERHOEHEN, random).orElseThrow();
            assertNotEquals(first, next);
            first = next;
        }
    }

    @Test
    void refusesBrokenLines() {
        assertThrows(IllegalArgumentException.class, () -> Sayings.parse(List.of("a;ALLE;BEGINN;;Eins", "a;ALLE;BEGINN;;Zwei")));
        assertThrows(IllegalArgumentException.class, () -> Sayings.parse(List.of("a;NIEMAND;BEGINN;;Eins")));
        assertThrows(IllegalArgumentException.class, () -> Sayings.parse(List.of("a;ALLE;BEGINN;Eins")));
    }
}
