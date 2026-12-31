package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import io.github.trytobeatthemaster.serverplugin.bewohner.Voice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.BondReason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deeds;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Incident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Told;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Venture;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unterhaltungen und Antworten aus dem Gedächtnis. */
class BookVoiceTest {

    private static final Actor TOM = TestActors.named("Tom");
    private static final Point HERE = new Point(0, 64, 0);

    private final VillageClock clock = new VillageClock(1000);
    private final Chronicle chronicle = new Chronicle(clock, 1, List.of());
    private final Mind berta = mind(1, "Berta", "farmer");
    private final Mind otto = mind(2, "Otto", "fletcher");
    private final Mind gerda = mind(3, "Gerda", "cleric");
    private final Map<UUID, String> names = Map.of(berta.id(), "Berta", otto.id(), "Otto", gerda.id(), "Gerda", TOM.id(), "Tom");
    private final SplittableRandom random = new SplittableRandom(4);
    private final Words words = new Words(Phrasebook.load(random), names::get, mind -> Set.of("mittag", "klar"), clock::time);
    private final Replies replies = new Replies(words, random);
    private final BookVoice voice = new BookVoice(replies, random);

    private static Mind mind(int number, String name, String job) {
        Mind mind = new Mind(new UUID(0, number), name.toLowerCase(), name, number != 2, Traits.of(0, 0, 0, 0, 0));
        mind.observe(job, true, null);
        return mind;
    }

    private List<Voice.Spoken> talk(String deed, Venture venture, Mind... members) {
        Deed found = Deeds.find(deed).orElseThrow();
        List<Mind> all = List.of(members);
        List<Told> news = chronicle.together(found, all);
        return voice.exchange(new Voice.Round(found, all, news, venture));
    }

    @Test
    void newsComeUpAndGetAReaction() {
        chronicle.witnessed(Incident.by(TOM, Topic.RETTUNG, berta.id()), HERE, berta, List.of());
        List<Voice.Spoken> lines = talk("plaudern", null, berta, otto);
        String all = String.join(" ", lines.stream().map(Voice.Spoken::text).toList());
        assertTrue(all.contains("Tom"), all);
        assertTrue(lines.stream().anyMatch(line -> line.who().equals(otto.id())), all);
        assertTrue(replies.news(otto, TestActors.named("Eva").id()).contains("Tom"));
    }

