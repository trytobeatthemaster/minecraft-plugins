package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GatheringTest {

    @Test
    void limitsAreSeparateAndResetOnlyOnTheNextVillageDay() {
        Quota quota = new Quota(12, 0, 0);
        for (int i = 0; i < 4; i++) {
            assertTrue(quota.canPlant());
            quota = quota.plant();
        }
        assertFalse(quota.canPlant());
        for (int i = 0; i < 6; i++) {
            assertTrue(quota.canFell());
            quota = quota.fell();
        }
        assertFalse(quota.canFell());
        assertEquals(quota, quota.today(12));
        assertEquals(new Quota(13, 0, 0), quota.today(13));
    }

    @Test
    void oneWorkerPerSiteUntilRelease() {
        Reservations<String> busy = new Reservations<>();
        UUID one = UUID.randomUUID();
        UUID two = UUID.randomUUID();
        Point site = new Point(19, 38);
        assertTrue(busy.take(one, site, "Baum"));
        assertFalse(busy.take(two, site, "Baum"));
        assertFalse(busy.take(one, new Point(20, 40), "Schaf"));
        assertNull(busy.release(two));
        assertEquals("Baum", busy.release(one));
        assertTrue(busy.take(two, site, "Setzling"));
        busy.workers().forEach(busy::release);
        assertTrue(busy.free(site));
    }

    @Test
    void twelveYoungTreesWithSpaceForTheirCrowns() {
        var spots = Sites.seedlings(Area.of(-59, 21, 19, 13));
        assertEquals(12, spots.size());
        for (Point a : spots) {
            for (Point b : spots) {
                assertTrue(a == b || Math.hypot(a.x() - b.x(), a.z() - b.z()) >= 6);
            }
        }
    }

    @Test
    void scarcityAndChoosingDependOnTheWholeRing() {
        ForestStock stock = new ForestStock();
        assertFalse(stock.scarce());
        Set<Point> surveyed = new java.util.HashSet<>();
        for (int i = 0; i < 181 * 181; i++) {
            Point p = stock.next(5, -7);
            if (p != null) {
                assertTrue(surveyed.add(p));
                double distance = Math.hypot(p.x() - 5, p.z() + 7);
                assertTrue(distance >= 24 && distance <= 90);
            }
        }
        assertTrue(surveyed.contains(new Point(95, -7)));
        assertTrue(stock.scarce());
        var spots = Sites.seedlings(Area.of(45, 20, 19, 13));
        stock.trees.addAll(spots.subList(0, 6));
        stock.young.add(spots.get(6));
        assertTrue(stock.scarce());
        stock.young.add(spots.get(7));
        assertFalse(stock.scarce());
        assertEquals(spots.get(1), stock.nearest(45, 20, p -> !p.equals(spots.getFirst()) && p.x() == 45));
        assertEquals(spots.get(8), stock.tend(spots, true, p -> true));
        assertTrue(stock.young.contains(stock.tend(spots, false, p -> true)));
    }

    @Test
    void aReturningSheepKeepsItsPlace() {
        SheepSlot sheep = new SheepSlot(UUID.randomUUID(), -1);
        SheepSlot absent = sheep.seen(false, 20).seen(false, 21);
        assertFalse(absent.replace(22));
        assertTrue(absent.replace(23));
        assertEquals(sheep, absent.seen(true, 22));
        assertFalse(SheepSlot.wool(21, 21));
        assertTrue(SheepSlot.wool(21, 22));
    }

    @Test
    void aHarvestStaysWithinReach() {
        Set<Point> crops = new LinkedHashSet<>();
        crops.add(new Point(1, 1));
        crops.add(new Point(1, 2));
        crops.add(new Point(1, 3));
        crops.add(new Point(7, 3));
        assertNull(Harvest.choose(crops));
        crops.add(new Point(2, 2));
        assertEquals(4, Harvest.choose(crops).crops().size());
        crops.addAll(Area.of(2, 2, 6, 6).cells().toList());
        Harvest harvest = Harvest.choose(crops);
        assertEquals(8, harvest.crops().size());
        assertTrue(harvest.crops().stream().allMatch(p -> Math.hypot(p.x() - harvest.stand().x(), p.z() - harvest.stand().z()) <= 3));
    }
}
