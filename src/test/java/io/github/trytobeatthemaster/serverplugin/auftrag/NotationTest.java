package io.github.trytobeatthemaster.serverplugin.auftrag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotationTest {

    private static final Target GATE = new Target.Place("tor", new Spot("welt", 1, 64, 2));
    private static final Target TOM = new Target.Being("Tom", new UUID(0, 1));

    private final Notation notation = new Notation(Map.of("tor", GATE, "Tom", TOM)::get, Set.of("Wache"));

    private Step step(String line) {
        return notation.steps(List.of(line)).getFirst();
    }

    private String error(String line) {
        return assertThrows(IllegalArgumentException.class, () -> step(line)).getMessage();
    }

    @Test
    void readsActions() {
        assertEquals(new Action.Go(GATE, Action.Pace.FAST), step("geh tor eilig").action());
        assertEquals(new Action.Lead(TOM, GATE), step("Führe Tom nach tor").action());
        assertEquals(new Action.Say("Da bist du ja: endlich!", TOM), step("sag zu Tom: Da bist du ja: endlich!").action());
        assertEquals(new Action.Say("Achtung: Lawine!", null), step("sag Achtung: Lawine!").action());
        assertEquals(new Action.Follow(new Target.InRole("wache")), step("folge rolle:wache").action());
        assertEquals(new Action.Show(""), step("zeig nichts").action());
        assertEquals(new Action.Collect("holz", 8, Target.SELF), step("sammle Holz 8").action());
        assertEquals(new Action.Bring("holz", 8, GATE), step("bring holz 8 nach tor").action());
        assertEquals(new Action.Build("brunnen"), step("bau brunnen").action());
    }

    @Test
    void readsConditionsAndLimits() {
        Step step = step("warte | bis nah spieler 6 oder nicht marke ruhe | höchstens 90 | sonst weiter");
        assertEquals(new Condition.Any(List.of(new Condition.Near(Target.PLAYER, Target.SELF, 6),
            new Condition.Not(new Condition.Marked("ruhe")))), step.until());
        assertEquals(90, step.seconds());
        assertEquals(Step.Otherwise.GO_ON, step.otherwise());
        assertEquals(new Condition.Near(TOM, GATE, 4), step("warte | bis nah Tom an tor 4").until());
        assertEquals(Skill.GO.seconds(), step("geh tor").seconds());
    }

    @Test
    void everyUsageIsUnderstood() {
        Map<String, String> examples = Map.ofEntries(Map.entry("<ziel>", "tor"), Map.entry("<wer>", "Tom"),
            Map.entry("<vor wem>", "Tom"), Map.entry("<gegenstand|nichts>", "lantern"), Map.entry("<name>", "winken"),
            Map.entry("<text>", "Hallo"), Map.entry("<was>", "holz"), Map.entry("<anzahl>", "4"),
            Map.entry("<baustelle>", "brunnen"), Map.entry("<marke>", "da"));
        for (Skill skill : Skill.values()) {
            for (String usage : skill.usage().split(" oder ")) {
                String line = usage.replaceAll(" ?\\[[^\\]]*]", "");
                for (Map.Entry<String, String> example : examples.entrySet()) {
                    line = line.replace(example.getKey(), example.getValue());
                }
                assertEquals(skill, step(line).action().skill(), line);
            }
        }
        assertEquals(Skill.values().length, Arrays.stream(Skill.values()).map(Skill::word).distinct().count());
    }

    @Test
    void errorsSayWhatWouldWork() {
        assertTrue(error("laufe tor").startsWith("Schritt 1 (\"laufe tor\"): \"laufe\" gibt es nicht. Möglich sind: geh <ziel>"));
        assertTrue(error("geh turm").contains("Das Ziel \"turm\" kenne ich nicht."));
        assertTrue(error("geh tor schnell").contains("\"schnell\" passt hier nicht. So geht es: geh <ziel> [langsam|eilig]."));
        assertTrue(error("bring holz nach tor").contains("\"nach\" ist keine ganze Zahl."));
        assertTrue(error("folge rolle:koch").contains("Möglich sind: wache."));
        assertTrue(error("warte | bis irgendwas").contains("Bedingungen sind: nah"));
        assertTrue(error("warte | bis nacht | höchstens 99999").contains("nicht 99999"));
        assertTrue(error("sag " + "a".repeat(200)).contains("Teile ihn auf"));
        assertTrue(error("sag").contains("leer"));
        assertTrue(error("geste hüpfen").contains("winken"));
    }

    /** Drei typische Aufträge: ein Besucher wartet, ein Dieb wird gestellt, Nachbarn reparieren etwas. */
    @Test
    void longerAssignmentsAreValid() {
        Notation all = new Notation(name -> new Target.Place(name, new Spot("welt", 0, 64, 0)), Set.of("dieb", "wache", "holz", "meister"));
        List<List<String>> parts = List.of(
            List.of("geh tor", "zeig lantern", "warte | bis angesprochen | höchstens 2400 | sonst ende",
                "sag Endlich! Ich dachte schon, das Haus sei nur gemalt.", "melde angesprochen", "führe spieler nach alte-muehle"),
            List.of("versteck spieler", "warte | bis nah spieler 5 oder marke entdeckt | höchstens 180", "geste zittern",
                "flieh spieler", "melde weg"),
            List.of("such baeckerei 12", "melde entdeckt", "sag Da vorne, hinter den Fässern!", "folge rolle:dieb | bis marke weg"),
            List.of("sammle holz 8", "bring holz 8 nach haus-tom", "melde material", "bau reparatur-7"),
            List.of("geh haus-tom", "geste grübeln", "warte | bis marke material | höchstens 400", "bau reparatur-7 | höchstens 180",
                "geste jubeln", "sag So. Hält jetzt mindestens bis zum nächsten Mal."));
        for (List<String> lines : parts) {
            List<Step> steps = all.steps(lines);
            assertEquals(lines.size(), steps.size());
            new Assignment("a", "probe", "Test", Rank.EVENT, "", false, 2700, steps);
        }
    }
}
