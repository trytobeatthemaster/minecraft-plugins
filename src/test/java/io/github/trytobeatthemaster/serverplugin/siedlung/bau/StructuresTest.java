package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Blocks;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman.Order;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

/** Kai, Markt und Wehr: Kommt man überall hin, wo man hin soll? Die Straße liegt in diesen Proben immer im Süden. */
class StructuresTest {

    private static final SmallDraftsman SMALL = new SmallDraftsman();
    private static final int WATER = -4;
    private static final List<String> BUILT = List.of("kaimauer", "hafenkran", "mole", "netzplatz", "wachfeuer", "landtor", "wallstueck", "wehrturm",
        "innenhof");

    /** Ein fertiger Bau mit dem Boden ringsum, zum Ablaufen. */
    private record Walk(Map<Pos, String> blocks, Map<Pos, Drawing.Column> levels, IntBinaryOperator land, Parcel parcel) {

        private String at(int x, int y, int z) {
            String state = blocks.get(new Pos(x, y, z));
            if (state != null) {
                return state;
            }
            Drawing.Column column = levels.get(new Pos(x, 0, z));
            int ground = column != null && column.fills() ? column.level() : land.applyAsInt(x, z);
            return y <= ground ? "stone" : land.applyAsInt(x, z) < -1 && y < 0 ? "water" : "air";
        }

        private static boolean isOpen(String state) {
            String name = Blocks.name(state);
            return name.equals("air") || name.equals("ladder") || Blocks.isPassable(state) || name.endsWith("_carpet") || name.equals("snow")
                || name.equals("pale_hanging_moss") || name.endsWith("lantern") || name.equals("iron_chain");
        }

        private boolean stands(int x, int y, int z) {
            String below = at(x, y - 1, z);
            return isOpen(at(x, y, z)) && isOpen(at(x, y + 1, z)) && !isOpen(below) && !below.equals("water") && !below.contains("fence")
                && !below.contains("_wall");
        }

        /** Alle Stellen für die Füße, die man von hier aus mit höchstens einem Block Höhenunterschied je Schritt erreicht. */
        Set<Pos> from(int x, int z) {
            return from(x, z, 2);
        }

