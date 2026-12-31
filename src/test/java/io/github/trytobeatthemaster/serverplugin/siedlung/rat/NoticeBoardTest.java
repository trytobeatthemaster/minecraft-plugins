package io.github.trytobeatthemaster.serverplugin.siedlung.rat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class NoticeBoardTest {

    @Test
    void longTextsGoOnAtTheNextWord() {
        String text = "Der Rat hat lange beraten und dann doch wieder für das Backhaus gestimmt. ".repeat(9).strip();
        List<String> pages = NoticeBoard.split(text, 190);
        assertTrue(pages.stream().allMatch(page -> page.length() <= 190 && !page.isBlank()));
        assertEquals(text, String.join(" ", pages));
        assertEquals(List.of("Kurz"), NoticeBoard.split("Kurz", 190));
        assertEquals(List.of(), NoticeBoard.split(" ", 190));
        assertEquals(380, NoticeBoard.split("x".repeat(380), 190).stream().mapToInt(String::length).sum());
    }
}
