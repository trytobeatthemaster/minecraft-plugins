package io.github.trytobeatthemaster.serverplugin.hausbau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HouseTest {

    /** Dauerlauf nach Änderungen am Generator: gradle test -Dhaeuser=1000 oder mehr. */
    static final int HOUSES = Integer.getInteger("haeuser", 200);
    private static final int ENDURANCE = 1000;

    /** Beim gewöhnlichen Bauen reicht überall ein Teil der Häuser, sonst dauert es zu lange. */
    private static int some(int endurance, int least) {
        return Math.clamp((long) endurance * HOUSES / ENDURANCE, least, endurance);
    }

    static Commission commission(long seed) {
        return commission(seed, false);
    }

    private static Commission commission(long seed, boolean curbed) {
        Random random = new Random(seed * 7919);
        return new Commission(Lots.random(random, curbed), Purpose.values()[random.nextInt(Purpose.values().length)],
            Style.values()[random.nextInt(Style.values().length)], 1 + random.nextInt(5), 1 + random.nextInt(5), seed, random.nextInt(3) == 0);
    }

    @Test
    void everyHouseKeepsTheRules() {
        keepTheRules(false);
    }

    /** Die Straße liegt selten genau so hoch wie der Grund dahinter. Trotzdem kommt man von ihr aus in jedes Zimmer. */
    @Test
    void everyHouseIsReachedFromTheStreet() {
        keepTheRules(true);
    }

    private static void keepTheRules(boolean curbed) {
        List<String> faults = new ArrayList<>();
        Map<String, Integer> kinds = new HashMap<>();
        int built = 0;
        for (long seed = 0; seed < HOUSES; seed++) {
            var house = House.plan(commission(seed, curbed));
            if (house.isEmpty()) {
                continue;
            }
            built++;
            List<String> found = HouseRules.check(house.get());
            found.stream().map(fault -> fault.replaceAll(" bei .*", "")).distinct().forEach(kind -> kinds.merge(kind, 1, Integer::sum));
            if (!found.isEmpty() && faults.size() < 15) {
                Commission order = house.get().order();
                faults.add("Nr. " + seed + " " + order.style() + " " + order.purpose() + " Stufe " + order.stage() + " " + house.get().layout.bodies.stream()
                    .map(body -> body.kind() + "@" + body.side()).collect(Collectors.joining(",")) + ": " + found);
            }
        }
        assertTrue(faults.isEmpty(), () -> kinds + "\n" + String.join("\n", faults));
        assertTrue(built > HOUSES * 0.9, "Nur " + built + " Häuser hatten Platz");
    }

    /** Findet die Prüfung auch wirklich etwas? */
    @Test
    void rulesNoticeBrokenHouses() {
        expectFault("Undicht", house -> {
            Body main = house.layout.main();
            for (int y = main.top(); y < Grid.TOP; y++) {
                house.grid.clear(main.ground().x1() + main.ground().width() / 2, y, main.ground().z1() + 2);
            }
        });
        expectFault("Schwebt", house -> house.grid.put(0, 40, 0, "spruce_planks"));
        expectFault("Nicht erreichbar", house -> {
            Pos door = house.doors().getFirst();
            for (int x = -12; x <= 12; x++) {
                for (int y = door.y(); y < door.y() + 3; y++) {
                    house.grid.put(x, y, door.z(), "stone_bricks");
                }
            }
        });
        expectFault("Dunkel", house -> {
            for (int cell = 0; cell < house.grid.length(); cell++) {
                if (house.grid.at(cell) != null && Blocks.lightOf(house.grid.at(cell)) > 0) {
                    house.grid.replace(cell, "barrel[facing=up]");
                }
            }
        });
        expectFault("Verboten", house -> house.grid.put(0, 1, 0, "nether_bricks"));
        expectFault("Über der Grenze", house -> house.grid.put(house.grid.reach, 1, 0, "spruce_planks"));
    }

    private static void expectFault(String fault, Consumer<House> damage) {
        House house = House.plan(new Commission(Site.flat(23, 23), Purpose.WOHNHAUS, Style.RAUREIFHAFEN, 3, 3, 5)).orElseThrow();
        assertEquals(List.of(), HouseRules.check(house));
        damage.accept(house);
        List<String> found = HouseRules.check(house);
        assertTrue(found.stream().anyMatch(text -> text.startsWith(fault)), fault + " fehlt in " + found);
    }

    @Test
    void sameCommissionGivesTheSameHouse() {
        for (long seed = 0; seed < 50; seed++) {
            var one = House.plan(commission(seed));
            var two = House.plan(commission(seed));
            assertEquals(one.map(House::steps), two.map(House::steps));
        }
    }

    /** Ausbauen heißt anbauen und aufstocken: Was als Mauerwerk steht, bleibt fast ganz stehen. */
    @Test
    void housesGrowWithoutBeingTornDown() {
        int grown = 0;
        int houses = some(120, 24);
        for (long seed = 0; seed < houses; seed++) {
            House house = House.plan(commission(seed).at(1)).orElse(null);
            while (house != null) {
                var next = house.next();
                if (next.isEmpty()) {
                    break;
                }
                Extension extension = next.get();
                assertEquals(List.of(), HouseRules.check(extension.after()), "Nr. " + seed);
                assertTrue(extension.placed().size() >= 15, "Nr. " + seed + " baut kaum etwas an");
                long walls = house.steps().stream().filter(HouseTest::isStructure).count();
                long lost = extension.removed().stream().filter(HouseTest::isStructure).count();
                assertTrue(lost * 4 <= walls, "Nr. " + seed + " reißt " + lost + " von " + walls + " Blöcken ab");
                Map<Pos, String> blocks = new HashMap<>(house.blocks());
                extension.removed().forEach(step -> blocks.remove(step.pos()));
                extension.placed().forEach(step -> blocks.put(step.pos(), step.block()));
                assertEquals(extension.after().blocks(), blocks);
                house = extension.after();
                grown++;
            }
        }
        assertTrue(grown * 2 > houses * 5, "Nur " + grown + " Ausbauten");
    }

    private static boolean isStructure(House.Step step) {
        return step.phase() == Phase.FUNDAMENT || step.phase() == Phase.ROHBAU;
    }

    @Test
    void crewGetsEveryBlockOnce() {
        for (long seed = 0; seed < some(60, 20); seed++) {
            House house = House.plan(commission(seed)).orElse(null);
            if (house == null) {
                continue;
            }
            BuildPlan plan = house.plan();
            Map<Pos, String> built = new HashMap<>();
            plan.floorOrder().forEach(entry -> assertNull(built.put(entry.getKey(), entry.getValue())));
            plan.parts().forEach(part -> part.blocks.forEach((pos, block) -> assertNull(built.put(pos, block))));
            assertTrue(plan.routes().spots().size() > 10, "Nr. " + seed + ": Der Trupp kann nirgends stehen");
            assertEquals(house.blocks(), built);
            for (Pos pos : built.keySet()) {
                assertEquals(built.get(pos), plan.blockAt(pos));
                assertTrue(Math.max(Math.abs(pos.x()), Math.abs(pos.z())) <= plan.extent());
            }
        }
    }

    @Test
    void stepsFollowTheTrades() {
        House house = House.plan(commission(1)).orElseThrow();
        for (int i = 1; i < house.steps().size(); i++) {
            var before = house.steps().get(i - 1);
            var step = house.steps().get(i);
            int order = before.phase().compareTo(step.phase());
            assertTrue(order < 0 || order == 0 && before.pos().y() <= step.pos().y());
        }
    }

    @Test
    void everyBlockExistsInTheGame() {
        Set<String> names = new HashSet<>();
        for (long seed = 0; seed < some(300, 60); seed++) {
            House.plan(commission(seed)).ifPresent(house -> names.addAll(house.materials().keySet()));
        }
        for (String name : names) {
            assertNotNull(Material.matchMaterial(name), name);
        }
    }

    /** Dreht man das Grundstück, dreht sich dasselbe Haus mit. */
    @Test
    void streetDecidesWhereTheFrontIs() {
        for (Side street : Side.values()) {
            Site site = new Site(12, street, (x, z) -> true);
            House house = House.plan(new Commission(site, Purpose.WOHNHAUS, Style.RAUREIFHAFEN, 3, 3, 7)).orElseThrow();
            House south = House.plan(new Commission(Site.flat(25, 25), Purpose.WOHNHAUS, Style.RAUREIFHAFEN, 3, 3, 7)).orElseThrow();
            Pos door = house.doors().getFirst();
            assertTrue(door.x() * street.dx + door.z() * street.dz > 0, "Tür zur Straße im " + street);
            assertEquals(south.materials(), house.materials());
        }
    }

    @Test
    void rowHousesLeaveTheNeighbourAlone() {
        Site site = new Site(12, Side.SOUTH, new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return x >= -5 && x <= 5;
            }

            @Override
            public boolean neighbour(int x, int z) {
                return x == -6 || x == 6;
            }
        });
        int joined = 0;
        for (long seed = 0; seed < 40; seed++) {
            House house = House.plan(new Commission(site, Purpose.WOHNHAUS, Style.RAUREIFHAFEN, 3, 5, seed)).orElseThrow();
            assertEquals(List.of(), HouseRules.check(house), "Nr. " + seed);
            Area main = house.layout.main().ground();
            for (int x : new int[] {main.x1(), main.x2()}) {
                if (Math.abs(x) != 5) {
                    continue;
                }
                joined++;
                house.blocks().forEach((pos, block) -> assertTrue(pos.x() != x || !block.startsWith("glass"), "Fenster zum Nachbarn"));
            }
        }
        assertTrue(joined > 10, "Kaum ein Haus schließt an: " + joined);
    }

    @Test
    void housesInTheWaterStandOnPiles() {
        Site site = new Site(12, Side.SOUTH, new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return true;
            }

            @Override
            public boolean water(int x, int z) {
                return z < 6;
            }

            @Override
            public int height(int x, int z) {
                return z < 6 ? -5 : 0;
            }
        });
        House house = House.plan(new Commission(site, Purpose.HAFENHAUS, Style.RAUREIFHAFEN, 3, 3, 3)).orElseThrow();
        assertEquals(List.of(), HouseRules.check(house));
        assertTrue(house.blocks().entrySet().stream().filter(entry -> entry.getKey().y() == -4).count() >= 6);
        assertTrue(house.blocks().entrySet().stream().filter(entry -> entry.getKey().y() == -4 && site.water(entry.getKey().x(), entry.getKey().z()))
            .allMatch(entry -> entry.getValue().contains("_log")));
    }

    /** Jeder Zweck ist in jedem Stil eingerichtet: Es wird dort gewohnt, gearbeitet oder gelagert. */
    @Test
    void everyPurposeIsFurnished() {
        int houses = some(6, 2);
        for (Style style : Style.values()) {
            for (Purpose purpose : Purpose.values()) {
                int beds = 0;
                int work = 0;
                int stores = 0;
                for (long seed = 0; seed < houses; seed++) {
                    House house = House.plan(new Commission(Site.flat(25, 25), purpose, style, 3, 3, seed)).orElseThrow();
                    beds += house.beds().size();
                    work += house.workplaces().size();
                    stores += house.stores().size();
                    for (Pos bed : house.beds()) {
                        assertTrue(house.blocks().get(bed).contains("part=foot"), "Bett bei " + bed);
                    }
                    house.stores().forEach(store -> assertNotNull(house.blocks().get(store)));
                }
                String name = style + " " + purpose;
                assertTrue(work >= houses, name + " hat nur " + work + " Arbeitsplätze");
                assertTrue(Set.of(Purpose.KAPELLE, Purpose.LAGER, Purpose.RATHAUS).contains(purpose) || beds >= houses, name + " hat nur " + beds + " Betten");
                assertTrue(purpose != Purpose.LAGER || stores >= 2 * houses, name + " hat nur " + stores + " Lagerplätze");
            }
        }
    }

    /** Schmücken und Abschmücken ändert nur den Schmuck, am Ende steht dasselbe Haus wie vorher. */
    @Test
    void decorationComesAndGoes() {
        for (long seed = 0; seed < some(60, 12); seed++) {
            House plain = House.plan(commission(seed).festive(false)).orElse(null);
            if (plain == null) {
                continue;
            }
            assertTrue(plain.festive(false).isEmpty());
            assertTrue(plain.steps().stream().noneMatch(step -> step.phase() == Phase.WEIHNACHT));
            Extension up = plain.festive(true).orElseThrow();
            assertTrue(up.placed().size() >= 2, "Nr. " + seed + " hat kaum Schmuck");
            // Ein Zaun darf sich mit einer neuen Girlande verbinden
            assertTrue(up.removed().stream().noneMatch(step -> isStructure(step)
                && !Blocks.name(step.block()).equals(Blocks.name(up.after().blocks().getOrDefault(step.pos(), Grid.AIR)))), "Nr. " + seed);
            Extension down = up.after().festive(false).orElseThrow();
            assertEquals(plain.blocks(), down.after().blocks());
        }
    }

    /** Am Hang führt eine Kellertür ins Freie, aber nur, wenn es dort auch hinausgeht. */
    @Test
    void slopesGiveCellarsWithTheirOwnDoor() {
        Site site = new Site(12, Side.SOUTH, new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return true;
            }

            @Override
            public int height(int x, int z) {
                return Math.clamp(z - 6, -5, 0);
            }
        });
        int doors = 0;
        for (long seed = 0; seed < 30; seed++) {
            House house = House.plan(new Commission(site, Purpose.WOHNHAUS, Style.HOHENLICHT, 4, 3, seed)).orElseThrow();
            assertEquals(List.of(), HouseRules.check(house), "Nr. " + seed);
            doors += house.layout.has(Body.Kind.CELLAR) && house.doors().stream().anyMatch(door -> door.y() < 0) ? 1 : 0;
        }
        assertTrue(doors >= 5, "Nur " + doors + " Kellertüren");
    }

    @Test
    void cornerHousesSeeTheSecondStreet() {
        for (int across : new int[] {-1, 1}) {
            Site site = new Site(12, Side.SOUTH, new Site.Survey() {
                @Override
                public boolean owns(int x, int z) {
                    return Math.abs(x) <= 8;
                }

                @Override
                public boolean street(int x, int z) {
                    return x * across > 8;
                }
            });
            assertEquals(across > 0 ? Side.EAST : Side.WEST, site.corner());
            int near = 0;
            for (long seed = 0; seed < 30; seed++) {
                House house = House.plan(new Commission(site, Purpose.WOHNHAUS, Style.KANALHAFEN, 3, 5, seed)).orElseThrow();
                assertEquals(List.of(), HouseRules.check(house), "Nr. " + seed);
                int reach = house.layout.bodies.stream().mapToInt(body -> across > 0 ? body.ground().x2() : -body.ground().x1()).max().orElseThrow();
                near += reach >= 6 ? 1 : 0;
            }
            assertTrue(near > 20, "Nur " + near + " Häuser stehen an der Ecke");
        }
    }

    @Test
    void lotsSurviveARestart(@TempDir Path folder) throws IOException {
        Lot lot = Lot.create(new Lot.Place(UUID.randomUUID(), -120, 64, 33, Side.WEST, 9, 8), Style.FUENFLICHT, Purpose.BAECKEREI, 4, 77,
            new Lot.State(2, false), true);
        House house = House.plan(lot.commission(Site.flat(17, 17), lot.now())).orElseThrow();
        lot = lot.den(true).planned(house).rebuild(new Lot.State(3, true), false);
        lot.write(folder.resolve("haus.properties"));
        assertEquals(lot, Lot.read(folder.resolve("haus.properties")));
        assertTrue(lot.commission(Site.flat(17, 17), lot.now()).den());
        assertEquals(house.columns(), lot.columns());
        assertTrue(lot.place().owns(8, 9) && !lot.place().owns(9, 8), "Die Straße im Westen läuft entlang z");
    }

    /** Nach einem Absturz kann jeder Chunk einen anderen Zustand zeigen. */
    @Test
    void lotsKnowWhatAChunkShows() {
        Lot lot = lotIn(new UUID(1, 1)).rebuild(new Lot.State(2, false), true).rebuild(new Lot.State(2, true), true);
        assertEquals(3, lot.stand());
        assertEquals(Optional.empty(), lot.shown(0));
        assertEquals(Optional.of(new Lot.State(1, false)), lot.shown(1));
        assertEquals(Optional.of(new Lot.State(2, false)), lot.shown(2));
        assertEquals(new Lot.State(2, true), lot.now());
        Lot gone = lot.finished().undo();
        assertEquals(4, gone.stand());
        assertEquals(gone, gone.undo());
        assertEquals(Optional.of(new Lot.State(2, true)), gone.shown(3));
        // Ist die Welt gespeichert, zählt nur noch der letzte Zustand
        Lot later = lot.settled().rebuild(new Lot.State(3, true), true);
        assertEquals(4, later.stand());
        assertEquals(Optional.of(new Lot.State(2, true)), later.shown(3));
        assertEquals(2, later.history().size());
    }

    /** Beim Umbau räumt der Trupp nur dort, wo das Haus neu hinkommt. Alles andere gehört den Bewohnern. */
    @Test
    void rebuildingLeavesTheRoomsAlone() {
        int fresh = 0;
        for (long seed = 0; seed < some(60, 20); seed++) {
            House house = House.plan(commission(seed).at(1).festive(false)).orElse(null);
            if (house == null) {
                continue;
            }
            assertEquals(house.columns(), columns(house.plan()));
            assertEquals(Set.of(), columns(house.festive(true).orElseThrow().plan()).stream()
                .filter(house.columns()::contains).collect(Collectors.toSet()), "Nr. " + seed + ": Schmücken räumt im Haus");
            var next = house.next();
            if (next.isPresent()) {
                House after = next.get().after();
                Set<Pos> cleared = columns(next.get().plan());
                assertTrue(after.columns().containsAll(cleared));
                for (Pos column : after.columns()) {
                    boolean room = house.floorAt(column.x(), column.z()).isPresent();
                    assertTrue(house.columns().contains(column) || cleared.contains(column), "Nr. " + seed + ": neuer Boden bleibt uneben");
                    assertTrue(!room || !cleared.contains(column) || !house.floorAt(column.x(), column.z()).equals(after.floorAt(column.x(), column.z())),
                        "Nr. " + seed + ": räumt ein Zimmer");
                }
                fresh += cleared.size();
            }
        }
        assertTrue(fresh > 200, "Kaum ein Haus wächst in die Breite: " + fresh);
    }

    private static Set<Pos> columns(BuildPlan plan) {
        return plan.columns().stream().map(column -> new Pos(column.x(), 0, column.z())).collect(Collectors.toSet());
    }

    /** Die Maße, die /haus ohne Angaben nimmt. */
    static Site standard(Purpose purpose, int wealth) {
        int half = (13 + 2 * wealth + (purpose.isHall() ? 4 : 0)) / 2;
        int back = Math.clamp(half, 8, 12);
        return new Site(Math.max(half, back), Side.SOUTH, (x, z) -> Math.abs(x) <= half && Math.abs(z) <= back);
    }

    @Test
    void commandLotsKeepTheRulesInEveryStyle() {
        int porches = 0;
        // 66 sind jeder Zweck in jedem Stil
        int houses = some(330, 66);
        for (int i = 0; i < houses; i++) {
            Purpose purpose = Purpose.values()[i % 11];
            int wealth = 1 + i * 3 % 5;
            Style style = Style.values()[i / 11 % 6];
            House house = House.plan(new Commission(standard(purpose, wealth), purpose, style, wealth, 1 + i * 7 % 5, i)).orElseThrow();
            assertEquals(List.of(), HouseRules.check(house), "Nr. " + i + " " + style + " " + purpose);
            porches += house.layout.stilts && house.layout.front() > house.layout.main().ground().z2() ? 1 : 0;
        }
        assertTrue(porches * 33 >= houses, "Nur " + porches + " Pfahlhäuser mit Laube oder Vordach geprüft");
    }

    /** Woran man die Städte auseinanderhält. */
    @Test
    void stylesKeepTheirShape() {
        int stepped = 0;
        int houses = some(110, 22);
        for (int i = 0; i < houses; i++) {
            Purpose purpose = Purpose.values()[i % 11];
            Site site = standard(purpose, 3);
            House low = House.plan(new Commission(site, purpose, Style.NACHSEND, 3, 5, i)).orElseThrow();
            assertTrue(low.layout.main().storeys() <= (purpose == Purpose.TURMHAUS ? 2 : 1), "Nachsend baut niedrig");
            assertTrue(purpose == Purpose.TURMHAUS || !low.layout.has(Body.Kind.TOWER), "In Nachsend hat nur das Turmhaus einen Turm");
            assertTrue(!hasSteppedGable(House.plan(new Commission(site, purpose, Style.NEUNFADEN, 3, 3, i)).orElseThrow()), "Treppengiebel in Neunfaden");
            stepped += hasSteppedGable(House.plan(new Commission(site, purpose, Style.KANALHAFEN, 3, 3, i)).orElseThrow()) ? 1 : 0;
        }
        assertTrue(stepped * 110 > houses * 95, "Nur " + stepped + " von " + houses + " Häusern in Kanalhafen haben einen Treppengiebel");
    }

    /** Auf dem Haupthaus liegt über der Giebelwand eine Abdeckung aus Stein. */
    private static boolean hasSteppedGable(House house) {
        Body main = house.layout.main();
        Area area = main.roofed();
        for (Side side : Side.values()) {
            for (int u = 0; main.isGable(side) && u < area.length(side); u++) {
                for (int y = main.top() + 1; y < Grid.TOP; y++) {
                    if (house.grid.get(area.wallX(side, u), y, area.wallZ(side, u)).matches("(smooth_sandstone|stone_brick)_slab.*")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Test
    void neighboursDiffer() {
        int same = 0;
        int porches = 0;
        int houses = 0;
        for (Style style : List.of(Style.RAUREIFHAFEN, Style.HOHENLICHT, Style.KANALHAFEN)) {
            List<Street.Front> row = new ArrayList<>();
            for (int i = 0; i < some(24, 10); i++) {
                Site site = new Site(10, Side.SOUTH, (x, z) -> Math.abs(x) <= 5);
                House house = Street.plan(new Commission(site, Purpose.WOHNHAUS, style, 1 + i % 5, 3, i * 31L), row).orElseThrow();
                assertEquals(house.blocks(), House.plan(house.order()).orElseThrow().blocks(), "Aus dem Auftrag entsteht dasselbe Haus");
                if (!row.isEmpty()) {
                    Street.Front last = row.getFirst();
                    same += Math.abs(last.ridge() - house.front().ridge()) < 2 && last.wall().equals(house.front().wall()) ? 1 : 0;
                }
                porches += house.front().porch() ? 1 : 0;
                houses++;
                row.addFirst(house.front());
            }
        }
        assertTrue(same * 24 <= houses, same + " Häuser gleichen ihrem Nachbarn");
        assertTrue(porches * 3 <= houses, porches + " von " + houses + " Häusern haben eine Vorhalle");
    }

    /** Der Bautrupp fängt mit dem Dach erst an, wenn der Rohbau steht, und schüttet im Wasser nichts auf. */
    @Test
    void crewWorksTradeByTrade() {
        Site site = new Site(12, Side.SOUTH, new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return true;
            }

            @Override
            public boolean water(int x, int z) {
                return z < 6;
            }

            @Override
            public int height(int x, int z) {
                return z < 6 ? -5 : 0;
            }
        });
        House house = House.plan(new Commission(site, Purpose.HAFENHAUS, Style.KANALHAFEN, 3, 3, 3)).orElseThrow();
        Map<Pos, Phase> phases = new HashMap<>();
        house.steps().forEach(step -> phases.put(step.pos(), step.phase()));
        BuildPlan plan = house.plan();
        int last = 0;
        for (var part : plan.parts()) {
            Set<Phase> own = part.blocks.keySet().stream().map(phases::get).collect(Collectors.toSet());
            assertTrue(part.turn >= last, "Die Gewerke stehen nicht in der Reihenfolge");
            last = part.turn;
            assertTrue(own.stream().noneMatch(phase -> phase == Phase.DACH) || own.size() == 1, "Dach und anderes zugleich in " + part.title);
        }
        assertTrue(last >= Phase.EINRICHTUNG.ordinal());
        for (Pos column : plan.columns()) {
            assertEquals(!site.water(column.x(), column.z()), plan.fills(column.x(), column.z()));
            assertTrue(!site.water(column.x(), column.z()) || column.y() == -1, "Über dem Wasser wird bis zum Spiegel geräumt");
        }
        assertTrue(plan.columns().stream().anyMatch(column -> site.water(column.x(), column.z())));
    }

    @Test
    void lotsInDifferentWorldsHaveDifferentNames() {
        assertTrue(!lotIn(new UUID(1, 1)).id().equals(lotIn(new UUID(1L << 40, 1)).id()));
    }

    private static Lot lotIn(UUID world) {
        return Lot.create(new Lot.Place(world, 5, 64, 5, Side.SOUTH, 9, 8), Style.NACHSEND, Purpose.WOHNHAUS, 1, 7, new Lot.State(1, false), false);
    }
}
