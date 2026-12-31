package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 20 Bewohner, 30 Tage, feste Zufallswerte. */
class SimulationTest {

    private static Simulation village;
    private static long knowAfterTwoDays;
    private static long telling;

    @BeforeAll
    static void live() {
        village = new Simulation(42, 20);
        village.days(3);
        village.now += 3000;
        List<Mind> eyes = village.dwellers.subList(0, 3).stream().map(dweller -> dweller.mind).toList();
        village.chronicle.witnessed(Incident.by(TestActors.named("Tom"), Topic.HILFE, eyes.getFirst().id()),
            new Point(0, 64, 0), eyes.getFirst(), eyes);
        long number = village.chronicle.nextIncident() - 1;
        village.days(2);
        knowAfterTwoDays = village.dwellers.stream().filter(dweller -> dweller.mind.memories().knows(number)).count();
        village.days(5);
        // Jemand stirbt durch ein Monster
        Mind lost = village.dwellers.get(7).mind;
        village.dwellers.subList(8, 12).forEach(dweller -> dweller.mind.bonds().relate(lost.id(), 60));
        village.chronicle.witnessed(Incident.of(Topic.TOD, lost.id()), new Point(3, 64, 3), null,
            village.dwellers.subList(8, 12).stream().map(dweller -> dweller.mind).toList());
        village.days(20);
        telling = village.dwellers.stream().flatMap(dweller -> dweller.mind.memories().all().stream())
            .filter(memory -> memory.incident() == number && memory.isNews(village.clock.time())).count();
        report();
    }

    private static void report() {
        Map<String, Integer> total = new TreeMap<>();
        village.dwellers.forEach(dweller -> dweller.done.forEach((deed, count) -> total.merge(deed, count, Integer::sum)));
        System.out.println("Handlungen: " + total);
        System.out.println("Verabredungen: " + village.ventures.stream().map(venture -> venture.deed().id() + " " + venture.yes().size()).toList());
        for (Simulation.Dweller dweller : village.dwellers) {
            System.out.printf("%-18s %-60s frei %2d%% Arbeit %2d%% leer %4ds %s%n", dweller.mind.title(),
                dweller.mind.traits().describe(), 100 * dweller.steeredFree / Math.max(1, dweller.freeTicks),
                100 * dweller.steeredWork / Math.max(1, dweller.workTicks), dweller.longestIdle / 20, dweller.done);
        }
        System.out.printf("Wissen nach 2 Tagen %d, Entscheidung im Mittel %.4f ms bei %d, höchstens %d Wechsel je Minute%n",
            knowAfterTwoDays, village.thinkNanos / 1e6 / village.thoughts, village.thoughts, mostStartsPerMinute());
    }

    private static long mostStartsPerMinute() {
        long most = 0;
        for (Simulation.Dweller dweller : village.dwellers) {
            if (dweller.starts.isEmpty()) {
                continue;
            }
            for (int from = 0, to = 0; to < dweller.starts.size(); to++) {
                while (dweller.starts.get(to) - dweller.starts.get(from) >= 60 * 20) {
                    from++;
                }
                most = Math.max(most, to - from + 1);
            }
        }
        return most;
    }

    @Test
    void nobodyGetsStuck() {
        for (Simulation.Dweller dweller : village.dwellers) {
            assertTrue(dweller.longestDeed <= 20, dweller.mind.name() + " steckt fest");
        }
    }

    @Test
    void nobodyFidgets() {
        assertTrue(mostStartsPerMinute() <= 5, "Wechsel je Minute: " + mostStartsPerMinute());
    }

    @Test
    void everyDeedHappens() {
        Set<String> seen = village.dwellers.stream().flatMap(dweller -> dweller.done.keySet().stream())
            .collect(Collectors.toSet());
        assertEquals(Deeds.ALL.stream().map(Deed::id).collect(Collectors.toSet()), seen);
    }

    /** Wer sich verabredet, kommt auch, und Streit bleibt selten. */
    @Test
    void venturesAreKeptAndQuarrelsAreRare() {
        assertTrue(village.ventures.size() >= 3, "Verabredungen: " + village.ventures.size());
        long quarrels = village.dwellers.stream().mapToInt(dweller -> dweller.done.getOrDefault("streit", 0)).sum();
        assertTrue(quarrels <= 60, "Streit: " + quarrels);
    }

    @Test
    void vanillaKeepsItsTime() {
        for (Simulation.Dweller dweller : village.dwellers) {
            assertTrue(dweller.steeredFree <= dweller.freeTicks * (dweller.mind.idler() ? 0.72 : 0.55), dweller.mind.name() + " frei");
            assertTrue(dweller.steeredWork <= dweller.workTicks * 0.21, dweller.mind.name() + " Arbeit");
        }
    }

    @Test
    void newsSpreadAndFade() {
        assertTrue(knowAfterTwoDays > village.dwellers.size() / 2, "wussten davon: " + knowAfterTwoDays);
        assertEquals(0, telling);
    }

    @Test
    void decisionsAreCheap() {
        assertTrue(village.thinkNanos / 1e6 / village.thoughts < 0.05);
    }

    @Test
    void sameSeedSameLife() {
        Simulation a = new Simulation(7, 8);
        Simulation b = new Simulation(7, 8);
        a.days(2);
        b.days(2);
        for (int i = 0; i < a.dwellers.size(); i++) {
            assertEquals(a.dwellers.get(i).done, b.dwellers.get(i).done);
        }
    }

    /** Derselbe Mensch im selben Dorf, nur mit anderem Wesen. */
    @Test
    void characterShows() {
        Map<String, Integer> busy = liveAs(Traits.of(2, 0, 2, 0, 0));
        Map<String, Integer> lazy = liveAs(Traits.of(-2, 0, -2, 0, 0));
        assertTrue(busy.getOrDefault("fegen", 0) > 1.5 * lazy.getOrDefault("fegen", 0), busy + " / " + lazy);
        assertTrue(lazy.getOrDefault("ausruhen", 0) > 1.5 * busy.getOrDefault("ausruhen", 0), busy + " / " + lazy);
    }

    private static Map<String, Integer> liveAs(Traits traits) {
        Simulation village = new Simulation(5, 10);
        Simulation.Dweller old = village.dwellers.get(3);
        Mind mind = new Mind(old.mind.id(), "otto", "Otto", false, traits);
        mind.favour(old.mind.favourite());
        Simulation.Dweller changed = village.new Dweller(mind, old.home, old.job);
        village.dwellers.set(3, changed);
        village.byId.put(mind.id(), changed);
        village.days(10);
        return changed.done;
    }
}
