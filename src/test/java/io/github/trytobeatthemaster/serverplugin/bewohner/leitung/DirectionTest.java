package io.github.trytobeatthemaster.serverplugin.bewohner.leitung;

import static org.junit.jupiter.api.Assertions.*;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Condition;
import io.github.trytobeatthemaster.serverplugin.auftrag.Notation;
import io.github.trytobeatthemaster.serverplugin.auftrag.Sheet;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Masks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DirectionTest {
    private static final UUID PLAYER = UUID.fromString("12345678-1234-1234-1234-123456789abc");
    private static final Spot HERE = new Spot("Geheim", 721, 68, -225);
    private static final String PLAN = """
        {"stand":"auftrag","satz":"Hallo!","rollen":[
        {"name":"bote","kandidaten":["ida"],"noetig":true,"schritte":["geh tor","melde da"]}],"nachfragen":["da"]}""";

    private Sheet figure(String id, String role, double distance) {
        return new Sheet(id, UUID.randomUUID(), "Namensschild", role, "froh", "folgt Alex_99 bei 987,65,123",
            new Spot(HERE.world(), HERE.x() + distance, HERE.y(), HERE.z()), Set.of(Skill.values()), List.of("Erinnerung"), true);
    }

    private Outlook view() {
        return Outlook.capture(HERE, "Abend, Schnee", true, List.of(figure("ida", "Bäuerin", 3)),
            Map.of("tor", HERE), new Masks());
    }

    private Direction check(String json) {
        return Direction.check(json, view(), "lantern"::equals, PLAYER, "l1", 1, Set.of());
    }

    @Test
    void onlyWhatIsPublicAndNearby() {
        Masks masks = new Masks();
        masks.visitor(PLAYER, "Alex_99");
        List<Sheet> figures = new ArrayList<>();
        figures.add(figure("kind", "Kind", 1));
        figures.add(figure("fern", "Bauer", 65));
        for (int i = 20; i > 0; i--) {
            figures.add(figure("ida" + i, "Bäuerin", i));
        }
        var view = Outlook.capture(HERE, "Abend, Schnee", true, figures,
            Map.of("punkt_no_24", new Spot(HERE.world(), 738, 68, -242), "fremd", new Spot("woanders", 0, 0, 0)), masks);
        String question = view.question("Wache", 2, "a".repeat(9000), "Alex_99 " + PLAYER, masks);
        assertTrue(question.length() <= Outlook.LIMIT);
        for (String hidden : List.of("Namensschild", "kind", "Erinnerung", "fern", "ida17", "Geheim", "721", "-242", "Alex",
            "987", "fremd", PLAYER.toString(), figures.getLast().entity().toString())) {
            assertFalse(question.contains(hidden), hidden);
        }
        assertEquals(17, view.names().size());
        assertTrue(question.contains("punkt_no_24 24 Blöcke NO"));
        assertTrue(question.contains("Bäuerin, froh, folgt {besucher}") && question.contains("1 Block O, beschäftigt ja"));
        assertTrue(question.contains("Gefahr in der Nähe ja") && question.contains("geh folge"));
        assertNull(view.find("ida17"));
        assertThrows(UnsupportedOperationException.class, () -> view.names().clear());
    }

    @Test
    void rejectsTheEntireReplyEvenForAnOptionalRole() {
        for (String line : List.of("angriff spieler", "sammle holz 2 bei tor", "bau ort:1", "zeig unsinn", "sag Du Idiot!",
            "sag zu spieler: Halt die Klappe!", "sag " + "x".repeat(141), "geh unbekannt", "geh 721,68,-225", "geh rolle:chef")) {
            String answer = PLAN.replace("geh tor", line).replace("true", "false");
            assertThrows(IllegalArgumentException.class, () -> check(answer), line);
        }
        for (String bad : List.of(PLAN.replace("Hallo!", "Du Idiot!"), PLAN.replace("Hallo!", "x".repeat(141)),
            PLAN.replace("Hallo!", "Hallo! Los!"), PLAN.replace("\"ida\"", "\"otto\""), PLAN.replace("\"ida\"", "\"tor\""),
            PLAN.replace("auftrag", "fertig"), PLAN.replace("true", "\"true\""), PLAN.replace("true", "true,\"x\":1"),
            PLAN.replace("true", "null"), PLAN.replace("melde da", "melde fort"), PLAN.replace("\"satz\"", "\"bitte\""),
            PLAN.replace("auftrag", "los"))) {
            assertThrows(IllegalArgumentException.class, () -> check(bad), bad);
        }
        String roles = String.join(",", IntStream.range(0, 9).mapToObj(i -> """
            {"name":"rolle%d","kandidaten":["ida"],"noetig":false,"schritte":["melde da"]}""".formatted(i)).toList());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> check(PLAN.substring(0, PLAN.indexOf("[") + 1)
            + roles + "],\"nachfragen\":[]}")).getMessage().contains("acht"));
    }

    @Test
    void atMostEightFiguresIncludingSubstitutesAndPreviousRounds() {
        List<Sheet> figures = IntStream.range(0, 9).mapToObj(i -> figure("ida" + i, "Bäuerin", i)).toList();
        var view = Outlook.capture(HERE, "Tag", false, figures, Map.of("tor", HERE), new Masks());
        String eight = PLAN.replace("[\"ida\"]", new com.google.gson.Gson().toJson(figures.stream().limit(8).map(Sheet::id).toList()));
        Direction.check(eight, view, name -> true, PLAYER, "l1", 1, Set.of());
        String nine = eight.replace("ida7", "ida7\",\"ida8");
        assertThrows(IllegalArgumentException.class, () -> Direction.check(nine, view, name -> true, PLAYER, "l1", 1, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> Direction.check(eight, view, name -> true, PLAYER, "l1", 2, Set.of("ida8")));
    }

    @Test
    void playerMeansTheInitiatorEvenInConditions() {
        var plan = check(PLAN.replace("geh tor", "folge spieler | bis nah spieler 5"));
        var first = plan.group().parts().getFirst().steps().getFirst();
        var who = new Target.Being("spieler", PLAYER);
        assertEquals(new Action.Follow(who), first.action());
        assertEquals(new Condition.Near(who, Target.SELF, 5), first.until());
        for (String line : List.of("bring holz 2 nach tor", "zeig lantern", "zeig nichts", "sag zu spieler: Na endlich!")) {
            check(PLAN.replace("geh tor", line));
        }
    }

    @Test
    void instructionsUseTheActualNotationAndExamplesWork() {
        String text = Direction.instructions();
        assertTrue(text.contains(Notation.CONDITIONS) && text.contains(Notation.TARGETS));
        for (Skill skill : Skill.values()) {
            assertEquals(Direction.allowed(skill), text.contains(skill.usage()));
        }
        var examples = text.lines().filter(line -> line.startsWith("{")).toList();
        assertEquals(2, examples.size());
        check(examples.getFirst().replace("punkt_no_24", "tor").replace("otto", "ida").replace("kuno", "ida"));
        check(examples.getLast());
    }
}
