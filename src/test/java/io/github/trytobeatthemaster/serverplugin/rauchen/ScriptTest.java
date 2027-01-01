package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ScriptTest {

    private static final int RUNS = 400;

    private static List<Saying> lines(int count, int longest, Occasion occasion, Random random) {
        List<Saying> lines = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            lines.add(new Saying("s" + i, 1, occasion, "", "x".repeat(random.nextInt(5, longest + 1))));
        }
        return lines;
    }

    @Test
    void soloIsComplete() {
        for (int run = 0; run < RUNS; run++) {
            Random random = new Random(run);
            List<Saying> lines = lines(run % 3, Saying.MAX_LENGTH, Occasion.ALLEIN, random);
            List<Beat> script = Script.solo(lines, random);
            check(script, 1, lines, "allein " + run);
        }
    }

    @Test
    void pairIsComplete() {
        for (int run = 0; run < RUNS; run++) {
            Random random = new Random(run);
            // Mit oder ohne Frage nach Feuer
            boolean asks = run % 3 == 0;
            List<Saying> lines = lines(run % 6, 50, asks ? Occasion.FEUER : Occasion.ZU_ZWEIT, random);
            int opener = run % 2;
            int giver = asks && !lines.isEmpty() ? 1 - opener : opener;
            List<Beat> script = Script.pair(lines, opener, random);
            check(script, 2, lines, "zu zweit " + run);
            // Einer hat Feuer, der andere bekommt es von ihm
            Beat offer = script.stream().filter(beat -> beat.act() == Act.OFFER).findFirst().orElseThrow();
            assertEquals(giver, offer.who());
            assertEquals(List.of(giver), script.stream().filter(beat -> beat.act() == Act.LIGHT).map(Beat::who).toList());
            Beat accept = script.stream().filter(beat -> beat.act() == Act.ACCEPT).findFirst().orElseThrow();
            assertEquals(List.of(1 - giver, offer.at(), offer.ticks()), List.of(accept.who(), accept.at(), accept.ticks()));
            List<Beat> talks = script.stream().filter(beat -> beat.act() == Act.TALK).toList();
            assertTrue(talks.stream().allMatch(talk -> giver == opener ? talk.at() > offer.at() : talk.at() < offer.at()));
            for (int i = 0; i < talks.size(); i++) {
                assertEquals(i % 2 == 0 ? opener : 1 - opener, talks.get(i).who());
            }
        }
    }

    @Test
    void longRecordingsFit() {
        Speech full = new Speech(List.of(new Speech.Span(0, 12 * 20)), null);
        Saying line = new Saying("lang", 1, Occasion.ALLEIN, "", "Lang.", full);
        assertTrue(line.ticks() >= 12 * 20);
        List<Saying> solo = List.of(line, line);
        for (int run = 0; run < RUNS; run++) {
            Random random = new Random(run);
            check(Script.solo(solo, random), 1, solo, "zwei lange Sprüche");
            for (Occasion occasion : List.of(Occasion.FEUER, Occasion.ZU_ZWEIT)) {
                Speech part = new Speech(List.of(new Speech.Span(0, 62)), null);
                List<Saying> pair = new ArrayList<>();
                for (int i = 0; i < 5; i++) {
                    pair.add(new Saying("s" + i, i % 2 + 1, occasion, "", "Kurz.", part));
                }
                assertEquals(Script.MAX_TALK, pair.stream().mapToInt(Saying::ticks).sum());
                check(Script.pair(pair, run % 2, random), 2, pair, "fünf Beiträge");
            }
        }
    }

    /** Zieht der zweite sofort mit, sieht es nach Synchronschwimmen aus. */
    @Test
    void theyDoNotSmokeInStep() {
        for (int run = 0; run < RUNS; run++) {
            List<Beat> draws = Script.pair(List.of(), run % 2, new Random(run)).stream()
                .filter(beat -> beat.act() == Act.DRAW).toList();
            for (int i = 1; i < draws.size(); i++) {
                assertTrue(draws.get(i).at() - draws.get(i - 1).at() >= 14, "Lauf " + run);
            }
            assertTrue(draws.stream().map(Beat::ticks).distinct().count() > 1, "Lauf " + run);
        }
    }

    @Test
    void noExtraCoughBeforeTheJoke() {
        Saying joke = new Saying("h", 1, Occasion.ALLEIN, "", "*hust* So.");
        for (int run = 0; run < RUNS; run++) {
            assertTrue(Script.solo(List.of(joke), new Random(run)).stream().noneMatch(beat -> beat.act() == Act.COUGH));
        }
    }

    private static void check(List<Beat> script, int smokers, List<Saying> lines, String name) {
        int length = Script.length(script);
        assertTrue(length >= Script.MIN_TICKS && length <= Script.MAX_TICKS, name + " dauert " + length);
        List<Beat> talks = script.stream().filter(beat -> beat.act() == Act.TALK).toList();
        assertEquals(lines, talks.stream().map(Beat::saying).toList(), name);
        for (int i = 1; i < talks.size(); i++) {
            assertTrue(talks.get(i).at() >= talks.get(i - 1).end(), name + ": zwei reden zugleich");
        }
        for (int who = 0; who < smokers; who++) {
            int id = who;
            List<Beat> own = script.stream().filter(beat -> beat.who() == id).toList();
            assertEquals(Act.TAKE, own.getFirst().act(), name);
            assertEquals(Act.STAMP, own.getLast().act(), name);
            Act first = own.stream().filter(beat -> beat.act() != Act.TAKE && beat.act() != Act.TALK).findFirst().orElseThrow().act();
            assertTrue(first == Act.LIGHT || first == Act.ACCEPT, name);
            assertTrue(own.stream().filter(beat -> beat.act() == Act.DRAW).count() >= 2, name);
            for (int i = 1; i < own.size(); i++) {
                Beat before = own.get(i - 1);
                Beat beat = own.get(i);
                assertTrue(beat.at() >= before.end(), name + ": zwei Dinge zugleich");
                assertEquals(before.act() == Act.DRAW, beat.act() == Act.HOLD, name);
                assertEquals(before.act() == Act.HOLD, beat.act() == Act.EXHALE, name);
            }
            assertFalse(own.stream().anyMatch(beat -> beat.act() == Act.STAMP && beat != own.getLast()), name);
        }
    }
}
