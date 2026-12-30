package io.github.trytobeatthemaster.serverplugin.rennen;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Bauplan einer Strecke samt verschneiter Landschaft. Rechnet nur, setzt keine Blöcke,
 * und darf deshalb abseits des Haupt-Threads laufen.
 */
final class Scenery {

    record Pos(int x, int y, int z) {
    }

    /** So weit reicht die Landschaft neben der Strecke. */
    static final int REACH = 28;
    /** Höhenbereich, in dem gebaut wird. */
    static final int BOTTOM = 84;
    static final int TOP = 150;

    private static final String SNOW = "snow_block";
    private static final String LEAVES = "spruce_leaves[persistent=true]";
    private static final String[] LIGHTS = {
        "shroomlight", "red_stained_glass", "sea_lantern", "lime_stained_glass", "shroomlight", "blue_stained_glass"};
    private static final String[][] WRAPPINGS = {
        {"red_concrete", "gold_block"}, {"lime_concrete", "red_concrete"}, {"light_blue_concrete", "white_concrete"},
        {"purple_concrete", "yellow_concrete"}, {"green_concrete", "gold_block"}};

    final int minX;
    final int minZ;
    final int maxX;
    final int maxZ;

    private final Track track;
    private final boolean trail;
    private final Map<Pos, String> blocks = new HashMap<>();
    private final int[][] ground;
    private final double[][] roadDistance;
    private final double[][] deckDistance;