        /** beside: So weit neben das Grundstück darf der Weg führen. 0 heißt, an den Enden geht es nicht außen herum. */
        Set<Pos> from(int x, int z, int beside) {
            Set<Pos> seen = new HashSet<>();
            Deque<Pos> open = new ArrayDeque<>();
            for (int y = 6; y > -3 && open.isEmpty(); y--) {
                if (stands(x, y, z)) {
                    open.add(new Pos(x, y, z));
                }
            }
            while (!open.isEmpty()) {
                Pos at = open.poll();
                if (!seen.add(at)) {
                    continue;
                }
                for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nx = at.x() + step[0];
                    int nz = at.z() + step[1];
                    for (int y = at.y() - 1; y <= at.y() + 1; y++) {
                        if (nx >= parcel.minX() - beside && nx <= parcel.maxX() + beside && nz >= parcel.minZ() - 2 && nz <= parcel.maxZ() + 2 && stands(nx, y, nz)) {
                            open.add(new Pos(nx, y, nz));
                        }
                    }
                }
            }
            return seen;
        }
    }

    private static Walk walk(String work, int stage, int width, int depth, IntBinaryOperator land, List<Parcel.Way> ways) {
        Parcel plain = Places.parcel(width, depth, Side.SOUTH);
        Parcel parcel = new Parcel(1, 0, 0, width, depth, Side.SOUTH, 64, List.of(), null, ways, null);
        Site site = Places.site(plain, land);
        Drawn drawn = SMALL.draw(Places.order(work, stage, false, parcel, 5), site).orElseThrow();
        return new Walk(drawn.drawing().blocks(), drawn.drawing().ground(), land, parcel);
    }

    private static IntBinaryOperator shore(int from) {
        return (x, z) -> z >= from ? 0 : WATER;
    }

    private static List<Parcel.Way> lane(int x1, int x2, int depth) {
        List<Parcel.Way> ways = new ArrayList<>();
        for (int x = x1; x <= x2; x++) {
            for (int z = -depth; z <= depth; z++) {
                ways.add(new Parcel.Way(x, z));
            }
        }
        return ways;
    }

    @Test
    void whoFallsOffTheQuayClimbsOut() {
        Walk quay = walk("kaimauer", 1, 27, 11, shore(3), List.of());
        long down = quay.blocks.entrySet().stream().filter(entry -> entry.getKey().y() == -1 && entry.getValue().contains("waterlogged=true")).count();
        assertEquals(6, down, "zwei Treppen, je drei breit");
        Set<Pos> reached = quay.from(0, 7);
        assertTrue(reached.stream().anyMatch(pos -> pos.z() == quay.parcel.minZ() && pos.y() == 0), "Vom Pflaster führt die Treppe bis ans Wasser");
        for (int z = quay.parcel.minZ() + 2; z <= quay.parcel.maxZ(); z++) {
            assertTrue(reached.contains(new Pos(0, 1, z)), "Die Mitte bleibt frei, z = " + z);
        }
    }

    @Test
    void gatesNeverBlockTheRoad() {
        for (IntBinaryOperator land : List.<IntBinaryOperator>of((x, z) -> 0, (x, z) -> Math.floorDiv(z + 3, 4), (x, z) -> Math.floorDiv(x, 6))) {
            for (int stage = 1; stage <= 3; stage++) {
                Walk gate = walk("landtor", stage, 15, 7, land, lane(-2, 2, 6));
                for (int x = -2; x <= 2; x++) {
                    for (int z = gate.parcel.minZ(); z <= gate.parcel.maxZ(); z++) {
                        int ground = land.applyAsInt(x, z);
                        assertFalse(gate.blocks.containsKey(new Pos(x, ground, z)), "Auf der Straße liegt nichts");
                        for (int y = ground + 1; y <= ground + 3; y++) {
                            assertFalse(gate.blocks.containsKey(new Pos(x, y, z)), "Stufe " + stage + " versperrt " + x + " " + y + " " + z);
                        }
                    }
                }
                assertTrue(gate.from(0, 5).stream().anyMatch(pos -> pos.z() < gate.parcel.minZ()));
            }
        }
    }

    @Test
    void wallsKeepRoadsOpenToo() {
        Walk wall = walk("wallstueck", 3, 20, 5, (x, z) -> 0, lane(3, 6, 5));
        for (int y = 0; y <= 4; y++) {
            for (int x = 3; x <= 6; x++) {
                assertFalse(wall.blocks.containsKey(new Pos(x, y, 0)));
            }
        }
    }

    /** Auch am Hang kommt man die Treppe hinauf und bis an beide Enden. */
    @Test
    void theWallWalkIsReachable() {
        for (IntBinaryOperator land : List.<IntBinaryOperator>of((x, z) -> 0, (x, z) -> Math.floorDiv(x, 7), (x, z) -> Math.floorDiv(x + z, 5),
            (x, z) -> x > 3 ? 3 : 0)) {
            for (int width : new int[] {16, 21, 30}) {
                for (int stage = 2; stage <= 3; stage++) {
                    Walk wall = walk("wallstueck", stage, width, 5, land, List.of());
                    Set<Pos> reached = wall.from(wall.parcel.minX() + width / 2, 3);
                    for (int x : new int[] {wall.parcel.minX(), wall.parcel.maxX()}) {
                        int ground = Math.max(land.applyAsInt(x, 0), land.applyAsInt(x, 1));
                        assertTrue(reached.stream().anyMatch(pos -> pos.x() == x && pos.z() == 0 && pos.y() >= ground + 4),
                            "Breite " + width + ", Stufe " + stage + ", Ende " + x);
                    }
                }
            }
        }
    }

    @Test
    void longWallsHaveAPostern() {
        for (int stage = 1; stage <= 3; stage++) {
            Walk wall = walk("wallstueck", stage, 30, 5, (x, z) -> 0, List.of());
            assertTrue(wall.from(0, 4, 0).stream().anyMatch(pos -> pos.z() < wall.parcel.minZ()), "Stufe " + stage);
            Walk closed = walk("wallstueck", stage, 20, 5, (x, z) -> 0, List.of());
            Set<Pos> inside = closed.from(0, 2, 0);
            assertTrue(inside.stream().filter(pos -> pos.y() <= 2).noneMatch(pos -> pos.z() < -1), "Stufe " + stage);
        }
    }

    @Test
    void theGrandPierLeadsAboardAShip() {
        for (int stage = 1; stage <= 3; stage++) {
            Walk pier = walk("steg", stage, 12, 28, shore(14), List.of());
            Set<Pos> reached = pier.from(4, 14);
            int end = pier.parcel.minZ() + 2;
            assertEquals(stage >= 2, reached.stream().anyMatch(pos -> pos.z() == end), "Stufe " + stage);
            assertEquals(stage >= 2, reached.stream().anyMatch(pos -> pos.x() == pier.parcel.minX() + 3 && pos.z() < 0), "Stufe " + stage + ", an Deck");
        }
    }

    @Test
    void theMoleCanBeWalkedToItsEnd() {
        Walk mole = walk("mole", 1, 5, 24, shore(11), List.of());
        assertTrue(mole.from(0, 12).contains(new Pos(0, 1, mole.parcel.minZ())));
    }

    /** Auf dem großen Markt liegt das Pflaster bis zum Rand, und vor jeder Bude kann man stehen. */
    @Test
    void theSquareIsOpenOnAllSides() {
        for (IntBinaryOperator land : List.<IntBinaryOperator>of((x, z) -> 0, (x, z) -> x < -3 ? 1 : 0, (x, z) -> z < -8 ? 2 : z < 2 ? 1 : 0)) {
            for (int stage = 1; stage <= 3; stage++) {
                Walk market = walk("markt", stage, 27, 19, land, List.of());
                Set<Pos> reached = market.from(0, 10);
                for (int[] end : new int[][] {{0, market.parcel.maxZ() + 1}, {market.parcel.minX() - 1, 5}, {market.parcel.maxX() + 1, -4}}) {
                    assertTrue(reached.stream().anyMatch(pos -> pos.x() == end[0] && pos.z() == end[1]), "Stufe " + stage);
                }
            }
        }
    }

    /** In jedem Ort lässt sich alles bauen, und nirgends steckt etwas, das sich jeden Tag zu holen lohnt. */
    @Test
    void everyStyleCanUseThem() {
        List<String> all = new ArrayList<>(BUILT);
        all.addAll(List.of("steg", "markt", "werft", "laternenturm"));
        for (Style style : Style.values()) {
            for (String work : all) {
                int width = work.equals("steg") ? 12 : work.equals("markt") ? 27 : work.equals("wallstueck") ? 30 : 20;
                Parcel parcel = Places.parcel(width, 28, Side.EAST);
                Order order = new Order(Places.town(style), work, 9, false, parcel, 3);
                Drawn drawn = SMALL.draw(order, Places.shore(parcel, 12)).orElseThrow();
                drawn.drawing().blocks().values().forEach(state -> assertFalse(
                    Blocks.name(state).matches("(gold|iron|diamond|emerald|lapis|redstone|copper|netherite)_block|cake|anvil|bell|ancient_debris"), work + ": " + state));
            }
        }
    }

    /** Ein Pfosten unter einer Laterne bleibt ein Pfosten, in einer Reihe verbinden sich die Mauern. */
    @Test
    void stoneWallsKnowTheirNeighbours() {
        Walk mole = walk("mole", 1, 5, 24, shore(11), List.of());
        List<String> walls = mole.blocks.values().stream().filter(state -> Blocks.name(state).endsWith("_wall")).toList();
        assertFalse(walls.isEmpty());
        assertTrue(walls.stream().allMatch(state -> state.contains("up=true") && state.contains("north=")), walls.toString());
    }
}
