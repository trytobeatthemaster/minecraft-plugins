package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Entscheidungen und Gründe, die ein Leser nachvollziehen kann. Geprüft an fertigen Läufen ohne KI. */
class SenseTest {

    private record Decision(long seed, Settlement place, int day, int metal, Change.Decided what) {
    }

    private static final Pattern REASON = Pattern.compile("wollte es, weil (?:es an|ohne) (Holz|Stein|Wolle|Metall) ");
    private static final Map<String, String> SOURCES = Map.of("holzplatz", "Holz", "steinbruch", "Stein", "schaeferei", "Wolle",
        "stollen", "Metall");

    private static final List<Decision> DECISIONS = new ArrayList<>();
    private static final List<World> WORLDS = new ArrayList<>();
    /** Fehden nach einer Abstimmung und der Aushang dazu */
    private static final List<String> MISMATCHES = new ArrayList<>();
    private static int quarrels;

    @BeforeAll
    static void run() {
        for (long seed = 70001; seed < 70009; seed++) {
            World world = new World(seed, Player.ABWESEND);
            for (int day = 0; day < 300; day++) {
                Map<String, Integer> metal = new HashMap<>();
                world.realm.state().places().forEach(place -> metal.put(place.id(), place.store().get(Good.METALL)));
                for (Change change : world.step(Nudges.NONE)) {
                    if (change instanceof Change.Decided decided) {
                        Settlement place = world.realm.find(decided.place());
                        DECISIONS.add(new Decision(seed, place, day, metal.get(place.id()), decided));
                        compare(world, place, decided);
                    }
                }
            }
            WORLDS.add(world);
        }
    }

    /** Wer am Aushang als Gegner steht, mit dem gibt es danach auch den Streit. */
    private static void compare(World world, Settlement place, Change.Decided decided) {
        for (Feud feud : place.feuds) {
            boolean about = world.realm.work(decided.work()).stages().stream()
                .anyMatch(stage -> feud.name().equals("die Sache mit " + stage.noun().to()));
            if (about && feud.since() == world.day - 1) {
                quarrels++;
                if (Stream.of(feud.one(), feud.other()).noneMatch(id ->
                    decided.text().contains(world.folk.mind(id).name() + " war dagegen"))) {
                    MISMATCHES.add(feud.name() + ": " + decided.text());
                }
            }
        }
    }

    @Test
    void theQuarrelIsWithTheOpponentOnTheNotice() {
        assertTrue(quarrels > 50, quarrels + " Fehden");
        assertEquals(List.of(), MISMATCHES);
    }

    @Test
    void nobodyDigsForMetalThatIsAlreadyThere() {
        assertEquals(List.of(), DECISIONS.stream().filter(decision -> decision.what().work().equals("stollen")
            && decision.metal() >= 20 && decision.what().text().contains("Werkzeug")).map(Decision::toString).toList());
    }

    /** Erst wächst die eine Werkstatt zu Ende, dann entsteht die zweite. */
    @Test
    void workshopsGrowBeforeTheyMultiply() {
        for (World world : WORLDS) {
            for (Settlement place : world.realm.state().places()) {
                Map<String, Integer> unfinished = new HashMap<>();
                for (Building building : place.buildings()) {
                    Work work = world.realm.work(building);
                    if (!work.stage(1).gives().places().isEmpty() && building.stage() < work.stages().size()) {
                        unfinished.merge(work.id(), 1, Integer::sum);
                    }
                }
                assertTrue(unfinished.values().stream().allMatch(count -> count == 1),
                    world.seed + " " + place.name() + " " + unfinished);
            }
        }
    }

    @Test
    void theMissingGoodFitsTheBuilding() {
        int checked = 0;
        for (Decision decision : DECISIONS) {
            Matcher reason = REASON.matcher(decision.what().text());
            String source = SOURCES.get(decision.what().work());
            if (source != null && reason.find()) {
                assertEquals(source, reason.group(1), decision.toString());
                checked++;
            }
        }
        assertTrue(checked >= 5, "geprüft: " + checked);
    }

