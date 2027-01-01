package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung.Instructions;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Bauten mit eigener Anleitung. */
class SmallDraftsmanTest {

    private static final SmallDraftsman SMALL = new SmallDraftsman();
    private static final int VISIBLE = 8;
    private static final Set<String> AT_THE_SHORE = Set.of("steg", "werft", "kaimauer", "hafenkran", "mole");
    /** Ab einer gewissen Größe wird aus diesen Bauten etwas Eigenes. */
    private static final Map<String, int[]> GRAND = Map.of("steg", new int[] {12, 28}, "werft", new int[] {20, 20}, "markt", new int[] {27, 19},
        "kaimauer", new int[] {27, 11}, "hafenkran", new int[] {13, 15}, "mole", new int[] {5, 24}, "wallstueck", new int[] {30, 5},
        "innenhof", new int[] {15, 13});

    private static List<Parcel> parcels(String work, Instructions.Entry entry) {
        int more = work.equals("steg") ? 0 : 3;
        int[] grand = GRAND.getOrDefault(work, new int[] {entry.width(), entry.depth() + 2});
        return Arrays.stream(Side.values()).flatMap(street -> Stream.of(Places.parcel(entry.width(), entry.depth(), street),
            Places.parcel(entry.width() + more, entry.depth() + 4, street), Places.parcel(grand[0], grand[1], street))).toList();
    }

    private static List<Site> sites(String work, Parcel parcel) {
        if (AT_THE_SHORE.contains(work)) {
            return List.of(Places.shore(parcel, 2), Places.shore(parcel, 9));
        }
        return List.of(Places.flat(parcel), Places.site(parcel, (x, z) -> Math.floorDiv(x, 4)), Places.site(parcel, (x, z) -> (x * 7 + z * 5) % 2));
    }

    @Test
    void theCatalogKnowsEveryInstruction() {
        Instructions.all().forEach((id, entry) -> {
            Work work = Catalog.standard().find(id).orElseThrow(() -> new AssertionError(id + " steht nicht im Katalog"));
            assertEquals(work.stages().size(), entry.stages(), id);
        });
        assertFalse(SMALL.draws("burg"));
    }

    @Test
    void everyStageIsVisibleAndStaysOnItsPlot() {
        Set<String> faults = new LinkedHashSet<>();
        Instructions.all().forEach((work, entry) -> {
            for (Parcel parcel : parcels(work, entry)) {
                Tract tract = new Tract(parcel);
                for (Site site : sites(work, parcel)) {
                    Drawing last = null;
                    for (int stage = 1; stage <= entry.stages(); stage++) {
                        String name = work + " Stufe " + stage + " auf " + parcel;
                        var drawn = SMALL.draw(Places.order(work, stage, false, parcel, 11), site).orElseThrow(() -> new AssertionError(name));
                        Drawing next = drawn.drawing();
                        assertFalse(next.blocks().isEmpty(), name);
                        next.blocks().keySet().stream().filter(pos -> !tract.owns(pos.x(), pos.z())).forEach(pos ->
                            faults.add(name + " ragt hinaus: " + pos));
                        if (last != null) {
                            Drawing old = last;
                            Rework rework = Rework.between(column -> old, next, List.of(old));
                            if (rework.touched().size() < VISIBLE) {
                                faults.add(name + " ändert nur " + rework.touched().size() + " Blöcke");
                            }
                            if (rework.removed().size() > last.blocks().size() / 2) {
                                faults.add(name + " reißt mehr ab, als es stehen lässt");
                            }
                        }
                        check(name, next, drawn.furnishing(), faults);
                        last = next;
                    }
                }
            }
        });
        assertTrue(faults.isEmpty(), () -> faults.size() + " Fehler\n" + String.join("\n", faults));
    }

    /** Wo jemand arbeiten soll, muss etwas stehen, und nichts darf in der Luft hängen. */
    private static void check(String name, Drawing drawing, Furnishing rooms, Set<String> faults) {
        Map<Pos, String> blocks = drawing.blocks();
        rooms.workplaces().stream().filter(pos -> !blocks.containsKey(pos)).forEach(pos -> faults.add(name + ": kein Arbeitsplatz bei " + pos));
        rooms.stores().stream().filter(pos -> !blocks.getOrDefault(pos, "").startsWith("barrel")).forEach(pos ->
            faults.add(name + ": kein Fass bei " + pos));
        if (rooms.door() != null && !blocks.getOrDefault(rooms.door(), "").contains("_door")) {
            faults.add(name + ": keine Tür bei " + rooms.door());
        }
        blocks.forEach((pos, state) -> {
            Pos hold = Ruin.hold(pos, state);
            if (hold != null && !blocks.containsKey(hold) && drawing.level(hold.x(), hold.z()) < hold.y()) {
                faults.add(name + ": " + state + " hängt in der Luft bei " + pos);
            }
        });
    }

    @Test
    void tooSmallMeansNoPlan() {
        Parcel parcel = Places.parcel(8, 8, Side.SOUTH);
        assertTrue(SMALL.draw(Places.order("markt", 1, false, parcel, 1), Places.flat(parcel)).isEmpty());
    }
}
