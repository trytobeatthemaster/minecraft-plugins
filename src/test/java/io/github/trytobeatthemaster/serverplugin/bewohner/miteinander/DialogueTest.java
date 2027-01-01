package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Talk;
import java.util.List;
import org.junit.jupiter.api.Test;

class DialogueTest {

    private final Dialogue dialogue = new Dialogue();

    @Test
    void lateAnswersExpire() {
        int first = dialogue.ponder();
        assertTrue(dialogue.isOn(first));
        int second = dialogue.ponder();
        assertFalse(dialogue.isOn(first), "neue Frage");
        dialogue.said("Schon gut.");
        assertFalse(dialogue.isOn(second), "inzwischen hat er etwas anderes gesagt");
    }

    @Test
    void keepsTheLastLinesWithoutTheQuestion() {
        assertEquals(List.of(), dialogue.before());
        for (int i = 0; i < 10; i++) {
            dialogue.said("Antwort " + i);
            dialogue.heard("Frage " + i);
        }
        assertEquals(Dialogue.LINES - 1, dialogue.before().size());
        assertEquals(new Talk.Line(false, "Antwort 9"), dialogue.before().getLast());
    }
}