    /** Alle Treffen, viele Male, in wechselnder Laune: immer Text, nie zu lang, nie ein leerer Platzhalter. */
    @Test
    void everyMeetingHasWords() {
        chronicle.bond(berta, TOM, 10, BondReason.HILFE);
        chronicle.bond(berta, TOM, 5, BondReason.ALLTAG);
        chronicle.together(Deeds.find("streit").orElseThrow(), List.of(berta, otto));
        for (Deed deed : Deeds.ALL.stream().filter(Deed::shared).toList()) {
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < 60; i++) {
                for (Need need : Need.values()) {
                    otto.needs().add(need, random.nextInt(-60, 60));
                }
                List<Voice.Spoken> lines = talk(deed.id(), null, berta, otto, gerda);
                assertFalse(lines.isEmpty(), deed.id());
                assertTrue(lines.size() <= 6);
                for (Voice.Spoken line : lines) {
                    assertTrue(line.text().length() <= Words.BUBBLE, line.text());
                    assertFalse(line.text().contains("{"), line.text());
                    seen.add(line.text());
                }
            }
            assertTrue(deed.id().equals("trauern") || seen.size() >= 4, deed.id() + " klingt immer gleich: " + seen);
        }
    }

    @Test
    void venturesAreAnnounced() {
        for (Mind mind : List.of(berta, otto, gerda)) {
            mind.needs().add(Need.SPASS, -60);
        }
        Venture venture = Venture.propose(List.of(berta, otto, gerda), clock.time(), 5000).orElseThrow();
        assertEquals("singen", venture.deed().id());
        List<Voice.Spoken> lines = talk("mittagsrunde", venture, berta, otto, gerda);
        assertEquals(venture.host(), lines.getFirst().who());
        assertTrue(lines.size() >= venture.yes().size());
        // Niemand verabredet sich doppelt
        assertTrue(Venture.propose(List.of(berta, otto, gerda), clock.time(), 5000).isEmpty());
    }

    /** Niemand nennt sich selbst beim Namen, und nur wer gehauen wurde, hat eine Beule. */
    @Test
    void everyoneSpeaksForThemselves() {
        chronicle.together(Deeds.find("versoehnen").orElseThrow(), List.of(berta, otto));
        chronicle.witnessed(Incident.by(TOM, Topic.SCHLAG, berta.id()), HERE, berta, List.of(gerda));
        chronicle.witnessed(Incident.by(TOM, Topic.RETTUNG, berta.id()), HERE, berta, List.of(gerda));
        chronicle.together(Deeds.find("plaudern").orElseThrow(), List.of(gerda, otto));
        chronicle.together(Deeds.find("plaudern").orElseThrow(), List.of(gerda, otto));
        for (Mind mind : List.of(berta, otto, gerda)) {
            for (Memory memory : mind.memories().all()) {
                for (String prefix : List.of("weil.", "klatsch.", "dich.")) {
                    for (int i = 0; i < 30; i++) {
                        String text = words.about(prefix, mind, memory).tag("gehoert", memory.hearsay() > 0).text().orElse("");
                        assertFalse(text.contains(mind.name()), text);
                        assertTrue(mind == berta || !text.matches(".*(Beule|mich gehauen|mich gerettet|Ohne dich).*"), mind.name() + ": " + text);
                    }
                }
            }
        }
        assertTrue(Tags.toward(berta, TOM.id(), clock.time()).contains("gekränkt"));
        assertFalse(Tags.toward(gerda, TOM.id(), clock.time()).contains("gekränkt"));
        assertTrue(words.gossip(berta, berta.memories().all().getFirst()).orElseThrow().contains("Otto"));
    }

    @Test
    void answersComeFromMemory() {
        chronicle.witnessed(Incident.by(TOM, Topic.HILFE, berta.id()), HERE, berta, List.of());
        List<String> hellos = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            hellos.add(replies.greeting(berta, TOM.id()));
        }
        assertTrue(hellos.stream().anyMatch(text -> text.length() > 40), hellos.toString());
        assertFalse(replies.wellbeing(berta, TOM.id()).contains("{"));
        assertFalse(replies.doing(berta, TOM.id(), null).isBlank());
        for (Deed deed : Deeds.ALL) {
            String text = replies.doing(berta, TOM.id(), deed);
            assertFalse(text.equals("Hm.") || text.contains("{"), deed.id());
        }
        assertFalse(replies.opinion(berta, otto.id()).equals("Hm."));
    }

    /** Wen man schon getroffen hat, hält niemand für neu. */
    @Test
    void onlyStrangersAreNew() {
        assertTrue(Tags.toward(berta, TOM.id(), clock.time()).containsAll(Set.of("neu", "fremd")));
        chronicle.greeted(berta, TOM);
        assertFalse(Tags.toward(berta, TOM.id(), clock.time()).contains("neu"));
    }

    /** Jede Lage hat eine Antwort im Fenster. */
    @Test
    void nobodyIsLeftSpeechless() {
        for (String topic : List.of("gruss", "befinden", "neues.nichts", "tun", "hilfe.nein", "hilfe.später", "hilfe.voll",
            "hilfe.kreativ", "hilfe.kühl", "bitte.ja", "bitte.nein", "bitte.zurueck", "bitte.dank", "bitte.lohnstill", "geschenk",
            "geschenk.passend", "geschenk.schon", "geschenk.nein", "dank", "entschuldigung.ja", "entschuldigung.wofür", "wetter",
            "weihnachten", "bande", "witz", "beleidigt", "ratlos", "weg.unbekannt", "marotte", "andenken", "begleiten.ja", "begleiten.los",
            "begleiten.nein", "begleiten.spät", "begleiten.hier", "beschäftigt", "abschied", "schlaf", "kundschaft")) {
            assertFalse(replies.plain(topic, gerda, TOM.id()).equals("Hm."), topic);
        }
    }

    @Test
    void bubblesKeepWholeSentences() {
        assertEquals("Kurz.", Replies.bubble("Kurz."));
        assertEquals("Eins zwei drei vier fünf. Sechs sieben acht neun.",
            Replies.bubble("Eins zwei drei vier fünf. Sechs sieben acht neun. Zehn elf zwölf dreizehn vierzehn."));
    }
}
