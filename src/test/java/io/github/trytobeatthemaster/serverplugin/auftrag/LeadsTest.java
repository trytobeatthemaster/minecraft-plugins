package io.github.trytobeatthemaster.serverplugin.auftrag;

import static org.junit.jupiter.api.Assertions.*;

import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Leads;
import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Outlook;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Masks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class LeadsTest implements Leads.Game, Leads.Model {
    private static final String ORDER = """
        {"stand":"auftrag","satz":"Los geht es.","rollen":[
        {"name":"wache","kandidaten":["ida"],"noetig":true,"schritte":["melde da","warte | höchstens 90"]}],
        "nachfragen":["da"]}""";
    private static final String DONE = """
        {"stand":"fertig","satz":"Alle sind zurück.","rollen":[],"nachfragen":[]}""";

    private final UUID player = UUID.randomUUID();
    private final Puppet ida = new Puppet("ida");
    private final List<String> messages = new ArrayList<>();
    private final List<String> log = new ArrayList<>();
    private final List<String> questions = new ArrayList<>();
    private final List<CompletableFuture<Leads.Answer>> answers = new ArrayList<>();
    private long now;
    private String problem;
    private boolean deserted;
    private final Leads leads = new Leads(this, this, () -> now, log::add);

    @Override
    public Masks masks(UUID who) {
        Masks masks = new Masks();
        masks.visitor(who, "Alex_99");
        return masks;
    }

    @Override
    public Outlook look(UUID who, Masks masks) {
        return Outlook.capture(ida.sheet().spot(), now == 0 ? "Tag" : "Nacht", false,
            deserted ? List.of() : List.of(ida.sheet()), Map.of(), masks);
    }

    @Override
    public Performer find(String id) {
        return id.equals("ida") ? ida : null;
    }

    @Override
    public boolean item(String name) {
        return name.equals("lantern");
    }

    @Override
    public void tell(UUID who, String sentence) {
        messages.add(sentence);
    }

    @Override
    public String problem() {
        return problem;
    }

    @Override
    public CompletableFuture<Leads.Answer> ask(String question) {
        questions.add(question);
        answers.add(new CompletableFuture<>());
        return answers.getLast();
    }

    private void reply(String answer) {
        answers.getLast().complete(new Leads.Answer(answer, null, 0.02));
        leads.tick();
    }

    private void start() {
        leads.start(player, "Such mit xAlexx den Schlitten bei 100,64,-456.");
        reply(ORDER);
        ida.run(1, null);
    }

    @Test
    void aMarkStartsRoundTwoWhileTheGuardStays() {
        start();
        Assignment first = ida.agenda.current();
        assertTrue(first.probe());
        assertEquals(Rank.EVENT, first.rank());
        assertEquals(Map.of("wache", "ida"), leads.runs().getFirst().rounds().getFirst().roles());
        now = 9999;
        leads.tick();
        assertEquals(1, questions.size());
        now++;
        leads.tick();
        leads.tick();
        assertEquals(2, questions.size());
        String second = questions.getLast();
        assertTrue(second.contains("Nacht") && second.contains("Schlitten") && second.contains("ida (wache) meldet da"), second);
        assertFalse(second.contains("Alex") || second.contains("456") || second.contains(player.toString()));
        assertSame(first, ida.agenda.current());
        reply(DONE);
        assertNull(ida.agenda.current());
        assertEquals(0, ida.running);
        assertTrue(leads.ids().isEmpty());
        assertEquals("fertig", leads.runs().getFirst().status());
        assertEquals(2, leads.runs().getFirst().rounds().size());
        assertEquals(List.of("Los geht es.", "Alle sind zurück."), messages);
        assertEquals(2, log.size());
        assertFalse(log.toString().contains("Schlitten"));
    }

    @Test
    void decisionSurvivesManyReportsAndAConnectionFailureStopsTheGroup() {
        leads.start(player, "Wache");
        reply(ORDER.replace("\"warte |", "\"melde weiter\",".repeat(16) + "\"warte |"));
        ida.run(1, null);
        now = 10000;
        leads.tick();
        assertTrue(questions.getLast().contains("ida (wache) meldet da"));
        answers.getLast().completeExceptionally(new IllegalStateException());
        leads.tick();
        assertTrue(leads.ids().isEmpty());
        assertNull(ida.agenda.current());
        assertEquals(2, questions.size());
        assertEquals(2, log.size());
    }

    @Test
    void notationGetsOneCorrectionInTheSameRound() {
        leads.start(player, "Wache");
        reply(ORDER.replace("warte", "schlafe"));
        assertTrue(questions.getLast().contains("Schritt 2 (\"schlafe | höchstens 90\")"));
        reply(ORDER);
        assertNotNull(ida.agenda.current());
        assertEquals(1, leads.runs().getFirst().rounds().size());
        assertEquals(1, log.size());
        assertTrue(log.getFirst().contains("0.04"));
    }

    @Test
    void aFailedCastDoesNotTakeAwayTheGuard() {
        start();
        Assignment original = ida.agenda.current();
        now = 10000;
        leads.tick();
        reply(ORDER.replace("}],", "},{\"name\":\"bote\",\"kandidaten\":[\"ida\"],\"noetig\":true,\"schritte\":[\"warte\"]}],"));
        assertTrue(questions.getLast().contains("Niemand übernimmt die Rolle bote. ida hat schon eine Rolle."), questions.getLast());
        assertSame(original, ida.agenda.current());
        reply(ORDER.replace("wache", "suche"));
        assertEquals("suche", ida.agenda.current().role());
        assertEquals(2, log.size());
        assertEquals(3, questions.size());
    }

    @Test
    void twoBadRepliesEndIt() {
        leads.start(player, "Wache");
        reply("{");
        reply(ORDER.replace("warte", "angriff spieler"));
        assertEquals(2, questions.size());
        assertEquals("verworfen", leads.runs().getFirst().status());
        assertNull(ida.agenda.current());
        assertTrue(leads.ids().isEmpty());
    }

    @Test
    void lossOfARequiredGuardStartsAnotherRound() {
        leads.start(player, "Wache");
        reply(ORDER.replace("[\"da\"]", "[]"));
        ida.agenda.close(Reason.LOST);
        now = 10000;
        leads.tick();
        assertTrue(questions.getLast().contains("fällt aus, niemand springt ein"));
        reply(DONE.replace("fertig", "aufgeben"));
        assertEquals("aufgeben", leads.runs().getFirst().status());
    }

    @Test
    void theEndOfTheGroupAlsoCountsAndFiveRoundsAreEnough() {
        leads.start(player, "Wache");
        for (int i = 0; i < 5; i++) {
            reply(ORDER.replace("[\"da\"]", "[]").replace("90", "1"));
            ida.run(2, null);
            now += 10000;
            leads.tick();
        }
        assertEquals(5, questions.size());
        assertEquals("Rundengrenze", leads.runs().getFirst().status());
        assertTrue(leads.ids().isEmpty());
    }

    @Test
    void expiredOrCancelledWhileWaitingReleasesEveryoneAndIgnoresLateOrders() {
        for (int i = 0; i < 4; i++) {
            start();
            now += 10000;
            leads.tick();
            assertNotNull(ida.agenda.current());
            switch (i) {
                case 0 -> leads.cancel(null);
                case 1 -> leads.quit(player);
                case 2 -> assertTrue(leads.cancel(leads.ids().getFirst()));
                case 3 -> {
                    now += 1190000;
                    leads.tick();
                }
            }
            assertNull(ida.agenda.current());
            assertEquals(0, ida.running);
            reply(ORDER);
            assertNull(ida.agenda.current());
            assertTrue(leads.ids().isEmpty());
        }
        assertEquals(5, messages.size());
        assertEquals(8, log.size());
        assertEquals(4, leads.runs().size());
    }

    @Test
    void asksNobodyWhenNobodyIsAround() {
        deserted = true;
        assertThrows(IllegalArgumentException.class, () -> leads.start(player, "Wache"));
        assertTrue(questions.isEmpty() && leads.runs().isEmpty());
        deserted = false;
        start();
        ida.agenda.close(Reason.LOST);
        deserted = true;
        now = 10000;
        leads.tick();
        assertEquals(1, questions.size());
        assertEquals("angehalten", leads.runs().getFirst().status());
        assertTrue(leads.ids().isEmpty());
    }

    @Test
    void checksBeforeAskingAndKeepsOnlyFiveFinishedRuns() {
        problem = "Heute nicht.";
        assertThrows(IllegalArgumentException.class, () -> leads.start(player, "Wache"));
        problem = null;
        assertThrows(IllegalArgumentException.class, () -> leads.start(player, "a".repeat(301)));
        assertThrows(IllegalArgumentException.class, () -> leads.start(player, " "));
        assertTrue(questions.isEmpty());
        leads.start(player, "a".repeat(300));
        assertThrows(IllegalArgumentException.class, () -> leads.start(player, "B"));
        leads.start(UUID.randomUUID(), "B");
        assertThrows(IllegalArgumentException.class, () -> leads.start(UUID.randomUUID(), "C"));
        assertEquals(2, questions.size());
        leads.cancel(null);
        for (int i = 0; i < 6; i++) {
            leads.start(player, "Wache");
            reply(DONE);
        }
        assertEquals(5, leads.runs().size());
        assertEquals("l8", leads.runs().getFirst().id());
    }
}
