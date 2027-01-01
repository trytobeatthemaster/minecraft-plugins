package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargains;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deeds;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PhrasebookTest {

    private static final Set<String> SLOTS = Set.of("spieler", "ich", "wer", "wen", "ort", "ware", "tat", "mit", "wunsch", "wann");
    /** Nur im Fenster zu lesen, alles andere muss in eine Sprechblase passen */
    private static final Set<String> WINDOW = Set.of("gruss", "befinden", "neues", "dich", "tun", "hilfe", "bitte", "botschaft",
        "frieden", "geschenk", "dank", "entschuldigung", "schenkt", "andenken", "wetter", "weihnachten", "bande", "witz",
        "beleidigt", "ratlos", "weg", "person", "weil", "marotte", "begleiten", "handel", "gehandelt",
        "schenken", "wohnen", "wer", "alter", "liebe", "golem", "monster", "hunger", "lob", "freundschaft", "lachen", "necken", "ja", "nein");
    private static final UUID BERTA = new UUID(0, 1);

    private final Phrasebook book = Phrasebook.load(new SplittableRandom(1));

    private List<Phrasebook.Phrase> all() {
        return book.topics().values().stream().flatMap(List::stream).toList();
    }

    @Test
    void theBookIsRichAndClean() {
        assertTrue(all().size() >= 200, "Zeilen: " + all().size());
        Set<String> texts = new HashSet<>();
        for (Phrasebook.Phrase phrase : all()) {
            String text = phrase.text();
            assertTrue(texts.add(phrase.topic() + phrase.tags() + text), "doppelt: " + text);
            for (String tag : phrase.tags()) {
                assertTrue(Tags.KNOWN.contains(tag.replace("!", "")), "unbekannte Marke " + tag + ": " + text);
            }
            assertTrue(SLOTS.containsAll(phrase.slots()), "unbekannter Platzhalter: " + text);
            assertFalse(text.matches(".*([§–—|<>]| - ).*"), "Zeichen: " + text);
            assertFalse(text.replaceAll("\\{\\w+}", "").matches(".*[{}].*"), "Klammer: " + text);
            assertTrue(text.length() <= Phrasebook.MAX_LENGTH, "zu lang: " + text);
            if (!WINDOW.contains(phrase.topic().split("\\.")[0])) {
                assertTrue(text.replaceAll("\\{\\w+}", "Berta").length() <= Words.BUBBLE, "zu lang für eine Blase: " + phrase.topic() + " " + text);
            }
        }
    }

    /** Zu jedem Anlass gibt es eine Zeile, die immer passt. Ausnahmen brauchen eine bestimmte Lage. */
    @Test
    void everyTopicHasAFallback() {
        Set<String> special = Set.of("ruf", "abweisend", "schenkt", "streich.oben", "streich.ball", "plausch.fach",
            "marotte", "wetter");
        Set<String> missing = book.topics().entrySet().stream().filter(entry -> !special.contains(entry.getKey()))
            .filter(entry -> entry.getValue().stream().noneMatch(phrase -> phrase.tags().isEmpty())).map(Map.Entry::getKey)
            .collect(Collectors.toSet());
        assertEquals(Set.of(), missing);
    }

    /** Alles, was der Code nachschlägt und aus einer Aufzählung zusammensetzt, steht auch im Buch. */
    @Test
    void enumsAreCovered() {
        for (Favor.Kind kind : Favor.Kind.values()) {
            assertTrue(book.has("bitte." + kind.id()), kind.id());
            assertTrue(book.has("bitte.offen." + kind.id()), kind.id());
        }
        for (Topic topic : Words.remarkable()) {
            assertTrue(book.has("klatsch." + Tags.tag(topic)), topic.name());
        }
        for (String deed : List.of("singen", "abendwache")) {
            assertTrue(book.has("vorschlag." + deed), deed);
        }
        for (Bargains.Occasion occasion : Bargains.Occasion.values()) {
            assertTrue(book.has(occasion.topic()), occasion.name());
        }
        Set<String> deeds = Deeds.ALL.stream().map(Deed::id).collect(Collectors.toSet());
        book.topics().keySet().stream().filter(topic -> topic.startsWith("tun.")).map(topic -> topic.substring(4))
            .filter(topic -> !Set.of("sonst", "begleiten").contains(topic)).forEach(topic -> assertTrue(deeds.contains(topic), topic));
    }

    /** Auf jedes Thema gibt es eine Antwort, und wer nicht weiterweiß, sagt lange nicht dasselbe. */
    @Test
    void freeTextGetsVariedAnswers() {
        Mind mind = new Mind(BERTA, "berta", "Berta", true, Traits.of(0, 0, 0, 0, 0));
        mind.observe("farmer", true, null);
        Replies replies = new Replies(new Words(book, id -> "Tom", speaker -> Set.of("mittag", "klar"), () -> 0), new SplittableRandom(2));
        for (Understanding.Intent intent : Understanding.Intent.values()) {
            assertFalse(replies.answer(mind, new UUID(9, 9), intent).equals("Hm."), intent.name());
        }
        for (Understanding.Intent intent : List.of(Understanding.Intent.UNKLAR, Understanding.Intent.FRAGE)) {
            Set<String> heard = new HashSet<>();
            for (int i = 0; i < 7; i++) {
                heard.add(replies.answer(mind, new UUID(9, 9), intent));
            }
            assertEquals(7, heard.size(), intent.name());
        }
    }

    /** Wer jemanden zum ersten Mal sieht, tut nicht so, als kenne er ihn. */
    @Test
    void newcomersAreGreetedAsNew() {
        Mind mind = new Mind(BERTA, "berta", "Berta", true, Traits.of(2, 0, 0, 0, 0));
        UUID tom = new UUID(9, 9);
        Words words = new Words(book, id -> "Tom", speaker -> Set.of(), () -> 0);
        Set<String> familiar = book.topics().get("ruf").stream().filter(phrase -> phrase.tags().contains("!neu"))
            .map(Phrasebook.Phrase::text).collect(Collectors.toSet());
        assertFalse(familiar.isEmpty());
        for (int i = 0; i < 200; i++) {
            String text = words.say("ruf", mind).to(tom).bubble().orElseThrow();
            assertFalse(familiar.contains(text), text);
        }
    }

    @Test
    void nobodyRepeatsThemselves() {
        Phrasebook.Situation calm = new Phrasebook.Situation(Set.of(), Map.of());
        String before = "";
        for (int i = 0; i < 50; i++) {
            String next = book.say("witz", BERTA, calm).orElseThrow();
            assertFalse(next.equals(before));
            before = next;
        }
    }

    /** Zwei Leute hintereinander sagen möglichst nicht dasselbe. */
    @Test
    void theVillageVaries() {
        Phrasebook small = new Phrasebook(Phrasebook.parse("""
            a | | Eins
            a | | Zwei
            a | | Drei
            """), new SplittableRandom(3));
        Set<String> heard = new HashSet<>();
        for (int i = 0; i < 3; i++) {
            heard.add(small.say("a", new UUID(0, i), new Phrasebook.Situation(Set.of(), Map.of())).orElseThrow());
        }
        assertEquals(3, heard.size());
    }

    @Test
    void tagsAndSlotsDecide() {
        Phrasebook small = new Phrasebook(Phrasebook.parse("""
            # Kommentar
            a | kind | Klein
            a | !kind | Hallo, {spieler}
            """), new SplittableRandom(1));
        assertEquals("Klein", small.say("a", BERTA, new Phrasebook.Situation(Set.of("kind"), Map.of())).orElseThrow());
        assertTrue(small.say("a", BERTA, new Phrasebook.Situation(Set.of(), new HashMap<>())).isEmpty());
        assertEquals("Hallo, T$m", small.say("a", BERTA, new Phrasebook.Situation(Set.of(), Map.of("spieler", "T$m"))).orElseThrow());
    }
}
