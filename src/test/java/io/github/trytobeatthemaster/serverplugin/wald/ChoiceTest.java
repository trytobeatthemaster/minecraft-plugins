package io.github.trytobeatthemaster.serverplugin.wald;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ChoiceTest {

    private static final int TRIES = 40_000;

    @Test
    void everyWoodHasItsShapes() {
        for (Wood wood : Wood.values()) {
            List<TreeKind> kinds = TreeKind.of(wood);
            assertTrue(kinds.size() >= 3 && kinds.size() <= 5, wood.title());
            assertTrue(kinds.getLast().isGiant(), wood.title() + " hat keine große Form");
            assertEquals(wood, Wood.ofSapling(wood.sapling()));
        }
        assertNull(Wood.ofSapling("azalea"));
    }

    @Test
    void almostHalfStaysAsUsual() {
        Random random = new Random(1);
        for (Wood wood : Wood.values()) {
            Map<TreeKind, Integer> counts = new HashMap<>();
            for (int i = 0; i < TRIES; i++) {
                counts.merge(Choice.pick(wood, false, random), 1, Integer::sum);
            }
            assertEquals(0.45, share(counts, null), 0.015, wood.title());
            for (TreeKind kind : TreeKind.of(wood)) {
                // Schwarz- und Blasseichen wachsen nur zu viert
                if (kind.rarity() == TreeKind.Rarity.SPECIAL || kind.isGiant() && !TreeKind.of(wood).getFirst().isGiant()) {
                    assertTrue(share(counts, kind) < 0.03, kind.title() + " ist zu häufig");
                }
            }
        }
    }

    @Test
    void fourSaplingsAlwaysGrowBig() {
        Random random = new Random(2);
        for (Wood wood : Wood.values()) {
            for (int i = 0; i < 2000; i++) {
                TreeKind kind = Choice.pick(wood, true, random);
                assertNotNull(kind);
                assertTrue(kind.isGiant() && kind.wood() == wood, kind.title());
            }
        }
    }

    @Test
    void everyShapeCanAppear() {
        for (TreeKind kind : TreeKind.values()) {
            assertTrue(kind.rarity().single > 0 || kind.rarity().square > 0, kind.title());
        }
    }

    @Test
    void fallsBackToSmallerShapes() {
        assertEquals(List.of(TreeKind.ALTE_EICHE, TreeKind.GABELEICHE, TreeKind.FELDEICHE, TreeKind.KRUMMEICHE),
            Choice.withSmaller(TreeKind.ALTE_EICHE));
        for (TreeKind kind : TreeKind.values()) {
            double before = Double.MAX_VALUE;
            for (TreeKind smaller : Choice.withSmaller(kind)) {
                double size = averageSize(smaller);
                assertTrue(size <= before * 1.05, smaller.title() + " ist nicht kleiner");
                before = size;
            }
        }
    }

    private static double averageSize(TreeKind kind) {
        double sum = 0;
        for (long seed = 0; seed < 30; seed++) {
            TreePlan plan = kind.plan(seed);
            sum += plan.reach() * plan.reach() * plan.height();
        }
        return sum / 30;
    }

    private static double share(Map<TreeKind, Integer> counts, TreeKind kind) {
        return counts.getOrDefault(kind, 0) / (double) TRIES;
    }
}
