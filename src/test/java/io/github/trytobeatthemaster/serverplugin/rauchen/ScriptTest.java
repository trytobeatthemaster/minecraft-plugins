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

    private static List<Saying> lines(int count, Random random) {
        List<Saying> lines = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            lines.add(new Saying("s" + i, 1, Occasion.ALLEIN, "", "x".repeat(random.nextInt(5, Saying.MAX_LENGTH + 1))));
        }
        return lines;
    }

    @Test
    void soloIsComplete() {
        for (int run = 0; run < RUNS; run++) {
            Random random = new Random(run);
            List<Saying> lines = lines(run % 3, random);
            List<Beat> script = Script.solo(lines, random);
            check(script, 1, lines, "allein " + run);
        }
    }

    @Test
    void pairIsComplete() {
        for (int run = 0; run < RUNS; run++) {
            Random random = new Random(run);
            List<Saying> lines = lines(run % 5, random);
            int opener = run % 2;
            List<Beat> script = Script.pair(lines, opener, random);
            check(script, 2, lines, "zu zweit " + run);
            // Der zweite bekommt sein Feuer vom ersten
            Beat offer = script.stream().filter(beat -> beat.act() == Act.OFFER).findFirst().orElseThrow();
            assertEquals(opener, offer.who());
            assertTrue(script.stream().anyMatch(beat -> beat.act() == Act.LIGHT && beat.who() != opener && beat.at() == offer.at()));
            List<Beat> talks = script.stream().filter(beat -> beat.act() == Act.TALK).toList();
            for (int i = 0; i < talks.size(); i++) {
                assertEquals(i % 2 == 0 ? opener : 1 - opener, talks.get(i).who());
            }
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
            assertEquals(Act.LIGHT, own.stream().filter(beat -> beat.act() != Act.TAKE).findFirst().orElseThrow().act(), name);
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
