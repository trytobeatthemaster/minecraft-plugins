package io.github.trytobeatthemaster.serverplugin.hausbau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Häuser mit Hinterzimmer. Mit -Dhaeuser=1000 oder mehr auch als Dauerlauf. */
class DenHouseTest {

    private static final int HOUSES = Math.max(HouseTest.HOUSES, 60);
    private static final List<Purpose> SUITED = List.of(Purpose.GASTHAUS, Purpose.LADEN, Purpose.LAGER, Purpose.HAFENHAUS);
    /** Woran ein Dorfbewohner arbeiten oder schlafen will. */
    private static final Pattern CLAIMED = Pattern.compile("(barrel|composter|smoker|blast_furnace|cartography_table|brewing_stand|cauldron"
        + "|lectern|loom|stonecutter|smithing_table|grindstone|fletching_table|bell|.*_bed)(\\[.*)?");

    /** Abwechselnd auf den Maßen von /haus und auf irgendeinem Grundstück. */
    private static Commission commission(int number) {
        Purpose purpose = SUITED.get(number % 4);
        int wealth = 3 + number / 4 % 3;
        Site site = number % 8 < 4 ? HouseTest.standard(purpose, wealth) : HouseTest.commission(number).site();
        return new Commission(site, purpose, Style.values()[number / 12 % 6], wealth, 1 + number * 7 % 5, number, number % 3 == 0).den(true);
    }

    @Test
    void housesWithABackRoomKeepTheRules() {
        int dens = 0;
        int cellars = 0;
        int lots = 0;
        List<String> faults = new ArrayList<>();
        for (int i = 0; i < HOUSES; i++) {
            House house = House.plan(commission(i)).orElse(null);
            if (house == null) {
                continue;
            }
            lots++;
            List<String> found = faults(house);
            if (!found.isEmpty() && faults.size() < 10) {
                faults.add("Nr. " + i + " " + house.order().style() + " " + house.order().purpose() + " Stufe " + house.order().stage() + " "
                    + house.layout.backRoom + ": " + found);
            }
            if (house.den().isPresent()) {
                dens++;
                cellars += house.layout.backRoom.body().kind() == Body.Kind.CELLAR ? 1 : 0;
                checkRoom(house, "Nr. " + i);
            }
        }
        assertTrue(faults.isEmpty(), () -> String.join("\n", faults));
        assertTrue(dens * 3 > lots * 2, "Nur " + dens + " von " + lots + " Häusern haben ihren Pokerraum");
        assertTrue(cellars * 5 > dens && (dens - cellars) * 10 > dens, cellars + " von " + dens + " Räumen liegen im Keller");
    }

    /** Was am Raum liegt: Verstöße, die dasselbe Haus auch ohne ihn hat, zählen hier nicht. */
    private static List<String> faults(House house) {
        List<String> found = HouseRules.check(house);
        return found.isEmpty() || !HouseRules.check(House.plan(house.order().den(false)).orElseThrow()).isEmpty() ? List.of() : found;
    }

    private static void checkRoom(House house, String name) {
        Den den = house.den().orElseThrow();
        Map<Pos, String> blocks = house.blocks();
        assertEquals(2, den.table().size(), name);
        assertEquals(4, den.seats().size(), name);
        den.table().forEach(pos -> assertTrue(blocks.get(pos).endsWith("_slab[type=bottom]") && den.contains(pos.x(), pos.y(), pos.z()), name));
        for (Pos seat : den.seats()) {
            assertTrue(blocks.get(seat).endsWith("_slab[type=bottom]"), name);
            assertTrue(den.contains(seat.x(), seat.y() + 1, seat.z()), name);
            for (int up = 1; up < 3; up++) {
                assertFalse(blocks.containsKey(new Pos(seat.x(), seat.y() + up, seat.z())), name + ": Über einem Platz ist etwas im Weg");
            }
        }
        // Niemand sieht von draußen hinein, und nichts lockt einen Bewohner zum Arbeiten oder Schlafen
        blocks.forEach((pos, block) -> {
            if (den.contains(pos.x(), pos.y(), pos.z())) {
                assertFalse(CLAIMED.matcher(block).matches(), name + ": " + block + " im Hinterzimmer");
            }
            boolean wall = pos.x() >= den.low().x() - 1 && pos.x() <= den.high().x() + 1 && pos.z() >= den.low().z() - 1 && pos.z() <= den.high().z() + 1
                && pos.y() >= den.low().y() && pos.y() <= den.high().y();
            assertFalse(wall && block.contains("_pane"), name + ": Fenster ins Hinterzimmer bei " + pos);
        });
        Stream.of(house.beds(), house.workplaces(), house.stores()).flatMap(List::stream)
            .forEach(pos -> assertFalse(den.contains(pos.x(), pos.y(), pos.z()), name));
        Pos door = Optional.ofNullable(house.layout.backRoom.door()).map(pos -> Blueprint.turn(pos.x(), pos.y(), pos.z(), house.order().site().turns())).orElse(null);
        assertTrue(door == null || blocks.get(door).contains("_door[") && !blocks.get(door).startsWith("iron"), name);
    }

