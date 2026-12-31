package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Blocks;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman.Order;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Häuser aus dem Hausgenerator, in den Stufen des Regelwerks. */
class HouseDraftsmanTest {

    /** So viele Blöcke müssen sich mindestens ändern, sonst fällt eine Stufe niemandem auf. */
    private static final int VISIBLE = 8;
    private static final Catalog CATALOG = Catalog.standard();
    private static final HouseDraftsman HOUSES = new HouseDraftsman(CATALOG);
    private static final List<int[]> SIZES = List.of(new int[] {7, 9}, new int[] {8, 9}, new int[] {9, 7}, new int[] {9, 9},
        new int[] {11, 10}, new int[] {13, 11});

    private static long difference(Drawing one, Drawing other) {
        return one.blocks().entrySet().stream().filter(entry -> !entry.getValue().equals(other.blocks().get(entry.getKey()))).count()
            + other.blocks().keySet().stream().filter(pos -> !one.blocks().containsKey(pos)).count();
    }

    @Test
    void everyStageIsVisible() {
        List<Work> works = CATALOG.all().stream().filter(work -> HOUSES.draws(work.id())).toList();
        assertTrue(works.size() > 5);
        List<String> faults = new ArrayList<>();
        for (Work work : works) {
            int built = 0;
            for (int[] size : SIZES) {
                for (long seed = 1; seed <= 3; seed++) {
                    Parcel parcel = Places.parcel(size[0], size[1], Side.values()[(int) (seed % 4)]);
                    Site site = Places.flat(parcel);
                    long chosen = HOUSES.choose(Places.order(work.id(), 1, false, parcel, seed), site, List.of());
                    Drawing last = null;
                    for (int stage = 1; stage <= work.stages().size(); stage++) {
                        var drawn = HOUSES.draw(Places.order(work.id(), stage, false, parcel, chosen), site);
                        if (drawn.isEmpty()) {
                            break;
                        }
                        built++;
                        Drawing next = drawn.get().drawing();
                        if (last != null) {
                            long changed = difference(last, next);
                            if (changed < VISIBLE) {
                                faults.add(work.id() + " " + size[0] + "x" + size[1] + " Seed " + seed + ": Stufe " + stage + " ändert nur "
                                    + changed + " Blöcke");
                            }
                        }
                        last = next;
                    }
                }
            }
            assertTrue(built > 0, work.id() + " passt nirgends");
        }
        assertTrue(faults.isEmpty(), () -> faults.size() + " Fehler\n" + String.join("\n", faults));
    }

    @Test
    void theSameOrderGivesTheSameHouse() {
        Parcel parcel = Places.parcel(11, 10, Side.WEST);
        Order order = Places.order("haus", 2, false, parcel, 5);
        assertEquals(HOUSES.draw(order, Places.flat(parcel)).orElseThrow().drawing().blocks(),
            HOUSES.draw(order, Places.flat(parcel)).orElseThrow().drawing().blocks());
    }

    /** Der Stadtentwurf darf ein anderes Aussehen verlangen, etwa ein Lager als Hafenhaus. */
    @Test
    void theDraftDecidesOnTheLook() {
        Parcel parcel = Places.parcel(11, 10, Side.SOUTH);
        Order usual = Places.order("lager", 1, false, parcel, 5);
        Order wished = new Order(usual.town(), "lager", 1, false, parcel, 5, "hafenhaus");
        assertNotEquals(HOUSES.draw(usual, Places.flat(parcel)).orElseThrow().drawing().blocks(),
            HOUSES.draw(wished, Places.flat(parcel)).orElseThrow().drawing().blocks());
        assertFalse(HOUSES.draws("steg"));
    }

    @Test
    void ruinsStandButNobodyCanLiveThere() {
        for (long seed = 1; seed <= 40; seed++) {
            Parcel parcel = Places.parcel(11, 10, Side.SOUTH);
            var whole = HOUSES.draw(Places.order("haus", 1, false, parcel, seed), Places.flat(parcel));
            if (whole.isEmpty()) {
                continue;
            }
            var ruin = HOUSES.draw(Places.order("haus", 1, true, parcel, seed), Places.flat(parcel)).orElseThrow();
            assertTrue(ruin.furnishing().isEmpty());
            Drawing old = whole.get().drawing();
            Drawing now = ruin.drawing();
            assertTrue(difference(old, now) > 25, "Verfall fällt nicht auf, Seed " + seed);
            assertTrue(now.blocks().size() > old.blocks().size() * 0.7, "Zu viel fehlt, Seed " + seed);
            now.blocks().forEach((pos, state) -> {
                assertFalse(state.contains("_bed") || state.contains("lantern") || state.contains("lit=true"), state);
                Pos hold = Ruin.hold(pos, state);
                if (hold != null && old.blocks().containsKey(hold)) {
                    assertTrue(now.blocks().containsKey(hold), () -> state + " hängt in der Luft bei " + pos);
                }
            });
            // Tragendes bleibt: Jeder Balken steht noch
            old.blocks().forEach((pos, state) -> {
                if (Blocks.name(state).endsWith("_log")) {
                    assertEquals(state, now.blocks().get(pos));
                }
            });
        }
    }
}