    @Test
    void needIsOnlyBlamedWhenTheVoteWasLost() {
        for (Decision decision : DECISIONS) {
            if (decision.what().text().contains("drängt die Not")) {
                long yes = decision.what().votes().stream().filter(vote -> vote.stance() == Vote.Stance.DAFUER).count();
                long no = decision.what().votes().stream().filter(vote -> vote.stance() == Vote.Stance.DAGEGEN).count();
                assertTrue(yes <= no || yes < Numbers.LEAST_YES, decision.toString());
            }
        }
    }

    /** Im ganzen Ort darf nicht immer derselbe Kopf dagegen sein. */
    @Test
    void theOpponentChanges() {
        Map<Settlement, Map<String, Integer>> named = new LinkedHashMap<>();
        Pattern opponent = Pattern.compile("(\\p{Lu}\\p{L}+) war dagegen");
        for (Decision decision : DECISIONS) {
            Matcher matcher = opponent.matcher(decision.what().text());
            if (matcher.find()) {
                named.computeIfAbsent(decision.place(), unknown -> new HashMap<>()).merge(matcher.group(1), 1, Integer::sum);
            }
        }
        double share = named.values().stream().mapToDouble(names -> names.values().stream().mapToInt(Integer::intValue).max().orElse(0)
            / (double) names.values().stream().mapToInt(Integer::intValue).sum()).average().orElse(1);
        assertTrue(share < 0.3, "Anteil des häufigsten Gegners: " + share);
    }

    /** Durchgefallenes, das nicht drängt, ruht und kommt nicht als Dauergast wieder. */
    @Test
    void refusedLuxuryRests() {
        Map<String, List<Integer>> refused = new LinkedHashMap<>();
        for (Decision decision : DECISIONS) {
            boolean luxury = switch (Catalog.standard().find(decision.what().work()).orElseThrow().craft()) {
                case WAHRZEICHEN, MAUER, BESONDERES, SCHMUCK -> true;
                default -> false;
            };
            if (luxury && !decision.what().accepted()) {
                String key = decision.seed() + decision.place().id() + decision.what().work();
                refused.computeIfAbsent(key, unknown -> new ArrayList<>()).add(decision.day());
            }
        }
        for (Map.Entry<String, List<Integer>> days : refused.entrySet()) {
            for (int i = 1; i < days.getValue().size(); i++) {
                assertTrue(days.getValue().get(i) - days.getValue().get(i - 1) >= 12, days.toString());
            }
        }
        long often = refused.values().stream().filter(days -> days.size() >= 5).count();
        assertTrue(often <= WORLDS.size() / 4, "fünfmal oder öfter abgelehnt: " + often);
    }

    @Test
    void opponentsKeepTheirGender() {
        Phrases.Frame frame = Phrases.of("bau.backhaus").stream().filter(known -> known.text().contains("{gegner}")).findFirst()
            .orElseThrow();
        Map<String, String> facts = new HashMap<>(Map.of("a.weiblich", "nein", "gegner", "Zenzi", "gegner.weiblich", "ja"));
        assertTrue(frame.fill(facts).contains("Zenzi war dagegen und stand als Erste "), frame.fill(facts));
        facts.put("gegner.weiblich", "nein");
        facts.put("a.weiblich", "ja");
        assertTrue(frame.fill(facts).contains(" als Erster "), frame.fill(facts));
        // Wer mit {gegner} beginnt, darf sich nicht nach der ersten Person richten
        Phrases.all().forEach((kind, frames) -> frames.stream().filter(known -> known.text().contains("{gegner}"))
            .forEach(known -> assertFalse(known.text().matches(".*\\[(Erst|Letzt|er|sein).*"), kind + ": " + known.text())));
    }

    /** Was der Ort einmal entschieden hat, soll man ihm ansehen. */
    @Test
    void placesTakeAStand() {
        List<Settlement> places = WORLDS.stream().flatMap(world -> world.realm.state().places().stream()).toList();
        long principles = places.stream().filter(place -> !place.principles().isEmpty()).count();
        assertTrue(principles >= places.size() / 4, principles + " von " + places.size());
    }
}
