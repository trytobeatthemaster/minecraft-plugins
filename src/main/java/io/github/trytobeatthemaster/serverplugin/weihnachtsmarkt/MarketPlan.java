package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Der Entwurf des Weihnachtsmarktes, relativ zur Mitte (0,0,0) auf Höhe des Pflasters.
 * In der Mitte der große Baum, darum acht Buden, in den Ecken Karussell, Eisbahn, Krippe und Pyramide,
 * an den Achsen zwei Tore, die Bühne und das Haus des Weihnachtsmanns.
 */
final class MarketPlan implements BuildPlan {

    /** Alles liegt waagerecht innerhalb dieses Abstands zur Mitte. */
    static final int EXTENT = 24;
    static final int TOP = 24;

    static final Pos CAROUSEL = new Pos(18, 0, -18);
    static final Pos RINK = new Pos(18, 0, 18);
    static final Pos CRIB = new Pos(-18, 0, -18);
    static final Pos PYRAMID = new Pos(-18, 0, 18);

    /** Schriftzug, der in der Welt schwebt. turns: Vierteldrehungen, 0 schaut nach Süden. */
    record Sign(double x, double y, double z, int turns, String text, float scale) {
    }

    /** Eine Bude mit dem Platz des Verkäufers. */
    record Stall(Goods goods, Pos seller, int turns) {
    }

    /** Preistafel mit ihrer Mitte am Boden, rechts daneben steht die Taler-Kasse. */
    record Board(Pos foot, Pos cashier, int turns) {
    }

    private static final String LEAVES = "spruce_leaves[persistent=true]";
    private static final String[] BAUBLES = {"red_concrete", "gold_block", "light_blue_concrete", "red_concrete",
        "magenta_concrete", "gold_block"};
    private static final String[] GIFTS = {"red_wool", "lime_wool", "yellow_wool", "light_blue_wool", "magenta_wool",
        "white_wool", "green_wool", "orange_wool"};

    private final Blueprint plan = new Blueprint();
    private final Map<Pos, String> floor = new LinkedHashMap<>();
    private final List<Sign> signs = new ArrayList<>();
    private final List<Stall> stalls = new ArrayList<>();
    private final List<Board> boards = new ArrayList<>();
    private final Routes routes;

    MarketPlan() {
        floor();
        bigTree();
        stallRing();
        gate(0);
        gate(2);
        priceBoard(0);
        priceBoard(2);
        stage();
        santaHouse();
        carousel();
        rink();
        crib();
        pyramid();
        firePits();
        greenery();
        lights();
        fence();
        plan.connectNeighbours();
        routes = new Routes(this::isWalkable, EXTENT, new Pos(0, 1, -8));
    }

    @Override
    public int extent() {
        return EXTENT;
    }

    @Override
    public List<Part> parts() {
        return plan.parts();
    }

