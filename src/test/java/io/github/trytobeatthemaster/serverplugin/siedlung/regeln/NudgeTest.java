package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class NudgeTest {

    /** Schickt vorbereitete Anstöße und merkt sich die Antworten. */
    private static final class Script implements Nudges {
        private final List<Nudge> next = new ArrayList<>();
        private final Map<Nudge, Verdict> verdicts = new LinkedHashMap<>();
        private final List<Question> questions = new ArrayList<>();

        @Override
        public void asked(Question question) {
            questions.add(question);
        }

        @Override
        public List<Nudge> arrived() {
            List<Nudge> now = List.copyOf(next);
            next.clear();
            return now;
        }

        @Override
        public void judged(Nudge nudge, Verdict verdict) {
            verdicts.put(nudge, verdict);
        }

        Verdict send(World world, Nudge nudge) {
            next.add(nudge);
            world.step(this);
            return verdicts.get(nudge);
        }
    }

    private static final Source LEADS = Source.SPIELLEITUNG;

    private final World world = new World(3, Player.ABWESEND);
    private final Script script = new Script();
    private final Settlement place = world.realm.state().places().getFirst();

    @Test
    void refusesAllNonsense() {
        SettlementSimulation.Run run = SettlementSimulation.run(5, SettlementSimulation.SETTINGS.getLast(), 200);
        assertEquals(List.of(), run.master().swallowed);
        assertTrue(run.master().judged.values().stream().mapToInt(count -> count[1]).sum() > 500);
    }

    @Test
    void nonsenseLeavesEveryResultUntouched() {
        SettlementSimulation.Setting absent = SettlementSimulation.SETTINGS.getFirst();
        SettlementSimulation.Setting nonsense = SettlementSimulation.SETTINGS.getLast();
        assertEquals(StateTest.chronicle(SettlementSimulation.run(2, absent, 150).world()),
            StateTest.chronicle(SettlementSimulation.run(2, nonsense, 150).world()));
    }

    @Test
    void ordersAWorkThatIsThenBuilt() {
        for (int day = 0; day < 24; day++) {
            world.step(Nudges.NONE);
        }
        String wanted = "bank";
        Verdict verdict = script.send(world, new Nudge.Order(place.id(), LEADS, "Hier soll man sitzen können", wanted));
        assertTrue(verdict.accepted(), verdict.reason());
        Verdict again = script.send(world, new Nudge.Order(place.id(), LEADS, "Noch eine", "haus"));
        assertFalse(again.accepted());
        for (int day = 0; day < 30; day++) {
            world.step(Nudges.NONE);
        }
        assertTrue(place.buildings().stream().anyMatch(building -> building.work().equals(wanted)));
    }

    /** Anstöße ändern, was gebaut wird, nie wie oft: Der Rat tagt mit Anordnung am selben Tag wie ohne. */
    @Test
    void anOrderWaitsForTheCouncil() {
        World twin = new World(3, Player.ABWESEND);
        Settlement same = twin.realm.state().places().getFirst();
        while (place.project() != null || !place.agenda.isEmpty() || world.day <= place.lastFinished || place.history.isEmpty()) {
            world.step(Nudges.NONE);
            twin.step(Nudges.NONE);
        }
        assertTrue(script.send(world, new Nudge.Order(place.id(), LEADS, "Hier soll man sitzen können", "bank")).accepted());
        twin.step(Nudges.NONE);
        while (place.agenda.isEmpty()) {
            assertTrue(same.agenda.isEmpty(), "Dorftag " + world.day);
            world.step(Nudges.NONE);
            twin.step(Nudges.NONE);
        }
        assertFalse(same.agenda.isEmpty());
        assertEquals(List.of("bank"), place.agenda.stream().map(Motion::work).toList());
    }

    @Test
    void namesAnAlternativeForWhatIsImpossible() {
        Verdict tooEarly = script.send(world, new Nudge.Order(place.id(), LEADS, "Eine Mühle wäre schön", "muehle"));
        assertFalse(tooEarly.accepted());
        assertFalse(tooEarly.reason().isBlank());
        assertTrue(world.realm.catalog().find(tooEarly.instead()).isPresent(), tooEarly.instead());
    }

    @Test
    void onlyTheMasterMayOrder() {
        assertFalse(script.send(world, new Nudge.Order(place.id(), Source.MODELL, "Weil es schön ist", "haus")).accepted());
        assertFalse(script.send(world, new Nudge.Order(place.id(), LEADS, "", "haus")).accepted());
    }

    private Annals.Entry told() {
        while (place.annals().all().isEmpty()) {
            world.step(script);
        }
        return place.annals().all().getLast();
    }

    private Nudge.Word word(Annals.Entry entry, String wording) {
        return new Nudge.Word(place.id(), Source.MODELL, "", "chronik:" + entry.id(), wording);
    }

    @Test
    void betterWordsMayNotInventFacts() {
        Annals.Entry entry = told();
        for (String lie : List.of("Es kamen 40 Leute.", "Es kamen vierzig Räuber und Olaf Scholz.", "Tom ist ein Dieb.",
            "tom ist hier.", "Graf Dracula hat alle Bewohner gefressen und zwölf Drachen freigelassen.",
            "Besucht heute noch www.boese-seite.com und discord.gg.", "Mehr auf Discord.")) {
            assertFalse(script.send(world, word(entry, entry.text() + " " + lie)).accepted(), lie);
        }
        assertFalse(script.send(world, word(entry, "Es war ein guter Tag.")).accepted(), "Wer es war, darf nicht wegfallen");
        String better = entry.text() + " Abends redeten alle davon, bei Kerzenlicht. Die Lage ist ernst, sagt der Schneemann.";
        Verdict verdict = script.send(world, word(entry, better));
        assertTrue(verdict.accepted(), verdict.reason());
        assertTrue(place.annals().all().stream().anyMatch(known -> known.id() == entry.id() && known.text().equals(better)));
        assertFalse(script.send(world, word(entry, better)).accepted(), "Jeder Satz nur einmal");
    }

    @Test
    void wordsAreLimitedPerDay() {
        while (place.annals().all().size() < 5) {
            world.step(script);
        }
        List<Nudge> all = new ArrayList<>();
        place.annals().all().forEach(entry -> all.add(word(entry, entry.text() + " So war es.")));
        script.next.addAll(all);
        world.step(script);
        assertEquals(3, all.stream().filter(nudge -> script.verdicts.get(nudge).accepted()).count());
    }

    @Test
    void namesGivenByPlayersStay() {
        Building house = place.buildings().getFirst();
        String text = "bau:" + house.number();
        house.name = "„Zum warmen Socken“";
        assertFalse(script.send(world, new Nudge.Word(place.id(), Source.MODELL, "", text, "Zur letzten Laterne")).accepted());
        house.name = "";
        assertFalse(script.send(world, new Nudge.Word(place.id(), Source.MODELL, "", text, "Zum Plumpsklo")).accepted());
        assertTrue(script.send(world, new Nudge.Word(place.id(), Source.MODELL, "", text, "Zur letzten Laterne")).accepted());
        assertEquals("„Zur letzten Laterne“", house.name());
        assertFalse(script.send(world, new Nudge.Word(place.id(), Source.MODELL, "", text, "Zum hohen Ofen")).accepted());
    }

    /** Was schon aushängt, wird noch abgestimmt, und gezogene Pflöcke gelten für den Bau, vor dem sie standen. */
    @Test
    void anOrderLeavesThePostedAgendaAlone() {
        while (world.day < 24 || place.agenda.isEmpty()) {
            world.step(Nudges.NONE);
        }
        List<Motion> posted = List.copyOf(place.agenda);
        String wanted = posted.stream().anyMatch(motion -> motion.work().equals("bank")) ? "vogelhaus" : "bank";
        place.pegsPulled = true;
        assertTrue(script.send(world, new Nudge.Order(place.id(), LEADS, "Hier soll man sitzen können", wanted)).accepted());
        assertFalse(place.pegsPulled);
        assertTrue(place.wanted != null && place.wanted.ordered());
        assertTrue(place.project() == null || posted.stream().anyMatch(motion -> motion.work().equals(place.project().work())));
    }

    /** Eine übereifrige Spielleitung schickt jeden Tag alles, was erlaubt ist. */
    private static final class Eager implements Nudges {
        private final World world;
        private final List<Question> questions = new ArrayList<>();
        private int orders;

        Eager(World world) {
            this.world = world;
        }

        @Override
        public void asked(Question question) {
            questions.add(question);
        }

        @Override
        public List<Nudge> arrived() {
            List<Nudge> all = new ArrayList<>();
            for (Settlement place : world.realm.state().places()) {
                all.add(new Nudge.Weigh(place.id(), LEADS, "", place.foodDays() < 3 ? Lack.SATT : Lack.BETT, 0.5));
                for (String work : List.of("burg", "werft", "muehle", "mauer", "badehaus", "schneemann", "teppichleine", "bank",
                    "vogelhaus", "sonnenuhr", "kraeutergarten", "tor", "lichterbaum")) {
                    all.add(new Nudge.Order(place.id(), LEADS, "Weil ich will", work));
                }
                all.add(new Nudge.Propose(place.id(), LEADS, "", "mauer"));
                for (String strand : List.of("feuer", "schneelast", "spuren", "maeuse")) {
                    all.add(new Nudge.Begin(place.id(), LEADS, "", strand));
                }
            }
            questions.forEach(question -> all.add(new Nudge.Choose(question.place(), Source.MODELL, "", question.id(),
                question.options().getLast().id())));
            questions.clear();
            return all;
        }

        @Override
        public void judged(Nudge nudge, Verdict verdict) {
            orders += nudge instanceof Nudge.Order && verdict.accepted() ? 1 : 0;
        }
    }

    @Test
    void evenAnEagerMasterOnlyChangesWhatIsBuilt() {
        List<int[]> results = LongStream.range(70001, 70013).parallel().mapToObj(seed -> {
            World alone = new World(seed, Player.ABWESEND);
            World led = new World(seed, Player.ABWESEND);
            Eager master = new Eager(led);
            for (int day = 0; day < Gauge.DAYS; day++) {
                alone.step(Nudges.NONE);
                led.step(master);
            }
            int places = led.realm.state().places().size();
            assertTrue(master.orders > places && master.orders <= places * Gauge.DAYS / 36, "Anordnungen: " + master.orders);
            return new int[] {built(alone), built(led),
                led.realm.state().places().stream().anyMatch(place -> place.rank() == Rank.STADT) ? 1 : 0};
        }).toList();
        assertEquals(1, sum(results, 1) / (double) sum(results, 0), 0.06);
        assertTrue(sum(results, 2) >= 7, "Welten mit Stadt: " + sum(results, 2) + " von 12");
    }

    private static int built(World world) {
        return world.realm.state().places().stream().mapToInt(place -> place.history.size()).sum();
    }

    private static int sum(List<int[]> results, int column) {
        return results.stream().mapToInt(result -> result[column]).sum();
    }

    @Test
    void answersOnlyOpenQuestions() {
        while (script.questions.isEmpty()) {
            world.step(script);
        }
        Question question = script.questions.getLast();
        String option = question.options().getLast().id();
        Nudge.Choose good = new Nudge.Choose(question.place(), Source.MODELL, "", question.id(), option);
        assertTrue(script.send(world, good).accepted());
        assertFalse(script.send(world, new Nudge.Choose(question.place(), Source.MODELL, "x", question.id(), option)).accepted());
    }
}
