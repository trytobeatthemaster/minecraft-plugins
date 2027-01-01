package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Piece.Tile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bukkit.Material;

/** Bauplan für ein Stück Weg oder eine Reihe Laternen. Koordinaten von der Mitte des Bauplatzes aus, y = 0 ist seine Höhe. */
final class RoadPlan implements BuildPlan {

    /** Belag und wie oft er vorkommt, von 100. */
    private record Mix(String block, int share) {
    }

    private static final List<Mix> TRODDEN = List.of(new Mix("dirt_path", 62), new Mix("coarse_dirt", 24), new Mix("gravel", 14));
    private static final List<Mix> COBBLED = List.of(new Mix("cobblestone", 46), new Mix("andesite", 24), new Mix("stone_bricks", 18),
        new Mix("mossy_cobblestone", 6), new Mix("gravel", 6));
    private static final List<Mix> BRICKED = List.of(new Mix("bricks", 52), new Mix("packed_mud", 28), new Mix("mud_bricks", 20));
    private static final String JETTY = "spruce_planks";
    private static final List<String> LAMP = List.of("cobblestone_wall", "spruce_fence", "spruce_fence", "lantern");

    private static final Set<String> FLOORS = Stream.of(TRODDEN, COBBLED, BRICKED).flatMap(List::stream).map(Mix::block)
        .collect(Collectors.toUnmodifiableSet());

    private final Parcel parcel;
    private final int extent;
    /** Belag, der erste ist zuerst dran */
    private final Map<Pos, String> floor = new LinkedHashMap<>();
    private final Part above;
    private final Map<Long, Integer> levels = new HashMap<>();
    private final Set<Long> wet = new HashSet<>();
    private Routes routes;

    private RoadPlan(Parcel parcel, String title) {
        this.parcel = parcel;
        extent = Math.max(parcel.width(), parcel.depth()) / 2 + 1;
        above = new Part(title, 2);
    }

    /** Daraus sind Wege, auch die der Karte. */
    static boolean isFloor(Material material) {
        return FLOORS.contains(material.getKey().getKey());
    }

    /** Ein ausgetretener Weg. Wo auf der Karte schon einer liegt, bleibt er. */
    static RoadPlan path(Parcel parcel, Piece piece, Field field) {
        RoadPlan plan = new RoadPlan(parcel, "Weg");
        plan.pave(piece, field, TRODDEN, true);
        return plan.done();
    }

    /** Der ausgetretene Weg, der unter dem Pflaster liegt, falls er schon da ist. */
    static Map<Pos, String> trodden(Parcel parcel, Piece piece, Field field) {
        return path(parcel, piece, field).floor;
    }

    /** Fester Belag mit Stufen, wo es bergauf geht. */
    static RoadPlan paved(Parcel parcel, Piece piece, Field field, Style style) {
        RoadPlan plan = new RoadPlan(parcel, "Stufen");
        plan.pave(piece, field, style == Style.KANALHAFEN ? BRICKED : COBBLED, false);
        plan.steps(piece, style == Style.KANALHAFEN ? "brick_stairs" : "cobblestone_stairs");
        return plan.done();
    }

    /** @param posts unter jeder steht eine Laterne */
    static RoadPlan lamps(Parcel parcel, List<Tile> posts) {
        RoadPlan plan = new RoadPlan(parcel, "Laternen");
        for (Tile post : posts) {
            Pos foot = plan.at(post);
            plan.levels.put(key(foot.x(), foot.z()), foot.y());
            for (int i = 0; i < LAMP.size(); i++) {
                plan.above.blocks.put(new Pos(foot.x(), foot.y() + 1 + i, foot.z()), LAMP.get(i));
            }
        }
        return plan.done();
    }

    private Pos at(Tile tile) {
        return new Pos(tile.x() - parcel.x(), tile.y() - parcel.floor(), tile.z() - parcel.z());
    }

    private void pave(Piece piece, Field field, List<Mix> mix, boolean keepsOld) {
        for (Tile tile : piece.cells()) {
            if (keepsOld && isThere(tile, field)) {
                continue;
            }
            Pos pos = at(tile);
            boolean water = field.wet(tile.x(), tile.z());
            levels.put(key(pos.x(), pos.z()), pos.y());
            floor.put(pos, water ? JETTY : pick(mix, tile.x(), tile.z()));
            if (water) {
                wet.add(key(pos.x(), pos.z()));
            }
        }
    }

    /** Liegt genau hier schon ein Weg? */
    static boolean isThere(Tile tile, Field field) {
        return field.paved(tile.x(), tile.z()) && field.ground(tile.x(), tile.z()) == tile.y();
    }

    /** Immer derselbe Belag an derselben Stelle, in kleinen Flecken statt als Rauschen. */
    private static String pick(List<Mix> mix, int x, int z) {
        long hash = (Math.floorDiv(x, 2) * 73856093L ^ Math.floorDiv(z + (x & 1), 2) * 19349663L) * 0x9E3779B97F4A7C15L;
        int roll = (int) Math.floorMod(hash >>> 32, 100L);
        for (Mix one : mix) {
            roll -= one.share;
            if (roll < 0) {
                return one.block;
            }
        }
        return mix.getFirst().block;
    }

    private void steps(Piece piece, String stairs) {
        for (Tile tile : piece.cells()) {
            Pos pos = at(tile);
            for (Side side : Side.values()) {
                Integer up = levels.get(key(pos.x() + side.dx, pos.z() + side.dz));
                Integer down = levels.get(key(pos.x() - side.dx, pos.z() - side.dz));
                if (up != null && up == pos.y() + 1 && down != null && down <= pos.y()) {
                    above.blocks.put(new Pos(pos.x(), pos.y() + 1, pos.z()), stairs + "[facing=" + side.key() + "]");
                    break;
                }
            }
        }
    }

    private RoadPlan done() {
        Set<Long> posts = new HashSet<>();
        above.blocks.forEach((pos, block) -> {
            if (!block.contains("stairs")) {
                posts.add(key(pos.x(), pos.z()));
            }
        });
        Pos start = levels.keySet().stream().sorted().map(at -> new Pos((int) (at >> 32), 1, at.intValue()))
            .filter(pos -> !posts.contains(key(pos.x(), pos.z()))).findFirst().orElse(new Pos(extent, 1, extent));
        routes = new Routes((x, z) -> !posts.contains(key(x, z)), extent, start);
        return this;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xffffffffL;
    }

    /** Es gibt nichts zu tun, weil dort schon ein Weg liegt. */
    boolean isEmpty() {
        return levels.isEmpty();
    }

    @Override
    public int extent() {
        return extent;
    }

    @Override
    public List<Part> parts() {
        return above.blocks.isEmpty() ? List.of() : List.of(above);
    }

    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return List.copyOf(floor.entrySet());
    }

    @Override
    public Routes routes() {
        return routes;
    }

    @Override
    public String blockAt(Pos pos) {
        String block = floor.get(pos);
        return block == null ? above.blocks.get(pos) : block;
    }

    @Override
    public boolean usesColumn(int x, int z) {
        return levels.containsKey(key(x, z));
    }

    @Override
    public int level(int x, int z) {
        return levels.getOrDefault(key(x, z), 0);
    }

    /** Über Wasser liegt der Weg als Steg auf, darunter bleibt es frei. */
    @Override
    public boolean fills(int x, int z) {
        return !wet.contains(key(x, z));
    }

    @Override
    public int crew() {
        return 3;
    }

    @Override
    public int duration() {
        return Math.clamp((floor.size() + above.blocks.size()) * 6L, 300, 1900);
    }
}
