package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Die Wachstumszahl ändert, wie schnell ein Ort baut, und sonst nichts. */
class GrowthPaceTest {

    private static World world(int seed, int pace) {
        World world = new World(seed, Player.ABWESEND, new Start(true, false));
        place(world).setPace(pace);
        return world;
    }

    private static Settlement place(World world) {
        return world.realm.state().places().getFirst();
    }

    private static double buildings(int pace, int days) {
        int sum = 0;
        for (int seed = 0; seed < 12; seed++) {
            sum += place(StateTest.advance(world(seed, pace), days)).buildings().size();
        }
        return sum / 12.0;
    }

    @Test
    void fractionsAddUp() {
        Settlement place = place(world(1, 110));
        int sum = 0;
        for (int i = 0; i < 20; i++) {
            sum += place.paced("probe", 1);
        }
        assertEquals(22, sum);
        place.setPace(Settlement.NORMAL_PACE);
        for (int i = 0; i < 20; i++) {
            assertEquals(3, place.paced("probe", 3));
            assertEquals(0, place.bonus("anderes", 3));
        }
    }

    @Test
    void fasterAndSlowerShow() {
        double normal = buildings(100, 96);
        assertTrue(buildings(50, 96) < normal - 1.5);
        assertTrue(buildings(200, 96) > normal + 3);
    }

    /** Auch wenn alles Wichtige steht, ändert die Zahl, wie oft noch etwas entsteht. */
    @Test
    void aFinishedTownStillFollowsTheNumber() {
        int[] built = new int[3];
        int[] paces = {50, 100, 200};
        for (int seed = 0; seed < 12; seed++) {
            for (int i = 0; i < paces.length; i++) {
                World world = StateTest.advance(new World(seed, Player.ABWESEND, new Start(true, true)), 264);
                world.near = true;
                place(world).setPace(paces[i]);
                for (int day = 0; day < 96; day++) {
                    built[i] += (int) world.step(Nudges.NONE).stream().filter(Change.Finished.class::isInstance).count();
                }
            }
        }
        assertTrue(built[0] * 1.2 < built[1] && built[1] * 1.3 < built[2], "Fertig bei 50, 100 und 200 %: " + Arrays.toString(built));
    }

    @Test
    void waitingIsDividedByTheNumber() {
        Settlement place = place(world(1, 100));
        for (int days = 0; days < 20; days++) {
            assertEquals(days, place.patience(days));
        }
        place.setPace(200);
        assertEquals(5, place.patience(10));
        assertEquals(6, place.patience(11));
        place.setPace(50);
        assertEquals(20, place.patience(10));
    }

    @Test
    void standsStillButLivesOn() {
        World world = world(3, 0);
        Settlement place = place(world);
        List<Integer> before = place.buildings().stream().map(Building::number).toList();
        int meals = 0;
        for (int day = 0; day < 80; day++) {
            for (Change change : world.step(Nudges.NONE)) {
                assertFalse(change instanceof Change.Decided || change instanceof Change.Built || change instanceof Change.Arrived
                    || change instanceof Change.Posted || change instanceof Change.GaveUp, () -> "Trotz Pause: " + change);
                meals += change instanceof Change.Moved moved && moved.why().equals("gegessen") ? 1 : 0;
            }
        }
        assertTrue(meals >= 80);
        assertEquals(before, place.buildings().stream().map(Building::number).toList());
        // Danach geht es dort weiter, wo es aufgehört hat
        place.setPace(100);
        List<Change> after = new ArrayList<>();
        for (int day = 0; day < 24; day++) {
            after.addAll(world.step(Nudges.NONE));
        }
        assertTrue(after.stream().noneMatch(change -> change instanceof Change.GaveUp));
        assertTrue(after.stream().anyMatch(change -> change instanceof Change.Finished));
    }

    @Test
    void onlyBuildingMaterialComesFaster() {
        int hurried = 0;
        for (int seed = 0; seed < 4; seed++) {
            World world = world(seed, 300);
            for (int day = 0; day < 60; day++) {
                for (Change change : world.step(Nudges.NONE)) {
                    if (change instanceof Change.Moved moved && moved.why().equals("eilig geholt")) {
                        assertTrue(Set.of(Cost.GOODS).contains(moved.good()));
                        hurried++;
                    }
                }
            }
        }
        assertTrue(hurried > 0);
    }

    @Test
    void helpersAndOrdersWaitDuringThePause() {
        World world = world(3, 100);
        Settlement place = place(world);
        for (int day = 0; day < 60 && (place.project() == null || place.project().phase() != Project.Phase.BAU || place.project().left() < 3); day++) {
            world.step(Nudges.NONE);
        }
        place.setPace(0);
        Hands hands = new Hands(world.realm, world.day);
        assertEquals(0, hands.build(place.id(), TestActors.named("Tom"), 1));
        place.setPace(100);
        assertEquals(1, hands.build(place.id(), TestActors.named("Tom"), 1));
    }

    @Test
    void survivesARestart() {
        World whole = StateTest.advance(world(7, 130), 60);
        World broken = world(7, 130);
        for (int part = 0; part < 12; part++) {
            broken = StateTest.reload(StateTest.advance(broken, 5));
        }
        assertEquals(StateTest.chronicle(whole), StateTest.chronicle(broken));
    }
}