    /**
     * Auf dem Testserver blieben Bewohner auf Teppichen neben der Kellertreppe und vor Türen mit dem Kopf hängen, auch auf
     * Stapeln mit Teppich darauf.
     */
    @Test
    void noCarpetIsInTheWay() {
        int checked = 0;
        for (int i = 0; i < 120; i++) {
            House house = House.plan(commission(i)).orElse(null);
            if (house == null || house.den().isEmpty()) {
                continue;
            }
            String name = "Nr. " + i;
            Grid grid = house.grid;
            Layout.Stairs stairs = house.layout.stairs;
            int floor = house.layout.main().floor();
            for (int step = 0; step < Body.STOREY && house.layout.has(Body.Kind.CELLAR); step++) {
                for (Side side : Side.values()) {
                    assertFalse(isCarpet(grid.get(stairs.x() + step * stairs.up().dx + side.dx, floor + 1, stairs.z() + step * stairs.up().dz + side.dz)), name);
                }
            }
            for (int cell = 0; cell < grid.length(); cell++) {
                String block = grid.at(cell);
                if (block == null || grid.phaseAt(cell) != Phase.EINRICHTUNG && !block.contains("_door[")) {
                    continue;
                }
                for (Side side : Side.values()) {
                    assertFalse(block.contains("_door[") && isCarpet(grid.get(grid.x(cell) + side.dx, grid.y(cell), grid.z(cell) + side.dz)), name);
                }
                assertFalse(isCarpet(block) && !Blocks.isFlatOnTop(grid.get(grid.x(cell), grid.y(cell) - 1, grid.z(cell))), name);
                assertFalse(isCarpet(block) && Blocks.name(grid.get(grid.x(cell), grid.y(cell) - 1, grid.z(cell))).endsWith("_wool"), name);
                checked++;
            }
        }
        assertTrue(checked > 1000);
    }

    private static boolean isCarpet(String block) {
        return block.endsWith("_carpet");
    }

    /** Sonst suchten die Spieler ihren Tisch nach dem Ausbau vergeblich. */
    @Test
    void theRoomStaysWhereItIsWhenTheHouseGrows() {
        int later = 0;
        for (int i = 0; i < Math.min(HOUSES, 200); i++) {
            House house = House.plan(commission(i).at(1)).orElse(null);
            Den den = null;
            while (house != null) {
                String name = "Nr. " + i + " Stufe " + house.order().stage();
                assertTrue(den == null || den.equals(house.den().orElse(null)), name);
                assertEquals(List.of(), faults(house), name);
                later += den == null && house.den().isPresent() && house.order().stage() > 1 ? 1 : 0;
                den = house.den().orElse(null);
                Optional<Extension> next = house.next();
                Den known = den;
                next.ifPresent(extension -> Stream.concat(extension.removed().stream(), extension.placed().stream()).forEach(step -> assertFalse(known != null
                    && (known.table().contains(step.pos()) || known.seats().contains(step.pos())), name + ": Beim Ausbau verschwindet der Tisch")));
                house = next.map(Extension::after).orElse(null);
            }
        }
        assertTrue(later > 0, "Kein Hinterzimmer kam mit einem Flügel dazu");
    }

    /** Ohne die Angabe im Auftrag und dort, wo keiner hineinpasst, bleibt alles, wie es war. */
    @Test
    void onlyOrderedRoomsAreBuilt() {
        for (int i = 0; i < 60; i++) {
            Commission order = commission(i);
            House plain = House.plan(order.den(false)).orElse(null);
            House with = House.plan(order).orElse(null);
            if (plain != null) {
                assertTrue(plain.den().isEmpty() && plain.layout.backRoom == null);
                assertEquals(House.plan(new Commission(order.site(), order.purpose(), order.style(), order.wealth(), order.stage(), order.seed(), order.festive()))
                    .orElseThrow().blocks(), plain.blocks());
                assertTrue(with.den().isPresent() || with.blocks().equals(plain.blocks()), "Nr. " + i);
            }
        }
    }

    /** /haus sofort ... pokerraum ohne weitere Angaben soll fast immer gelingen. */
    @Test
    void theCommandNearlyAlwaysFindsRoom() {
        Map<Purpose, Integer> found = new HashMap<>();
        for (Purpose purpose : SUITED) {
            for (int i = 0; i < 60; i++) {
                Commission order = new Commission(HouseTest.standard(purpose, 3), purpose, Style.values()[i % 6], 3, 3, i * 31L).den(true);
                found.merge(purpose, House.plan(order).orElseThrow().den().isPresent() ? 1 : 0, Integer::sum);
            }
        }
        assertTrue(found.values().stream().allMatch(count -> count >= 48), "Von je 60: " + found);
    }
}
