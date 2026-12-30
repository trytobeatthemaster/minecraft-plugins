package io.github.trytobeatthemaster.serverplugin.schneeball;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bauplan der Schneeinsel, relativ zur Mitte des Bodens (0,0,0).
 * Bewusst ohne Bukkit, damit sich der Plan testen lässt.
 */
final class ArenaPlan {

    static final int RADIUS = 24;
    /** Alles liegt waagerecht innerhalb dieses Abstands zur Mitte. */
    static final int EXTENT = 26;
    static final int BOTTOM = -12;
    static final int TOP = 17;

    private static final int SPAWN_RADIUS = 19;
    private static final String SNOW = "snow_block";
    private static final String LEAVES = "spruce_leaves[persistent=true]";
    private static final String[] LIGHTS = {
        "shroomlight", "red_stained_glass", "sea_lantern", "lime_stained_glass", "shroomlight", "blue_stained_glass"};
    private static final String[][] WRAPPINGS = {
        {"red_concrete", "gold_block"}, {"lime_concrete", "red_concrete"}, {"light_blue_concrete", "white_concrete"},
        {"purple_concrete", "yellow_concrete"}, {"green_concrete", "gold_block"}, {"white_concrete", "red_concrete"}};

    record Pos(int x, int y, int z) {
    }

    private final Map<Pos, String> blocks = new LinkedHashMap<>();

    ArenaPlan() {
        ground();
        bigTree();
        for (int i = 0; i < 3; i++) {
            fort(i * 120);
            snowman(i * 120 + 60);
            smallTree(i * 120 + 40);
            smallTree(i * 120 + 80);
            present(i * 120 + 30, 14, i * 2);
            present(i * 120 + 90, 14, i * 2 + 1);
        }
        gingerbreadHouse();
        igloo();
        sleigh();
        garland();
    }

    Map<Pos, String> blocks() {
        return blocks;
    }

    /** Von der Mitte nach außen, damit die Insel sichtbar wächst. */
    List<Map.Entry<Pos, String>> buildOrder() {
        return blocks.entrySet().stream().sorted(Comparator.comparingDouble(
            entry -> Math.hypot(entry.getKey().x(), entry.getKey().z()) + entry.getKey().y() * 0.5)).toList();
    }

    /** Verteilt die Spieler gleichmäßig. Zu dritt startet jeder hinter seiner eigenen Schneeburg. */
    Pos spawn(int index, int count) {
        Pos spot = polar(360.0 * index / count, SPAWN_RADIUS);
        return isFree(spot) ? spot : randomSpot();
    }

