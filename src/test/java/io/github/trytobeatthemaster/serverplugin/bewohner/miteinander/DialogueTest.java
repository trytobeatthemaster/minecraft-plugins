package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Talk;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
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

    @Test
    void onlyTheDisplayIsShortened() {
        String longText = "Schnee ".repeat(18);
        dialogue.heard(longText);
        dialogue.said(longText);
        assertTrue(dialogue.visible().getFirst().text().endsWith("…"));
        assertEquals(longText, dialogue.visible().getLast().text());
        dialogue.heard(TalkWindow.QUESTIONS.getFirst().label());
        assertEquals("Wie geht es dir?", dialogue.visible().getLast().text());
        assertEquals(List.of(new Talk.Line(true, longText), new Talk.Line(false, longText)), dialogue.before());
    }

    @Test
    void onlyCurrentAndVisibleButtonsCount() {
        TalkWindow.Choice sale = new TalkWindow.Choice("handel:kauf.bread.16.7", "16 Brote für 7 Taler", NamedTextColor.GREEN);
        List<TalkWindow.Choice> actions = List.of(sale, sale, sale, sale, sale);
        List<TalkWindow.Choice> front = TalkWindow.buttons(actions, false, false);
        assertEquals(6, front.size());
        assertEquals("sagen", front.getFirst().id());
        assertEquals("plaudern", front.get(1).id());
        assertTrue(TalkWindow.buttons(actions, false, true).containsAll(TalkWindow.QUESTIONS));
        assertEquals(1, TalkWindow.buttons(actions, true, false).size());
        TalkWindow.Page page = new TalkWindow.Page(42, 100, front);
        assertNull(page.clicked(41f, sale.id(), 108));
        assertNull(page.clicked(42f, "witz", 108));
        assertNull(page.clicked(42f, "handel:kauf.bread.16.1", 108));
        assertNull(page.clicked(42f, sale.id(), 107));
        assertEquals(sale, page.clicked(42f, sale.id(), 108));
    }

    @Test
    void historyIsPrivateAndExpires() {
        History history = new History();
        UUID tom = new UUID(0, 1);
        UUID sam = new UUID(0, 2);
        UUID berta = new UUID(0, 3);
        history.get(tom, berta, 7).said("Hallo!");
        assertTrue(history.get(sam, berta, 7).visible().isEmpty());
        assertTrue(history.get(tom, sam, 7).visible().isEmpty());
        history.get(tom, berta, 7).heard("Wie geht es dir?");
        assertEquals(List.of(new Talk.Line(false, "Hallo!")), history.get(tom, berta, 7).before());
        history.get(sam, berta, 7).said("Schnee!");
        history.forget(tom);
        assertTrue(history.get(tom, berta, 7).visible().isEmpty());
        assertEquals(1, history.get(sam, berta, 7).visible().size());
        assertTrue(history.get(sam, berta, 8).visible().isEmpty());
        history.get(tom, berta, 8).said("Hallo!");
        for (int i = 0; i < History.LIMIT; i++) {
            history.get(tom, new UUID(1, i), 8).said("Hallo!");
        }
        assertTrue(history.get(tom, berta, 8).visible().isEmpty());
        history.clear();
        assertTrue(history.get(tom, new UUID(1, 1), 8).visible().isEmpty());
    }
}
