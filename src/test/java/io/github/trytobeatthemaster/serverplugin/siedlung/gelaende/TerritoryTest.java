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
}