    Pos randomSpot() {
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < 200; i++) {
            Pos spot = polar(random.nextDouble(360), random.nextDouble(9, 21));
            if (isFree(spot)) {
                return spot;
            }
        }
        return polar(0, SPAWN_RADIUS);
    }

    /** Fester Boden und freier Himmel, damit man landen kann und Geschenke ankommen. */
    boolean isFree(Pos spot) {
        if (!blocks.containsKey(new Pos(spot.x(), 0, spot.z()))) {
            return false;
        }
        for (int y = 1; y <= TOP; y++) {
            if (blocks.containsKey(new Pos(spot.x(), y, spot.z()))) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- Boden

    private void ground() {
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double distance = Math.hypot(x, z);
                if (distance > RADIUS) {
                    continue;
                }
                put(x, 0, z, floor(x, z, distance));
                int depth = (int) ((RADIUS - distance) / 3);
                for (int d = 1; d <= depth; d++) {
                    put(x, -d, z, d <= 2 ? SNOW : "blue_ice");
                }
                // Eiszapfen, die man von unten über sich hängen sieht
                int noise = Math.floorMod(x * 31 + z * 17 + x * z, 11);
                for (int d = 1; noise < 3 && d <= noise + 1; d++) {
                    put(x, -depth - d, z, "packed_ice");
                }
            }
        }
    }

    private static String floor(int x, int z, double distance) {
        if (distance >= 5 && distance <= 8) {
            return "packed_ice";
        }
        // Rot-weißer Bonbonwirbel zwischen Eisbahn und Rand
        if (distance > 8 && distance < 22.5) {
            double swirl = Math.toDegrees(Math.atan2(z, x)) + 360 + distance * 7;
            if (Math.floorMod((int) Math.floor(swirl / 15), 4) == 0) {
                return "red_concrete";
            }
        }
        return SNOW;
    }

    // ----------------------------------------------------------------- Deko

    private void bigTree() {
        int[] radii = {4, 4, 3, 4, 3, 2, 3, 2, 1};
        for (int i = 0; i < radii.length; i++) {
            int y = 3 + i;
            for (int x = -radii[i]; x <= radii[i]; x++) {
                for (int z = -radii[i]; z <= radii[i]; z++) {
                    double distance = Math.hypot(x, z);
                    if (distance > radii[i] + 0.3) {
                        continue;
                    }
                    int pattern = distance > radii[i] - 0.8 ? Math.floorMod(x * 7 + z * 13 + y * 5, 9) : -1;
                    put(x, y, z, switch (pattern) {
                        case 0 -> "shroomlight";
                        case 3 -> "gold_block";
                        case 5 -> "red_concrete";
                        case 7 -> "light_blue_concrete";
                        default -> LEAVES;
                    });
                }
            }
        }
        for (int y = 1; y < 11; y++) {
            put(0, y, 0, "spruce_log");
        }
        // Stern
        put(0, 12, 0, "gold_block");
        put(0, 13, 0, "sea_lantern");
        put(0, 14, 0, "gold_block");
        for (int side : new int[] {-1, 1}) {
            put(side, 13, 0, "gold_block");
            put(0, 13, side, "gold_block");
        }
        // Kleine Geschenke unterm Baum
        String[] wool = {"red_wool", "lime_wool", "yellow_wool", "light_blue_wool", "magenta_wool", "white_wool"};
        for (int i = 0; i < 6; i++) {
            Pos spot = polar(i * 60 + 15, 3);
            put(spot.x(), 1, spot.z(), wool[i]);
            put(spot.x(), 2, spot.z(), wool[(i + 3) % 6].replace("wool", "carpet"));
        }
    }

    /** Schneewall quer zur Mitte, an beiden Enden eine Zuckerstange. */
    private void fort(double degrees) {
        for (int side = -3; side <= 3; side++) {
            for (int y = 1; y <= 2; y++) {
                beside(degrees, 16, side, y, SNOW);
            }
        }
        for (int side : new int[] {-4, 4}) {
            for (int y = 1; y <= 5; y++) {
                beside(degrees, 16, side, y, y % 2 == 0 ? "white_concrete" : "red_concrete");
            }
            beside(degrees, 16, side - Integer.signum(side), 5, "white_concrete");
        }
    }

    private void snowman(double degrees) {
        for (int side = -1; side <= 1; side++) {
            beside(degrees, 11, side, 1, SNOW);
        }
        beside(degrees, 11, 0, 2, SNOW);
        beside(degrees, 11, 0, 3, "jack_o_lantern");
        beside(degrees, 11, 0, 4, "black_wool");
    }

    private void smallTree(double degrees) {
        Pos base = polar(degrees, 20);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                boolean corner = x != 0 && z != 0;
                put(base.x() + x, 3, base.z() + z, corner && x == z ? "shroomlight" : LEAVES);
                if (!corner) {
                    put(base.x() + x, 4, base.z() + z, LEAVES);
                }
            }
        }
        for (int y = 1; y <= 4; y++) {
            put(base.x(), y, base.z(), "spruce_log");
        }
        put(base.x(), 5, base.z(), LEAVES);
        put(base.x(), 6, base.z(), "gold_block");
    }

    /** Großes Geschenk mit Schleife, zugleich Deckung. */
    private void present(double degrees, double radius, int wrapping) {
        Pos corner = polar(degrees, radius);
        String[] colors = WRAPPINGS[wrapping % WRAPPINGS.length];
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = 1; y <= 2; y++) {
                    put(corner.x() + x, y, corner.z() + z, x == 0 || z == 0 ? colors[1] : colors[0]);
                }
            }
        }
        put(corner.x(), 3, corner.z(), colors[1]);
    }

    /** Lebkuchenhaus mit offener Tür zur Mitte. */
    private void gingerbreadHouse() {
        Pos center = polar(60, 18);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                boolean corner = Math.abs(x) == 2 && Math.abs(z) == 2;
                boolean wall = Math.abs(x) == 2 || Math.abs(z) == 2;
                for (int y = 1; wall && y <= 3; y++) {
                    boolean door = z == -2 && x == 0 && y <= 2;
                    boolean window = !corner && y == 2 && (x == 0 || z == 0);
                    if (!door) {
                        put(center.x() + x, y, center.z() + z,
                            corner ? (y % 2 == 0 ? "white_concrete" : "red_concrete")
                                : window ? "orange_stained_glass" : "brown_terracotta");
                    }
                }
                put(center.x() + x, 4, center.z() + z, wall && (x + z) % 2 == 0 ? "pink_concrete" : SNOW);
                if (!wall) {
                    put(center.x() + x, 5, center.z() + z, SNOW);
                }
            }
        }
        put(center.x(), 4, center.z(), "shroomlight");
        put(center.x(), 6, center.z(), "red_concrete");
    }

    /** Begehbares Iglu mit Eingang zur Mitte. */
    private void igloo() {
        Pos center = polar(300, 18);
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = 1; y <= 4; y++) {
                    double distance = Math.sqrt(x * x + z * z + (y - 1) * (y - 1));
                    boolean door = z > 0 && x == 0 && y <= 2;
                    if (distance > 2.5 && distance <= 3.5 && !door) {
                        put(center.x() + x, y, center.z() + z, (x + y + z) % 4 == 0 ? "packed_ice" : SNOW);
                    }
                }
            }
        }
    }

    /** Der Schlitten fliegt über der Insel, gezogen von drei Rentieren. */
    private void sleigh() {
        int y = 11;
        int z = 13;
        for (int x = -9; x <= -5; x++) {
            for (int side = -1; side <= 1; side++) {
                put(x, y, z + side, "red_concrete");
                if (side != 0 || x == -9) {
                    put(x, y + 1, z + side, x == -9 || x == -5 ? "gold_block" : "red_concrete");
                }
            }
        }
        put(-6, y + 1, z, "red_wool");
        put(-6, y + 2, z, "red_wool");
        put(-6, y + 3, z, "white_wool");
        put(-6, y + 4, z, "red_wool");
        put(-8, y + 1, z, "lime_wool");
        put(-8, y + 2, z, "yellow_wool");
        for (int deer = 0; deer < 3; deer++) {
            int x = -2 + deer * 4;
            put(x, y, z, "brown_wool");
            put(x + 1, y, z, "brown_wool");
            put(x + 1, y + 1, z, "brown_wool");
            put(x + 1, y + 2, z, "oak_fence");
            put(x + 2, y + 1, z, deer == 2 ? "redstone_block" : "brown_terracotta");
        }
    }

    /** Laternenpfähle am Rand, dazwischen durchhängende bunte Lichterketten. */
    private void garland() {
        for (int degrees = 0; degrees < 360; degrees++) {
            Pos spot = polar(degrees, RADIUS - 1);
            int step = degrees % 30;
            int y = 4 - (int) Math.round(Math.sin(Math.PI * step / 30));
            putIfAbsent(spot.x(), y, spot.z(), LIGHTS[(degrees / 3) % LIGHTS.length]);
        }
        for (int degrees = 0; degrees < 360; degrees += 30) {
            Pos spot = polar(degrees, RADIUS - 1);
            put(spot.x(), 1, spot.z(), SNOW);
            put(spot.x(), 2, spot.z(), "spruce_fence");
            put(spot.x(), 3, spot.z(), "spruce_fence");
            put(spot.x(), 4, spot.z(), "gold_block");
            put(spot.x(), 5, spot.z(), "lantern");
        }
    }

    // ---------------------------------------------------------------- Helfer

    private static Pos polar(double degrees, double radius) {
        double angle = Math.toRadians(degrees);
        return new Pos((int) Math.round(Math.cos(angle) * radius), 1, (int) Math.round(Math.sin(angle) * radius));
    }

    private void beside(double degrees, double radius, double side, int y, String block) {
        double angle = Math.toRadians(degrees);
        put((int) Math.round(Math.cos(angle) * radius - Math.sin(angle) * side), y,
            (int) Math.round(Math.sin(angle) * radius + Math.cos(angle) * side), block);
    }

    private void put(int x, int y, int z, String block) {
        blocks.put(new Pos(x, y, z), block);
    }

    private void putIfAbsent(int x, int y, int z, String block) {
        blocks.putIfAbsent(new Pos(x, y, z), block);
    }
}