    /** Das Pflaster, von der Mitte nach außen. */
    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return floor.entrySet().stream().sorted(Comparator.comparingDouble(
            entry -> Math.hypot(entry.getKey().x(), entry.getKey().z()))).toList();
    }

    List<Sign> signs() {
        return signs;
    }

    List<Board> boards() {
        return boards;
    }

    List<Stall> stalls() {
        return stalls;
    }

    @Override
    public Routes routes() {
        return routes;
    }

    @Override
    public String blockAt(Pos pos) {
        String state = plan.get(pos);
        return state != null ? state : floor.get(pos);
    }

    static boolean inside(int x, int z) {
        int ax = Math.abs(x);
        int az = Math.abs(z);
        return ax <= EXTENT && az <= EXTENT && ax + az <= 2 * EXTENT - 5;
    }

    /** Gehört die Spalte zum Platz? Einzelne Bauwerke ragen etwas über die abgeschrägten Ecken hinaus. */
    @Override
    public boolean usesColumn(int x, int z) {
        if (inside(x, z)) {
            return true;
        }
        for (int y = 0; y <= TOP; y++) {
            if (plan.get(new Pos(x, y, z)) != null) {
                return true;
            }
        }
        return false;
    }

    private boolean isWalkable(int x, int z) {
        return floor.containsKey(new Pos(x, 0, z))
            && !floor.get(new Pos(x, 0, z)).endsWith("_ice")
            && plan.get(new Pos(x, 1, z)) == null && plan.get(new Pos(x, 2, z)) == null;
    }

    // ---------------------------------------------------------------- Pflaster

    private void floor() {
        for (int x = -EXTENT; x <= EXTENT; x++) {
            for (int z = -EXTENT; z <= EXTENT; z++) {
                if (inside(x, z)) {
                    floor.put(new Pos(x, 0, z), paving(x, z));
                }
            }
        }
    }

    private static String paving(int x, int z) {
        int ax = Math.abs(x);
        int az = Math.abs(z);
        double distance = Math.hypot(x, z);
        int noise = Math.floorMod(x * 734287 + z * 912931 + x * z * 7919, 100);
        if (distance <= 5.4 && distance > 4.4) {
            return "polished_andesite";
        }
        boolean avenue = ax <= 3 || az <= 3;
        if (ax == 4 && az > 10 || az == 4 && ax > 10) {
            return "polished_andesite";
        }
        boolean diagonal = Math.abs(ax - az) <= 2 && Math.max(ax, az) <= 14;
        if (Math.max(ax, az) == 11 && !avenue && !diagonal) {
            return "polished_andesite";
        }
        if (avenue || diagonal || Math.max(ax, az) < 11) {
            return noise < 45 ? "stone_bricks" : noise < 60 ? "cracked_stone_bricks" : noise < 80 ? "andesite" : "cobblestone";
        }
        return noise < 82 ? "snow_block" : noise < 92 ? "white_wool" : "polished_diorite";
    }

    // ------------------------------------------------------------- Großer Baum

    private void bigTree() {
        plan.begin("Großer Weihnachtsbaum", 3);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                double distance = Math.hypot(x, z);
                if (distance <= 3.4) {
                    plan.put(x, 1, z, distance <= 2.5 ? "snow_block" : "stone_bricks");
                } else if (distance <= 4.4) {
                    plan.put(x, 1, z, edgeStairs("stone_brick_stairs", x, z));
                }
            }
        }
        plan.fill(0, 2, 0, 0, 20, 0, "spruce_log");
        // Drei Etagen, jede unten breit und oben schmal
        double[] radii = {6.2, 6.6, 5.9, 5.2, 4.5, 5.3, 4.7, 4.1, 3.4, 4.1, 3.5, 2.9, 2.3, 2.8, 2.2, 1.5, 1.0};
        for (int i = 0; i < radii.length; i++) {
            int y = 4 + i;
            double radius = radii[i];
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    double distance = Math.hypot(x, z);
                    if (distance > radius || x == 0 && z == 0) {
                        continue;
                    }
                    boolean outside = distance > radius - 1;
                    int noise = Math.floorMod(x * 7 + z * 13 + y * 5, 11);
                    String block = LEAVES;
                    if (outside && noise == 4 && radius > 1.5) {
                        block = BAUBLES[Math.floorMod(x + y + z, BAUBLES.length)];
                    }
                    plan.put(x, y, z, block);
                }
            }
        }
        // Lichterkette, die sich nach oben windet
        Pos last = null;
        int bulbs = 0;
        for (double t = 0; t < 1; t += 0.001) {
            int y = 4 + (int) (t * (radii.length - 1));
            double angle = t * Math.PI * 2 * 4;
            double radius = radii[y - 4] - 0.45;
            int x = (int) Math.round(Math.cos(angle) * radius);
            int z = (int) Math.round(Math.sin(angle) * radius);
            Pos bulb = new Pos(x, y, z);
            if (!bulb.equals(last) && Math.hypot(x, z) <= radii[y - 4] && (x != 0 || z != 0)) {
                last = bulb;
                if (bulbs++ % 3 == 0) {
                    plan.put(x, y, z, "ochre_froglight");
                }
            }
        }
        plan.put(0, 21, 0, "gold_block");
        plan.put(0, 22, 0, "glowstone");
        plan.put(1, 22, 0, "gold_block");
        plan.put(-1, 22, 0, "gold_block");
        plan.put(0, 22, 1, "gold_block");
        plan.put(0, 22, -1, "gold_block");
        plan.put(0, 23, 0, "gold_block");
        // Geschenke unter dem Baum
        int[][] spots = {{2, 1}, {-2, 1}, {1, 2}, {-1, -2}, {2, -1}, {-2, -1}, {1, -2}, {-1, 2}, {3, 0}, {-3, 0}, {0, 3}, {0, -3}};
        for (int i = 0; i < spots.length; i++) {
            gift(spots[i][0], 2, spots[i][1], i);
        }
    }

    private void gift(int x, int y, int z, int color) {
        plan.put(x, y, z, GIFTS[color % GIFTS.length]);
        plan.put(x, y + 1, z, GIFTS[(color + 3) % GIFTS.length].replace("wool", "carpet"));
    }

    /** Stufe am Rand einer runden Fläche, die nach innen ansteigt. */
    private static String edgeStairs(String id, int x, int z) {
        String facing = Math.abs(x) > Math.abs(z) ? (x > 0 ? "west" : "east") : (z > 0 ? "north" : "south");
        return id + "[facing=" + facing + "]";
    }

    // ------------------------------------------------------------------- Buden

    private void stallRing() {
        Goods[] goods = Goods.values();
        String[] accents = {"red_nether_brick_stairs", "dark_prismarine_stairs"};
        for (int i = 0; i < goods.length; i++) {
            int side = i / 2;
            int x = i % 2 == 0 ? -8 : 8;
            stall(goods[i], side, x, accents[i % 2]);
        }
    }

    /** Bude mit Tresen nach vorn (Süden, z = 2) und Satteldach quer dazu. */
    private void stall(Goods goods, int side, int offset, String accent) {
        plan.begin(goods.stallName(), 2);
        Pos origin = Blueprint.turn(offset, 0, -15, side);
        plan.at(origin.x(), origin.z(), side);
        plan.fill(-3, 0, -2, 3, 0, 2, "spruce_planks");
        for (int x : new int[] {-3, 3}) {
            plan.fill(x, 1, -2, x, 3, -2, "stripped_spruce_log");
            plan.fill(x, 1, 2, x, 3, 2, "stripped_spruce_log");
            plan.fill(x, 1, -1, x, 1, 1, "dark_oak_planks");
            plan.fill(x, 2, -1, x, 2, 1, "spruce_fence");
            plan.fill(x, 3, -1, x, 3, 1, "dark_oak_planks");
        }
        // Rückwand mit Regal davor
        plan.fill(-2, 1, -2, 2, 3, -2, "spruce_planks");
        plan.put(0, 2, -2, "orange_stained_glass");
        plan.fill(-2, 1, -1, 2, 1, -1, "spruce_slab[type=top]");
        for (int x : new int[] {-1, 1}) {
            plan.put(x, 3, -1, "spruce_slab[type=top]");
        }
        // Außen hinten ein Holzstapel
        plan.fill(-1, 1, -3, 1, 1, -3, "spruce_log[axis=x]");
        plan.put(0, 2, -3, "spruce_log[axis=x]");
        // Tresen
        for (int x = -2; x <= 2; x++) {
            plan.put(x, 1, 2, x % 2 == 0 ? "stripped_dark_oak_wood" : "stripped_spruce_wood");
        }
        goods.display().forEach((spot, block) -> plan.put(spot.x(), spot.y(), spot.z(), block));
        // Dach: vorn gestreift, hinten verschneit
        for (int x = -4; x <= 4; x++) {
            boolean stripe = Math.floorMod(x, 2) == 0;
            for (int row = 0; row < 3; row++) {
                int z = 3 - row;
                plan.put(x, 4 + row, z, (stripe ? accent : "smooth_quartz_stairs") + "[facing=north]");
                plan.put(x, 4 + row, -z, (row == 0 ? "spruce_stairs" : "smooth_quartz_stairs") + "[facing=south]");
            }
            plan.put(x, 7, 0, "smooth_quartz_slab[type=bottom]");
        }
        for (int x : new int[] {-3, 3}) {
            plan.fill(x, 4, -2, x, 4, 2, "spruce_planks");
            plan.fill(x, 5, -1, x, 5, 1, "spruce_planks");
            plan.put(x, 6, 0, "stripped_spruce_log");
        }
        plan.fill(-2, 6, 0, 2, 6, 0, "stripped_spruce_log[axis=x]");
        plan.put(-1, 5, 0, "lantern[hanging=true]");
        plan.put(1, 5, 0, "lantern[hanging=true]");
        // Girlande unter der Traufe
        for (int x = -4; x <= 4; x++) {
            plan.put(x, 3, 3, x % 4 == 0 ? "lantern[hanging=true]" : Math.abs(x) == 2 ? "ochre_froglight" : LEAVES);
        }
        plan.remove(-1, 3, 3);
        plan.remove(1, 3, 3);
        Pos seller = plan.locate(0, 1, 0);
        stalls.add(new Stall(goods, seller, side));
        sign(0, 5.6, 3.9, goods.title(), 2.2f);
    }

    private void sign(double x, double y, double z, String text, float scale) {
        // Mittelpunkt des Blocks, mitgedreht wie die Blöcke
        Pos zero = plan.locate(0, 0, 0);
        Pos right = plan.locate(1, 0, 0);
        Pos front = plan.locate(0, 0, 1);
        int turns = front.z() > zero.z() ? 0 : front.x() < zero.x() ? 1 : front.z() < zero.z() ? 2 : 3;
        signs.add(new Sign(
            zero.x() + 0.5 + (right.x() - zero.x()) * x + (front.x() - zero.x()) * z, y,
            zero.z() + 0.5 + (right.z() - zero.z()) * x + (front.z() - zero.z()) * z, turns, text, scale));
    }

    // -------------------------------------------------------------------- Tore

    private void gate(int side) {
        plan.begin(side == 0 ? "Nordtor" : "Südtor", 2);
        Pos origin = Blueprint.turn(0, 0, -22, side);
        plan.at(origin.x(), origin.z(), side);
        for (int x : new int[] {-5, 5}) {
            int in = -Integer.signum(x);
            plan.fill(x - 1, 1, -1, x + 1, 1, 1, "stone_bricks");
            for (int y = 2; y <= 7; y++) {
                plan.put(x, y, 0, y % 2 == 0 ? "red_concrete" : "white_concrete");
            }
            for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                plan.put(x + step[0], 2, step[1], LEAVES);
            }
            plan.put(x, 2, 1, "red_concrete");
            plan.put(x, 2, -1, "red_concrete");
            plan.put(x, 8, 0, "gold_block");
            plan.put(x, 9, 0, "lantern");
            plan.put(x + in, 6, 0, "spruce_log[axis=x]");
        }
        for (int x = -4; x <= 4; x++) {
            int y = 8 - Math.abs(x) / 2;
            plan.put(x, y, 0, x % 2 == 0 ? "red_concrete" : "white_concrete");
            plan.put(x, y - 1, 0, x % 2 == 0 ? LEAVES : "ochre_froglight");
            plan.put(x, y + 1, 0, "snow[layers=" + (2 + Math.abs(x) % 2) + "]");
        }
        plan.put(0, 9, 0, "gold_block");
        plan.put(0, 10, 0, "glowstone");
        plan.put(-1, 10, 0, "gold_block");
        plan.put(1, 10, 0, "gold_block");
        plan.put(0, 11, 0, "gold_block");
        plan.put(-2, 5, 0, "lantern[hanging=true]");
        plan.put(2, 5, 0, "lantern[hanging=true]");
        sign(0, 5.4, 0.8, "Weihnachtsmarkt", 3.2f);
        plan.at(origin.x(), origin.z(), side + 2);
        sign(0, 5.4, 0.8, "Weihnachtsmarkt", 3.2f);
    }

    /** Tafel vor dem großen Baum, wer durchs Tor kommt, läuft darauf zu. */
    private void priceBoard(int side) {
        plan.begin("Preistafel", 1);
        Pos origin = Blueprint.turn(0, 0, -7, side);
        plan.at(origin.x(), origin.z(), side + 2);
        for (int x : new int[] {-2, 2}) {
            plan.fill(x, 1, 0, x, 3, 0, "stripped_spruce_log");
            plan.put(x, 4, 0, "lantern");
        }
        plan.fill(-1, 2, 0, 1, 3, 0, "dark_oak_planks");
        plan.fill(-1, 4, 0, 1, 4, 0, "snow[layers=1]");
        plan.put(3, 1, 0, "red_carpet");
        boards.add(new Board(plan.locate(0, 1, 0), plan.locate(3, 1, 0), side + 2));
    }

    // ------------------------------------------------------------------- Bühne

    /** Steht im Osten und schaut nach Westen zum Baum. */
    private void stage() {
        plan.begin("Bühne für den Chor", 2);
        plan.at(20, 0, 1);
        plan.fill(-4, 1, -3, 4, 1, 1, "spruce_planks");
        for (int x = -4; x <= 4; x++) {
            plan.put(x, 1, 2, "spruce_stairs[facing=north]");
        }
        // Zwei Stufen für die hintere Reihe
        plan.fill(-3, 2, -2, 3, 2, -2, "red_wool");
        plan.fill(-3, 1, 0, 3, 1, 1, "red_wool");
        plan.fill(-3, 2, -3, 3, 6, -3, "blue_wool");
        int[][] stars = {{-2, 5}, {2, 6}, {0, 4}, {-1, 6}, {3, 4}, {1, 5}, {-3, 4}};
        for (int[] star : stars) {
            plan.put(star[0], star[1], -3, "sea_lantern");
        }
        for (int x : new int[] {-4, 4}) {
            plan.fill(x, 2, -3, x, 6, -3, "stripped_dark_oak_log");
            plan.fill(x, 2, 1, x, 6, 1, "stripped_dark_oak_log");
            plan.fill(x, 2, -2, x, 6, -2, "red_wool");
            plan.put(x, 2, 0, "spruce_fence");
            plan.put(x, 2, -1, "spruce_fence");
        }
        for (int x = -5; x <= 5; x++) {
            for (int z = -3; z <= 2; z++) {
                boolean edge = Math.abs(x) == 5 || z == 2;
                plan.put(x, 7, z, edge ? "smooth_quartz_slab[type=bottom]" : "spruce_planks");
            }
        }
        plan.fill(-4, 8, -2, 4, 8, 0, "smooth_quartz_slab[type=bottom]");
        for (int x = -4; x <= 4; x++) {
            plan.put(x, 6, 2, x % 2 == 0 ? "ochre_froglight" : LEAVES);
        }
        plan.put(-2, 6, 0, "lantern[hanging=true]");
        plan.put(2, 6, 0, "lantern[hanging=true]");
        sign(0, 8.4, 2.2, "Weihnachtssingen", 2.6f);
    }

    // ---------------------------------------------------- Haus des Weihnachtsmanns

    /** Offene Stube im Westen mit Kamin und Sessel, Blick nach Osten. */
    private void santaHouse() {
        plan.begin("Stube des Weihnachtsmanns", 2);
        plan.at(-20, 0, 3);
        plan.fill(-4, 0, -3, 4, 0, 2, "spruce_planks");
        plan.fill(-4, 1, -3, 4, 4, -3, "spruce_planks");
        for (int x : new int[] {-4, 4}) {
            plan.fill(x, 1, -2, x, 4, 1, "spruce_planks");
            plan.fill(x, 1, 2, x, 4, 2, "stripped_spruce_log");
            plan.fill(x, 1, -3, x, 4, -3, "stripped_spruce_log");
            plan.fill(x, 2, -1, x, 3, 0, "orange_stained_glass");
        }
        // Roter Teppich bis zum Sessel
        plan.fill(-1, 1, 0, 1, 1, 2, "red_carpet");
        plan.put(0, 1, -1, "red_nether_brick_stairs[facing=north]");
        plan.put(-1, 1, -1, "gold_block");
        plan.put(1, 1, -1, "gold_block");
        plan.fill(-1, 1, -2, 1, 2, -2, "red_wool");
        plan.fill(0, 3, -2, 0, 3, -2, "red_wool");
        plan.put(-1, 3, -2, "gold_block");
        plan.put(1, 3, -2, "gold_block");
        // Kamin
        plan.fill(-3, 1, -3, -2, 8, -3, "bricks");
        plan.put(-3, 1, -2, "bricks");
        plan.put(-2, 1, -2, "campfire[lit=true]");
        plan.put(-2, 2, -2, "brick_slab[type=top]");
        plan.put(-3, 2, -2, "bricks");
        plan.put(-3, 9, -3, "campfire[lit=true]");
        plan.put(-2, 9, -3, "brick_slab");
        // Geschenke und kleiner Baum
        gift(3, 1, -2, 0);
        gift(3, 1, -1, 2);
        gift(2, 1, -2, 5);
        gift(-3, 1, 1, 3);
        gift(-3, 1, 0, 4);
        plan.put(3, 1, 1, "spruce_log");
        plan.put(3, 2, 1, LEAVES);
        plan.put(3, 3, 1, "ochre_froglight");
        // Dach
        for (int x = -5; x <= 5; x++) {
            for (int row = 0; row < 3; row++) {
                String front = row == 0 ? "red_nether_brick_stairs" : "smooth_quartz_stairs";
                plan.put(x, 5 + row, 3 - row, front + "[facing=north]");
                plan.putIfFree(x, 5 + row, -4 + row, front + "[facing=south]");
            }
            plan.fill(x, 7, -1, x, 7, 0, "smooth_quartz_stairs[facing=south]");
            plan.put(x, 7, 0, "smooth_quartz_stairs[facing=north]");
            plan.fill(x, 8, -1, x, 8, 0, "smooth_quartz_slab[type=bottom]");
            plan.put(x, 7, 1, "smooth_quartz_stairs[facing=north]");
        }
        for (int x : new int[] {-4, 4}) {
            plan.fill(x, 5, -2, x, 5, 1, "spruce_planks");
            plan.fill(x, 6, -1, x, 6, 0, "spruce_planks");
        }
        plan.fill(-3, 5, 2, 3, 5, 2, "stripped_spruce_log[axis=x]");
        for (int x = -3; x <= 3; x++) {
            plan.put(x, 4, 2, x % 3 == 0 ? "lantern[hanging=true]" : LEAVES);
        }
        plan.put(0, 6, 0, "ochre_froglight");
        sign(0, 6.6, 3.9, "Weihnachtsmann", 2.4f);
    }

    // --------------------------------------------------------------- Karussell

    private void carousel() {
        plan.begin("Karussell", 2);
        plan.at(CAROUSEL.x(), CAROUSEL.z(), 0);
        disc(0, 4.6, (x, z, distance) -> distance > 3.6 ? "red_concrete" : (x + z) % 2 == 0 ? "white_concrete" : "smooth_quartz");
        plan.fill(0, 1, 0, 0, 8, 0, "gold_block");
        for (int y = 1; y <= 6; y++) {
            String mirror = y == 1 || y == 6 ? "red_concrete" : y % 2 == 0 ? "white_concrete" : "ochre_froglight";
            for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                plan.put(step[0], y, step[1], mirror);
            }
        }
        disc(7, 5.4, (x, z, distance) -> distance > 4.5
            ? (Math.floorMod(x + z, 2) == 0 ? "ochre_froglight" : "gold_block") : tent(x, z));
        disc(8, 4.2, (x, z, distance) -> distance > 1.5 ? tent(x, z) : null);
        disc(9, 2.8, (x, z, distance) -> tent(x, z));
        disc(10, 1.2, (x, z, distance) -> tent(x, z));
        plan.put(0, 11, 0, "gold_block");
        plan.put(0, 12, 0, "lightning_rod");
    }

    private static String tent(int x, int z) {
        double sector = Math.toDegrees(Math.atan2(z, x)) + 360;
        return Math.floorMod((int) Math.floor((sector + 22.5) / 45), 2) == 0 ? "red_wool" : "white_wool";
    }

    private interface DiscPattern {
        String block(int x, int z, double distance);
    }

    private void disc(int y, double radius, DiscPattern pattern) {
        int reach = (int) Math.ceil(radius);
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                double distance = Math.hypot(x, z);
                String block = distance <= radius ? pattern.block(x, z, distance) : null;
                if (block != null) {
                    plan.put(x, y, z, block);
                }
            }
        }
    }

    // ---------------------------------------------------------------- Eisbahn

    private void rink() {
        plan.begin("Eisbahn", 2);
        plan.at(RINK.x(), RINK.z(), 0);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                int ax = Math.abs(x);
                int az = Math.abs(z);
                if (ax + az > 8) {
                    continue;
                }
                boolean border = ax == 5 || az == 5 || ax + az == 8;
                plan.put(x, 0, z, border ? "snow_block" : (x + z) % 5 == 0 ? "blue_ice" : "packed_ice");
                // Eingang zur Marktmitte hin
                boolean entrance = x + z <= -7;
                if (border && !entrance) {
                    plan.put(x, 1, z, ax + az == 8 ? "snow_block" : "spruce_fence");
                    if (ax + az == 8 && ax == 5) {
                        plan.put(x, 2, z, "spruce_fence");
                        plan.put(x, 3, z, "lantern");
                    }
                }
            }
        }
        plan.put(0, 1, 0, "spruce_log");
        for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            plan.put(step[0], 2, step[1], LEAVES);
        }
        plan.put(0, 2, 0, "spruce_log");
        plan.put(0, 3, 0, LEAVES);
        plan.put(0, 4, 0, "ochre_froglight");
    }

    // ----------------------------------------------------------------- Krippe

    private void crib() {
        plan.begin("Krippe", 2);
        plan.at(CRIB.x(), CRIB.z(), 0);
        disc(0, 5.4, (x, z, distance) -> Math.floorMod(x * 5 + z * 3, 7) < 3 ? "coarse_dirt" : "podzol");
        for (int x : new int[] {-4, 4}) {
            plan.fill(x, 1, -3, x, 3, -3, "oak_log");
            plan.fill(x, 1, 1, x, 3, 1, "oak_log");
            plan.fill(x, 1, -2, x, 2, 0, "oak_planks");
            plan.fill(x, 4, -2, x, 4, 0, "oak_planks");
            plan.put(x, 5, -1, "oak_planks");
        }
        plan.fill(-3, 1, -3, 3, 4, -3, "oak_planks");
        plan.fill(-2, 2, -3, 2, 2, -3, "stripped_oak_log[axis=x]");
        plan.fill(-4, 4, 1, 4, 4, 1, "stripped_oak_log[axis=x]");
        for (int x = -5; x <= 5; x++) {
            plan.put(x, 4, 2, "spruce_stairs[facing=north]");
            plan.put(x, 5, 1, "smooth_quartz_stairs[facing=north]");
            plan.put(x, 5, 0, "spruce_planks");
            plan.put(x, 6, 0, "smooth_quartz_stairs[facing=north]");
            plan.put(x, 6, -1, "spruce_planks");
            plan.put(x, 7, -1, "smooth_quartz_slab[type=bottom]");
            plan.put(x, 6, -2, "smooth_quartz_stairs[facing=south]");
            plan.put(x, 5, -2, "spruce_planks");
            plan.put(x, 5, -3, "smooth_quartz_stairs[facing=south]");
            plan.put(x, 4, -4, "spruce_stairs[facing=south]");
        }
        plan.fill(-3, 5, -1, 3, 5, -1, "stripped_oak_log[axis=x]");
        // Krippe mit Kind, Heu und Licht
        plan.put(0, 1, 0, "hay_block[axis=x]");
        plan.put(0, 2, 0, "white_carpet");
        plan.put(-3, 1, -2, "hay_block");
        plan.put(-3, 2, -2, "hay_block[axis=z]");
        plan.put(-2, 1, -2, "hay_block[axis=z]");
        plan.put(3, 1, -2, "hay_block[axis=x]");
        plan.put(0, 4, 0, "lantern[hanging=true]");
        plan.put(-3, 4, 0, "lantern[hanging=true]");
        plan.put(3, 4, 0, "lantern[hanging=true]");
        // Stern von Bethlehem
        plan.put(0, 8, -1, "gold_block");
        plan.put(0, 9, -1, "glowstone");
        plan.put(-1, 9, -1, "gold_block");
        plan.put(1, 9, -1, "gold_block");
        plan.put(0, 10, -1, "gold_block");
    }

    // --------------------------------------------------------------- Pyramide

    /** Drei Etagen; Figuren und Flügelrad drehen sich später als Entities. */
    private void pyramid() {
        plan.begin("Weihnachtspyramide", 2);
        plan.at(PYRAMID.x(), PYRAMID.z(), 0);
        disc(0, 5.2, (x, z, distance) -> "spruce_planks");
        double[] radii = {4.4, 3.3, 2.3};
        int[] heights = {1, 5, 9};
        for (int tier = 0; tier < 3; tier++) {
            double radius = radii[tier];
            int y = heights[tier];
            disc(y, radius, (x, z, distance) -> distance > radius - 1 ? "stripped_spruce_wood" : "birch_planks");
            int post = (int) Math.floor(radius * 0.72);
            for (int[] corner : new int[][] {{post, post}, {-post, post}, {post, -post}, {-post, -post}}) {
                plan.fill(corner[0], y + 1, corner[1], corner[0], y + 3, corner[1], "birch_fence");
            }
        }
        // Kerzenleuchter am untersten Rand
        for (int[] step : new int[][] {{4, 0}, {-4, 0}, {0, 4}, {0, -4}}) {
            plan.put(step[0], 2, step[1], "red_candle[candles=4,lit=true]");
        }
        plan.fill(0, 2, 0, 0, 14, 0, "stripped_birch_log");
        disc(13, 1.5, (x, z, distance) -> distance == 0 ? null : "stripped_spruce_wood");
        plan.put(0, 15, 0, "gold_block");
        for (int y : new int[] {4, 8, 12}) {
            for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                plan.put(step[0], y, step[1], "ochre_froglight");
            }
        }
    }

    // --------------------------------------------------- Feuerstellen und Stehtische

    private void firePits() {
        plan.begin("Feuerstellen und Stehtische", 2);
        for (int sign : new int[] {-1, 1}) {
            plan.at(8 * sign, 8 * sign, 0);
            plan.put(0, 0, 0, "netherrack");
            plan.put(0, 1, 0, "campfire[lit=true]");
            plan.put(-2, 1, 0, "spruce_stairs[facing=west]");
            plan.put(2, 1, 0, "spruce_stairs[facing=east]");
            plan.put(0, 1, -2, "spruce_stairs[facing=north]");
            plan.put(0, 1, 2, "spruce_stairs[facing=south]");
            plan.at(8 * sign, -8 * sign, 0);
            for (int[] table : new int[][] {{0, 0}, {2, 2}, {-2, -2}}) {
                plan.put(table[0], 1, table[1], "spruce_fence");
                plan.put(table[0], 2, table[1], "spruce_slab[type=bottom]");
            }
        }
    }

    // ------------------------------------------------------- Bäume, Schneemänner

    private void greenery() {
        plan.begin("Tannen, Schneemänner und Geschenke", 2);
        for (int side = 0; side < 4; side++) {
            for (int x : new int[] {-11, 11}) {
                Pos spot = Blueprint.turn(x, 0, -21, side);
                plan.at(spot.x(), spot.z(), 0);
                fir(side % 2 == 0 ? 6 : 7);
            }
            Pos left = Blueprint.turn(-7, 0, -21, side);
            plan.at(left.x(), left.z(), side);
            snowman();
            Pos right = Blueprint.turn(7, 0, -21, side);
            plan.at(right.x(), right.z(), side);
            bigGift(side);
        }
    }

    private void fir(int height) {
        for (int y = 2; y <= height; y++) {
            int reach = y == height ? 0 : (height - y) % 2 == 0 ? 1 : 2;
            if (y > height - 2) {
                reach = Math.min(reach, 1);
            }
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) {
                    if (Math.abs(x) + Math.abs(z) <= reach) {
                        boolean light = Math.abs(x) + Math.abs(z) == reach && Math.floorMod(x * 3 + z + y, 5) == 0;
                        plan.putIfFree(x, y, z, light ? "ochre_froglight" : LEAVES);
                    }
                }
            }
        }
        plan.fill(0, 1, 0, 0, height - 1, 0, "spruce_log");
        plan.put(0, height + 1, 0, "snow[layers=3]");
    }

    private void snowman() {
        plan.fill(-1, 1, -1, 1, 2, 1, "snow_block");
        plan.put(0, 3, 0, "snow_block");
        plan.put(-1, 3, 0, "spruce_fence");
        plan.put(1, 3, 0, "spruce_fence");
        plan.put(0, 4, 0, "carved_pumpkin[facing=south]");
        plan.put(0, 5, 0, "black_wool");
        plan.put(0, 2, 1, "coal_block");
    }

    private void bigGift(int color) {
        String[][] papers = {{"red_concrete", "gold_block"}, {"green_concrete", "red_concrete"},
            {"light_blue_concrete", "white_concrete"}, {"white_concrete", "red_concrete"}};
        String[] paper = papers[color % papers.length];
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                plan.fill(x, 1, z, x, 3, z, x == 0 || z == 0 ? paper[1] : paper[0]);
            }
        }
        plan.put(0, 4, 0, paper[1]);
        plan.put(-1, 4, 0, paper[1].equals("gold_block") ? "yellow_carpet" : paper[1].replace("concrete", "carpet"));
        plan.put(1, 4, 0, paper[1].equals("gold_block") ? "yellow_carpet" : paper[1].replace("concrete", "carpet"));
    }

    // ------------------------------------------------------------ Lichterketten

    private void lights() {
        plan.begin("Lichterketten", 3);
        for (int side = 0; side < 4; side++) {
            plan.at(0, 0, side);
            plan.put(-10, 1, -10, "stone_bricks");
            plan.fill(-10, 2, -10, -10, 8, -10, "spruce_fence");
            plan.put(-10, 9, -10, "gold_block");
            plan.put(-10, 10, -10, "lantern");
            // Durchhängend von Mast zu Mast
            for (int x = -9; x <= 9; x++) {
                int y = 6 + (int) Math.round(2.4 * x * x / 100.0);
                plan.put(x, y, -10, "iron_chain[axis=x]");
                if (Math.floorMod(x, 3) == 0) {
                    plan.put(x, y - 1, -10, "lantern[hanging=true]");
                } else if (Math.floorMod(x, 3) == 1) {
                    plan.put(x, y, -10, x % 2 == 0 ? "red_stained_glass" : "ochre_froglight");
                }
            }
        }
        // Laternen entlang der Wege zu den Toren
        for (int side : new int[] {0, 2}) {
            for (int x : new int[] {-4, 4}) {
                Pos spot = Blueprint.turn(x, 0, -19, side);
                plan.at(spot.x(), spot.z(), 0);
                plan.put(0, 1, 0, "stone_bricks");
                plan.put(0, 2, 0, "spruce_fence");
                plan.put(0, 3, 0, "spruce_fence");
                plan.put(0, 4, 0, "lantern");
            }
        }
    }

    // -------------------------------------------------------------------- Zaun

    private void fence() {
        plan.begin("Zaun", 2);
        for (Pos pos : floor.keySet()) {
            int x = pos.x();
            int z = pos.z();
            boolean rim = !inside(x + 1, z) || !inside(x - 1, z) || !inside(x, z + 1) || !inside(x, z - 1);
            if (!rim || Math.abs(x) <= 6) {
                continue;
            }
            boolean post = Math.floorMod(x + z, 6) == 0;
            plan.putIfFree(x, 1, z, post ? "stripped_spruce_log" : "spruce_fence");
            plan.putIfFree(x, 2, z, post ? "lantern" : "snow[layers=1]");
        }
    }
}
