package io.github.trytobeatthemaster.serverplugin.hausbau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Garden.Place;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GardenTest {

    private static final List<Style> ROWS = List.of(Style.RAUREIFHAFEN, Style.HOHENLICHT, Style.NEUNFADEN, Style.KANALHAFEN);
    /** Was nachwächst oder sich füllt. Ein Garten ist keine Farm. */
    private static final String YIELD = ".*(farmland|wheat|carrots|potatoes|beetroots|berr|pumpkin|melon|hay_block|cactus|sugar_cane|bamboo|sapling|mushroom|bee_nest"
        + "|honeycomb|cocoa|vine|kelp|composter).*|water.*";
    /** Solche Blöcke gäben einem Bewohner einen Beruf oder ein Bett. */
    private static final String WORK = ".*(barrel|composter|cauldron|lectern|loom|smoker|furnace|stonecutter|grindstone|_table|brewing_stand|_bed|chest|bell)";

    private static Commission commission(long seed) {
        Random random = new Random(seed * 31 + 5);
        return HouseTest.commission(seed).garden(new Garden(Place.values()[1 + random.nextInt(3)], 4 + random.nextInt(5)));
    }

    /** Ein Platz aus dem Stadtplan: Haus auf dem vorderen Rest, dahinter der Garten. */
    private static Site lot(int width, int depth, boolean row, int garden) {
        return new Site(Math.max(width, depth) / 2 + 1, Side.SOUTH, new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return x >= -(width / 2) && x < width - width / 2 && z >= -(depth / 2) && z < depth - depth / 2;
            }

            @Override
            public boolean neighbour(int x, int z) {
                return row && !owns(x, z) && z >= -(depth / 2) + garden && z < depth - depth / 2;
            }
        });
    }

    @Test
    void housesWithGardensKeepTheRules() {
        List<String> faults = new ArrayList<>();
        Map<String, Integer> kinds = new HashMap<>();
        int built = 0;
        int gardens = 0;
        for (long seed = 0; seed < HouseTest.HOUSES; seed++) {
            House house = House.plan(commission(seed)).orElse(null);
            if (house == null) {
                continue;
            }
            built++;
            gardens += house.gardenColumns().isEmpty() ? 0 : 1;
            List<String> found = HouseRules.check(house);
            found.stream().map(fault -> fault.replaceAll(" bei .*", "")).distinct().forEach(kind -> kinds.merge(kind, 1, Integer::sum));
            if (!found.isEmpty() && faults.size() < 15) {
                faults.add("Nr. " + seed + " " + house.order().style() + " " + house.order().garden() + ": " + found);
            }
        }
        int share = 100 * gardens / built;
        assertTrue(faults.isEmpty(), () -> kinds + "\n" + String.join("\n", faults));
        assertTrue(share >= 60, "Nur " + share + " % haben ihren Garten");
    }

    /** Kleine Plätze in der Stadt, einzeln und Wand an Wand. */
    @Test
    void narrowLotsGetHouseAndGarden() {
        int[][] sizes = {{8, 15, 5}, {7, 15, 5}, {9, 14, 4}, {10, 13, 4}, {10, 12, 4}, {9, 12, 4}, {10, 15, 5}};
        for (int[] size : sizes) {
            for (boolean row : new boolean[] {false, true}) {
                for (Style style : ROWS) {
                    for (long seed = 0; seed < 8; seed++) {
                        Commission order = new Commission(lot(size[0], size[1], row, size[2]), Purpose.WOHNHAUS, style, 1 + (int) seed % 3, 1 + (int) seed % 5, seed)
                            .garden(Garden.behind(size[2]));
                        String name = size[0] + "x" + size[1] + (row ? " in der Zeile, " : ", ") + style + " Nr. " + seed;
                        House house = House.plan(order).orElseThrow(() -> new AssertionError(name + ": kein Haus"));
                        assertEquals(List.of(), HouseRules.check(house), name);
                        assertEquals(size[0] * size[2], house.gardenColumns().size(), name + " hat keinen Garten");
                        int edge = -(size[1] / 2) + size[2];
                        assertTrue(house.gardenColumns().stream().allMatch(pos -> pos.z() < edge), name);
                        assertTrue(house.layout.future.stream().allMatch(body -> body.ground().z1() > edge), name + " steht im Garten");
                    }
                }
            }
        }
    }

    /** Ausbauen, Schmücken und Abschmücken lassen den Garten ganz in Ruhe. */
    @Test
    void gardensStayTheSameOnEveryStage() {
        int compared = 0;
        for (long seed = 0; seed < Math.clamp(HouseTest.HOUSES / 5, 30, 200); seed++) {
            House house = House.plan(commission(seed).at(1).festive(false)).orElse(null);
            if (house == null || house.gardenColumns().isEmpty()) {
                continue;
            }
            Set<Pos> garden = house.gardenColumns();
            Map<Pos, String> blocks = in(garden, house);
            for (Extension next = house.next().orElse(null); next != null; next = next.after().next().orElse(null)) {
                check(seed, garden, blocks, next);
                compared++;
            }
            check(seed, garden, blocks, house.festive(true).orElseThrow());
        }
        assertTrue(compared > 20, "Nur " + compared + " Ausbauten verglichen");
    }

    private static void check(long seed, Set<Pos> garden, Map<Pos, String> blocks, Extension extension) {
        assertEquals(garden, extension.after().gardenColumns(), "Nr. " + seed);
        assertEquals(blocks, in(garden, extension.after()), "Nr. " + seed);
        for (House.Step step : extension.removed()) {
            assertTrue(!garden.contains(column(step.pos())), "Nr. " + seed + " reißt den Garten auf: " + step);
        }
        assertTrue(extension.plan().columns().stream().noneMatch(pos -> garden.contains(column(pos))), "Nr. " + seed + " räumt im Garten");
    }

    private static Pos column(Pos pos) {
        return new Pos(pos.x(), 0, pos.z());
    }

    private static Map<Pos, String> in(Set<Pos> garden, House house) {
        return house.blocks().entrySet().stream().filter(entry -> garden.contains(column(entry.getKey())))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Test
    void gardensYieldNothingAndGiveNoJobs() {
        Set<String> names = new TreeSet<>();
        for (Style style : Style.values()) {
            for (Purpose purpose : Purpose.values()) {
                for (long seed = 0; seed < 6; seed++) {
                    Garden garden = new Garden(Place.values()[1 + (int) seed % 3], 7);
                    House house = House.plan(new Commission(Site.flat(21, 21), purpose, style, 1 + (int) seed % 5, 1, seed).garden(garden)).orElseThrow();
                    assertTrue(!house.gardenColumns().isEmpty(), style + " " + purpose + " Nr. " + seed + " ohne Garten");
                    Map<Pos, String> blocks = in(house.gardenColumns(), house);
                    blocks.values().forEach(block -> names.add(Blocks.name(block)));
                    blocks.forEach((pos, block) -> {
                        if (style.habit.plants.contains(block) && !block.startsWith("snow") && !block.endsWith("carpet") && !block.startsWith("leaf_litter")) {
                            String soil = blocks.getOrDefault(new Pos(pos.x(), pos.y() - 1, pos.z()), "");
                            assertTrue(Set.of("coarse_dirt", "podzol", "grass_block").contains(soil), block + " steht auf " + soil);
                        }
                    });
                }
            }
        }
        for (String name : names) {
            assertNotNull(Material.matchMaterial(name), name);
            assertTrue(!name.matches(YIELD) && !name.matches(WORK), name + " gehört nicht in einen Garten");
        }
        assertTrue(names.size() > 50, "Nur " + names);
    }

    /** Derselbe Auftrag, derselbe Garten, und gleich aus jeder Himmelsrichtung. */
    @Test
    void gardensTurnWithTheStreet() {
        for (Place place : List.of(Place.BEHIND, Place.LEFT, Place.RIGHT)) {
            Map<String, Integer> materials = null;
            for (Side street : Side.values()) {
                House house = House.plan(new Commission(new Site(11, street, (x, z) -> true), Purpose.WOHNHAUS, Style.NEUNFADEN, 4, 3, 9)
                    .garden(new Garden(place, 6))).orElseThrow();
                materials = materials == null ? house.materials() : materials;
                assertEquals(materials, house.materials());
                Side side = street.turn(switch (place) {
                    case BEHIND -> 2;
                    case LEFT -> 1;
                    default -> -1;
                });
                assertTrue(house.gardenColumns().stream().allMatch(pos -> pos.x() * side.dx + pos.z() * side.dz >= 6), place + " bei Straße im " + street);
            }
        }
    }

    @Test
    void lotsRememberTheirGarden(@TempDir Path folder) throws IOException {
        Lot lot = Lot.create(new Lot.Place(UUID.randomUUID(), 5, 64, 5, Side.EAST, 9, 8), Style.NEUNFADEN, Purpose.WOHNHAUS, 3, 7,
            new Lot.State(1, false), false);
        Path file = folder.resolve("haus.properties");
        for (Garden garden : List.of(Garden.NONE, Garden.behind(5), new Garden(Place.LEFT, 8), new Garden(Place.RIGHT, 4))) {
            lot.garden(garden).finished().write(file);
            Lot read = Lot.read(file);
            assertEquals(garden, read.garden());
            assertEquals(garden, read.rebuild(new Lot.State(2, false), true).commission(Site.flat(19, 17), read.now()).garden());
        }
        lot.write(file);
        assertTrue(Files.readString(file).lines().noneMatch(line -> line.startsWith("garten")), "Dateien von früher kennen keinen Garten");
    }

    /** Was /haus auslost, passt auf das Grundstück. */
    @Test
    void chosenGardensFit() {
        Set<Place> places = new HashSet<>();
        for (long seed = 0; seed < 60; seed++) {
            int width = 15 + 2 * (int) (seed % 5);
            int depth = Math.max(17, width);
            assertTrue(!Garden.choose(seed, width, depth, true).isNone());
            Garden garden = Garden.choose(seed, width, depth, false);
            places.add(garden.place());
            House house = House.plan(new Commission(Site.flat(width, depth), Purpose.WOHNHAUS, Style.FUENFLICHT, 2, 3, seed).garden(garden)).orElseThrow();
            assertEquals(garden.isNone(), house.gardenColumns().isEmpty(), "Nr. " + seed + " " + garden);
        }
        assertEquals(Set.of(Place.values()), places);
    }
}