    /** trail: Reitweg statt Eisbahn, mit höherer Bande. */
    Scenery(Track track, boolean trail) {
        this.track = track;
        this.trail = trail;
        double[] box = {1e9, 1e9, -1e9, -1e9};
        for (int i = 0; i < track.length; i++) {
            box[0] = Math.min(box[0], track.x(i));
            box[1] = Math.min(box[1], track.z(i));
            box[2] = Math.max(box[2], track.x(i));
            box[3] = Math.max(box[3], track.z(i));
        }
        minX = (int) box[0] - REACH - 2;
        minZ = (int) box[1] - REACH - 2;
        maxX = (int) box[2] + REACH + 2;
        maxZ = (int) box[3] + REACH + 2;
        ground = new int[maxX - minX + 1][maxZ - minZ + 1];
        roadDistance = new double[ground.length][ground[0].length];
        deckDistance = new double[ground.length][ground[0].length];
        for (int[] column : ground) {
            Arrays.fill(column, Integer.MIN_VALUE);
        }
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                column(cx, cz);
            }
        }
        startArch();
        track.hurdles.forEach(this::hurdle);
        if (track.starGate >= 0) {
            starGate();
        }
        decorateRoadside();
        decorateLandscape();
    }

    Map<Pos, String> blocks() {
        return blocks;
    }

    // ------------------------------------------------------------- Landschaft

    private void column(int cx, int cz) {
        int road = -1;
        int deck = -1;
        double roadBest = Double.POSITIVE_INFINITY;
        double deckBest = Double.POSITIVE_INFINITY;
        double weights = 0;
        double heights = 0;
        for (int i = 0; i < track.length; i++) {
            double dx = cx + 0.5 - track.x(i);
            double dz = cz + 0.5 - track.z(i);
            double square = dx * dx + dz * dz;
            if (track.isBridge(i)) {
                if (square < deckBest) {
                    deckBest = square;
                    deck = i;
                }
                continue;
            }
            if (square < roadBest) {
                roadBest = square;
                road = i;
            }
            double weight = 1 / (square * square + 1);
            weights += weight;
            heights += weight * track.y(i);
        }
        double distance = Math.sqrt(roadBest);
        double deckDistanceHere = Math.sqrt(deckBest);
        roadDistance[cx - minX][cz - minZ] = distance;
        deckDistance[cx - minX][cz - minZ] = deckDistanceHere;

        int corridor = track.halfWidth + Track.SHOULDER + 1;
        // Auf der Brücke endet die Bodenstrecke, dort zählt das Deck
        boolean onDeck = deck >= 0 && deckDistanceHere <= track.halfWidth + 1.5 && isBeside(deck, cx, cz);
        if (distance <= REACH - 2 + hash(cx / 3, cz / 3, 4) && !track.isCanyon(road)) {
            if (distance <= corridor && isBeside(road, cx, cz)) {
                road(cx, cz, road, distance);
            } else {
                double blend = Math.clamp((distance - corridor) / 14, 0, 1);
                double hills = 3.2 * (Math.sin(cx * 0.09 + 1) + Math.sin(cz * 0.11) + Math.sin((cx + cz) * 0.05)) + 1.5;
                double height = heights / weights + blend * Math.max(-3, hills);
                if (deckDistanceHere <= corridor + 1) {
                    height = Math.min(height, track.y(deck) - 3);
                }
                surface(cx, cz, height, SNOW);
            }
        }
        if (onDeck) {
            deck(cx, cz, deck, deckDistanceHere);
        }
    }

    /** Neben dem Messpunkt und nicht vor oder hinter dem Ende eines Abschnitts. */
    private boolean isBeside(int i, int cx, int cz) {
        double angle = Math.toRadians(track.yaw(i));
        double along = -Math.sin(angle) * (cx + 0.5 - track.x(i)) + Math.cos(angle) * (cz + 0.5 - track.z(i));
        return Math.abs(along) < 1;
    }

    /** Schneeschichten machen Steigungen glatt statt stufig. */
    private void surface(int cx, int cz, double height, String material) {
        int full = (int) Math.floor(height + 1e-6);
        int layers = (int) Math.round((height - full) * 8);
        if (layers == 8) {
            full++;
            layers = 0;
        }
        put(cx, full - 1, cz, layers == 0 ? material : SNOW);
        if (layers > 0) {
            put(cx, full, cz, "snow[layers=" + layers + "]");
        }
        int depth = 3 + hash(cx, cz, 3);
        for (int d = 2; d <= depth; d++) {
            put(cx, full - d, cz, d == depth ? "packed_ice" : SNOW);
        }
        ground[cx - minX][cz - minZ] = layers > 0 ? full + 1 : full;
    }

    private void road(int cx, int cz, int i, double distance) {
        double height = track.y(i);
        int block = (int) Math.floor(height + 1e-6);
        double width = track.halfWidth;
        boolean narrow = track.isTunnel(i);
        if (distance > width && distance <= width + Track.SHOULDER) {
            surface(cx, cz, height, SNOW);
        } else if (distance > width) {
            surface(cx, cz, Math.floor(height), SNOW);
            int rail = trail ? 2 : 1;
            for (int up = 0; up < rail; up++) {
                put(cx, block + up, cz, stripe(i));
            }
            ground[cx - minX][cz - minZ] = block + rail;
        } else if (distance > width - 1 && !trail) {
            // Randstein, auch an Steigungen gut zu sehen
            surface(cx, cz, Math.round(height), stripe(i));
        } else {
            surface(cx, cz, height, paving(cx, cz, i, distance));
            if (onBoostPad(i, distance)) {
                String pad = Math.floorMod(i, 2) == 0 ? "gold_block" : "orange_concrete";
                put(cx, ground[cx - minX][cz - minZ] - 1, cz, pad);
            }
        }
        if (narrow) {
            tunnel(cx, cz, block, i, distance);
        }
    }

    private boolean onBoostPad(int i, double distance) {
        return distance <= 2 && track.boostPads.stream().anyMatch(pad -> track.wrap(i - pad) < 5);
    }

    private String paving(int cx, int cz, int i, double distance) {
        if (track.wrap(i + 1) < 3) {
            return (cx + cz) % 2 == 0 ? "black_concrete" : "white_concrete";
        }
        if (trail) {
            return switch (hash(cx, cz, 5)) {
                case 0 -> "coarse_dirt";
                case 1, 2 -> "packed_mud";
                default -> "dirt_path";
            };
        }
        return distance < 0.8 && i % 8 < 4 ? "blue_ice" : "packed_ice";
    }

    private static String stripe(int i) {
        return i / 3 % 2 == 0 ? "red_concrete" : "white_concrete";
    }

    private void tunnel(int cx, int cz, int block, int i, double distance) {
        double radius = track.halfWidth + 2;
        if (distance > radius) {
            return;
        }
        int from = (int) (3 + 0.6 * Math.sqrt(radius * radius - distance * distance));
        double inner = Math.max(0, distance - 1.3);
        int to = distance > radius - 1.2 ? from + 3 : (int) (3 + 0.6 * Math.sqrt(radius * radius - inner * inner));
        String shell = i % 10 == 0 ? "sea_lantern" : hash(cx, cz, 3) == 0 ? "blue_ice" : "packed_ice";
        for (int up = distance > radius - 1.2 ? 0 : from; up <= to; up++) {
            put(cx, block + up, cz, shell);
        }
    }

    private void deck(int cx, int cz, int i, double distance) {
        int block = (int) Math.floor(track.y(i) + 1e-6);
        String material = distance > track.halfWidth ? stripe(i)
            : distance > track.halfWidth - 1 ? "spruce_planks" : "packed_ice";
        put(cx, block - 1, cz, material);
        put(cx, block - 2, cz, "spruce_planks");
        // Nur Schneeschichten über dem Deck entfernen, falls die Strecke dort noch steigt
        blocks.remove(new Pos(cx, block, cz));
        if (distance > track.halfWidth) {
            put(cx, block, cz, i % 12 == 0 ? "sea_lantern" : stripe(i));
        }
    }

    // ----------------------------------------------------------------- Aufbauten

    private void startArch() {
        int base = (int) Math.round(track.y(0));
        int side = track.halfWidth + 2;
        for (int lateral = -side * 2; lateral <= side * 2; lateral++) {
            Track.Point point = track.point(0, lateral / 2.0);
            int px = (int) Math.floor(point.x());
            int pz = (int) Math.floor(point.z());
            if (Math.abs(lateral) >= side * 2 - 1) {
                for (int up = 0; up < 8; up++) {
                    put(px, base + up, pz, up / 2 % 2 == 0 ? "red_concrete" : "white_concrete");
                }
            }
            put(px, base + 8, pz, "gold_block");
            put(px, base + 7, pz, LIGHTS[Math.floorMod(lateral / 2, LIGHTS.length)]);
            put(px, base + 9, pz, lateral / 2 % 2 == 0 ? "white_concrete" : "black_concrete");
        }
    }

    /** Zwei Blöcke dicke Hecke quer über den Weg, rechts einen Block höher. */
    private void hurdle(int at) {
        int base = (int) Math.floor(track.y(at) + 1e-6);
        for (int along = 0; along <= 2; along++) {
            for (int lateral = -track.halfWidth * 2 - 6; lateral <= track.halfWidth * 2 + 6; lateral++) {
                Track.Point point = track.point(at + along * 0.5, lateral / 2.0);
                int height = lateral > 2 ? 3 : 2;
                for (int up = 0; up < height; up++) {
                    put((int) Math.floor(point.x()), base + up, (int) Math.floor(point.z()),
                        up == height - 1 ? SNOW : LEAVES);
                }
            }
        }
    }

    private void starGate() {
        int side = track.halfWidth + 1;
        for (int degrees = 0; degrees <= 180; degrees += 3) {
            double angle = Math.toRadians(degrees);
            Track.Point point = track.point(track.starGate, Math.cos(angle) * side);
            put((int) Math.floor(point.x()), (int) (track.y(track.starGate) + Math.sin(angle) * 7),
                (int) Math.floor(point.z()), degrees / 9 % 2 == 0 ? "gold_block" : "sea_lantern");
        }
    }

    // ----------------------------------------------------------------------- Deko

    private void decorateRoadside() {
        int kind = 0;
        for (int i = 10; i < track.length - 8; i += 11) {
            double side = (kind % 2 == 0 ? 1 : -1) * (track.halfWidth + Track.SHOULDER + 4.0);
            Track.Point point = track.point(i, side);
            decorate((int) Math.floor(point.x()), (int) Math.floor(point.z()), kind % 5, kind, 3);
            kind++;
        }
    }

    private void decorateLandscape() {
        for (int gx = minX; gx < maxX; gx += 8) {
            for (int gz = minZ; gz < maxZ; gz += 8) {
                int cx = gx + hash(gx, gz, 7);
                int cz = gz + hash(gz, gx, 7);
                int pick = hash(gx + 3, gz + 5, 12);
                decorate(cx, cz, pick == 0 ? 5 : pick == 1 ? 2 : pick < 9 ? 6 : 0, pick + gx, pick == 0 ? 5 : 4);
            }
        }
    }

    private void decorate(int cx, int cz, int kind, int variant, int room) {
        if (cx < minX + 6 || cx > maxX - 6 || cz < minZ + 6 || cz > maxZ - 6) {
            return;
        }
        double free = track.halfWidth + Track.SHOULDER + room;
        int base = ground[cx - minX][cz - minZ];
        if (base == Integer.MIN_VALUE || roadDistance[cx - minX][cz - minZ] < free
            || deckDistance[cx - minX][cz - minZ] < free) {
            return;
        }
        switch (kind) {
            case 0 -> tree(cx, base, cz, 5, true);
            case 1 -> candyCane(cx, base, cz);
            case 2 -> present(cx, base, cz, variant);
            case 3 -> snowman(cx, base, cz);
            case 4 -> lamp(cx, base, cz);
            case 5 -> gingerbreadHouse(cx, base, cz);
            default -> tree(cx, base, cz, 7 + Math.floorMod(variant, 4), false);
        }
    }

    private void tree(int cx, int base, int cz, int height, boolean festive) {
        for (int up = 0; up < height; up++) {
            put(cx, base + up, cz, "spruce_log");
        }
        for (int up = 2; up <= height; up++) {
            int radius = up == height ? 0 : Math.min(3, (height - up + 1) / 2 + (height - up) % 2);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if ((dx != 0 || dz != 0 || up == height) && dx * dx + dz * dz <= radius * radius + 1) {
                        boolean light = festive && hash(cx + dx + up, cz + dz, 6) == 0;
                        putIfFree(cx + dx, base + up, cz + dz, light ? LIGHTS[hash(dx + 9, dz + up, 6)] : LEAVES);
                    }
                }
            }
        }
        put(cx, base + height + 1, cz, festive ? "gold_block" : "snow[layers=2]");
    }

    private void candyCane(int cx, int base, int cz) {
        for (int up = 0; up < 6; up++) {
            put(cx, base + up, cz, up % 2 == 0 ? "red_concrete" : "white_concrete");
        }
        put(cx + 1, base + 6, cz, "red_concrete");
        put(cx + 2, base + 5, cz, "white_concrete");
        put(cx, base + 6, cz, "red_concrete");
        put(cx + 2, base + 6, cz, "white_concrete");
    }

    private void present(int cx, int base, int cz, int variant) {
        String[] colors = WRAPPINGS[Math.floorMod(variant, WRAPPINGS.length)];
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int up = -1; up <= 2; up++) {
                    put(cx + dx, base + up, cz + dz, dx == 0 || dz == 0 ? colors[1] : colors[0]);
                }
            }
        }
        put(cx, base + 3, cz, colors[1]);
    }

    private void snowman(int cx, int base, int cz) {
        put(cx, base, cz, SNOW);
        put(cx, base + 1, cz, SNOW);
        put(cx, base + 2, cz, "jack_o_lantern");
        put(cx, base + 3, cz, "black_wool");
    }

    private void lamp(int cx, int base, int cz) {
        for (int up = 0; up < 4; up++) {
            put(cx, base + up, cz, "spruce_fence");
        }
        put(cx, base + 4, cz, "gold_block");
        put(cx, base + 5, cz, "lantern");
    }

    private void gingerbreadHouse(int cx, int base, int cz) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                for (int up = -3; up <= 3; up++) {
                    if (wall || up < 0) {
                        boolean window = !corner && up == 1 && (Math.abs(dx) == 1 || Math.abs(dz) == 1);
                        put(cx + dx, base + up, cz + dz, corner ? "white_concrete"
                            : window ? "orange_stained_glass" : "brown_terracotta");
                    }
                }
                int roof = 4 + (3 - Math.abs(dx));
                put(cx + dx, base + roof, cz + dz, dx % 2 == 0 ? SNOW : "pink_concrete");
                for (int up = 4; wall && up < roof; up++) {
                    put(cx + dx, base + up, cz + dz, "brown_terracotta");
                }
            }
        }
        put(cx, base + 2, cz, "shroomlight");
    }

    // ------------------------------------------------------------------ Helfer

    /** Fester Zufallswert je Ort, damit der Bauplan immer gleich ausfällt. */
    private static int hash(int a, int b, int size) {
        int mixed = a * 73_856_093 ^ b * 19_349_663;
        mixed = (mixed ^ mixed >>> 13) * 1_274_126_177;
        return Math.floorMod(mixed ^ mixed >>> 16, size);
    }

    private void put(int bx, int by, int bz, String block) {
        blocks.put(new Pos(bx, by, bz), block);
    }

    private void putIfFree(int bx, int by, int bz, String block) {
        blocks.putIfAbsent(new Pos(bx, by, bz), block);
    }
}
