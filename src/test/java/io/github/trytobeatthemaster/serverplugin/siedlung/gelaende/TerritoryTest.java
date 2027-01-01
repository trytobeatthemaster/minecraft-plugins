package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Place;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.TownPlan;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Sites;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TerritoryTest {

    @TempDir
    private Path folder;

    private Territory territory(Territory.Saved saved) {
        Town town = new Town("ort", "Ort", "world", Sample.LAYOUT.bellX(), Sample.LAYOUT.bellZ(), Style.RAUREIFHAFEN, folder);
        return new Territory(town, Sample.LAYOUT, new Plots(town.x(), town.z(), Catalog.standard(), TownPlan.NONE, new Allotment()), saved);
    }

    @Test
    void nothingGoesBeforeTheGroundIsKnown() throws IOException {
        Territory territory = territory(Territory.read(folder));
        assertTrue(territory.terrain().closed(0, 0));
        assertEquals(0, territory.field.share());
    }

    @Test
    void theRulesSeeTheGroundFromTheBell() {
        Territory territory = territory(new Territory.Saved(Sample.FIELD, new HashMap<>()));
        territory.use(territory.drawing().get());
        Place place = Sample.LAYOUT.places().getFirst();
        int x = place.area().minX() + 2 - Sample.LAYOUT.bellX();
        int z = place.area().minZ() + 2 - Sample.LAYOUT.bellZ();
        assertFalse(territory.terrain().closed(x, z));
        assertFalse(territory.terrain().kept(x, z));
        assertTrue(territory.terrain().kept(0, 0));
        assertEquals(Sample.FIELD.walk(place.area().minX() + 2, place.area().minZ() + 2), territory.terrain().height(x, z));
        assertTrue(territory.terrain().snowy());
        assertTrue(territory.terrain().closed(5000, 0));
        // Jemand zieht ein
        Prints prints = territory.prints.computeIfAbsent(Field.key(place.area().minX() >> 4, place.area().minZ() >> 4), any -> Prints.none());
        int homeX = place.area().minX() & ~15;
        int homeZ = place.area().minZ() & ~15;
        for (int i = 0; i < 16; i++) {
            prints.place(homeX + i, 70, homeZ + 8, i == 0);
        }
        territory.use(territory.drawing().get());
        assertTrue(territory.terrain().closed(homeX + 3 - Sample.LAYOUT.bellX(), homeZ + 2 - Sample.LAYOUT.bellZ()));
    }

    @Test
    void whatACrewTakesAwayIsForgotten() {
        Prints prints = Prints.none();
        for (int y = 60; y < 90; y++) {
            prints.place(5, y, 6, true);
            prints.place(4, y, 6, true);
        }
        prints.clear(5, 6);
        Prints beside = Prints.none();
        for (int y = 60; y < 90; y++) {
            beside.place(4, y, 6, true);
        }
        assertTrue(prints.same(beside));
    }

    @Test
    void everythingSurvivesTheDisk() throws IOException {
        Territory territory = territory(new Territory.Saved(Sample.FIELD, new HashMap<>()));
        Prints prints = Prints.none();
        prints.place(5, 70, 6, true);
        territory.prints.put(Field.key(-3, 7), prints);
        territory.use(territory.drawing().get());
        territory.saving().run();
        territory.savingPlots().run();
        Territory.Saved saved = Territory.read(folder);
        assertEquals(1, saved.prints().size());
        assertTrue(saved.prints().get(Field.key(-3, 7)).same(prints));
        assertEquals(territory.field.area(), territory(saved).field.area());
        assertEquals(territory.plots.allotment().write(), Allotment.read(Files.readString(folder.resolve(Territory.PLOTS_FILE))).write());
        Files.write(folder.resolve(Territory.FIELD_FILE), new byte[] {1, 2, 3});
        assertThrows(IOException.class, () -> Territory.read(folder));
    }

    @Test
    void bothSitesStayClearOfTheWholePlan() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Sample.isInvented());
        Territory territory = territory(new Territory.Saved(Sample.FIELD, new HashMap<>()));
        territory.use(territory.drawing().get());
        Area pit = find(territory, Sites.Kind.PIT, null);
        Area grove = find(territory, Sites.Kind.GROVE, pit);
        assertFalse(pit.grown(6).meets(grove));
        assertEquals(pit.minX() >> 4, pit.maxX() >> 4);
        assertEquals(pit.minZ() >> 4, pit.maxZ() >> 4);
        Chart chart = territory.plots.chart().orElseThrow();
        for (Area site : java.util.List.of(pit.grown(6), grove.grown(4))) {
            assertFalse(chart.isPlanned(site));
            assertFalse(chart.crossesWay(site));
            assertFalse(territory.layout.reserved().stream().anyMatch(site::meets));
            assertFalse(territory.layout.places().stream().anyMatch(place -> place.area().meets(site)));
            assertFalse(territory.layout.streets().stream().flatMap(street -> street.cells().stream())
                .anyMatch(point -> site.has(point.x(), point.z())));
        }
    }

    @Test
    void noHousesOnTheGrove() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Sample.isInvented());
        Territory territory = territory(new Territory.Saved(Sample.FIELD, new HashMap<>()));
        territory.use(territory.drawing().get());
        Area grove = find(territory, Sites.Kind.GROVE, null);
        assertTrue(territory.plots.chart().orElseThrow().obstacle(grove, false).isEmpty());
        assertTrue(territory.keep(java.util.List.of(grove)));
        assertFalse(territory.keep(java.util.List.of(grove)));
        territory.use(territory.drawing().get());
        assertFalse(territory.plots.chart().orElseThrow().obstacle(grove, false).isEmpty());
        assertTrue(grove.cells().allMatch(cell -> territory.free(cell.x(), cell.z(), 4)));
    }

    private static Area find(Territory territory, Sites.Kind kind, Area other) {
        Sites sites = new Sites(kind, territory.town.x(), territory.town.z());
        for (int i = 0; i < 200_000; i++) {
            Area chosen = sites.next(territory::free, other);
            if (chosen != null) {
                return chosen;
            }
        }
        throw new AssertionError("Kein Platz für " + kind);
    }
}
