package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Thing;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Timber;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Tree;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Leaves;

/** Was der Förster über eine Stelle im Wald wissen muss: Steht der Baum noch, hat jemand gebaut, ist da Waldboden? */
final class ForestFloor {

    /** In diesem Umkreis um den Setzling darf nichts Gebautes stehen. */
    private static final int BUILT_REACH = 6;
    private static final int BUILT_HEIGHT = 8;
    /** So viel Luft braucht ein Setzling über sich. */
    private static final int HEADROOM = 5;
    /** Höher ist es kein Stumpf mehr. */
    private static final int STUMP_HEIGHT = 3;
    /** Tiefere Löcher füllt er nicht. */
    private static final int DEEPEST = 4;
    private static final int SHIFT = 2;
    private static final int MAX_LOOSE = 200;
    /** Weiter reicht keine Prüfung, so viel muss geladen sein. */
    private static final int LOADED = 10;

    enum State {
        /** Hier kann gepflanzt werden. */
        READY,
        /** Der Baum steht noch oder ist erst halb gefällt. */
        STANDING,
        /** Hier wächst schon wieder etwas. */
        GROWING,
        BUILT,
        /** Kein Waldboden oder kein Platz. */
        UNFIT,
        UNLOADED
    }

    /**
     * @param cells  Stellen der Setzlinge, nur bei READY
     * @param remove Holz des Stumpfs, das vorher weg muss
     */
    record Verdict(State state, List<Pos> cells, List<Pos> remove) {

        private static Verdict of(State state) {
            return new Verdict(state, List.of(), List.of());
        }
    }

    private final World world;

    ForestFloor(World world) {
        this.world = world;
    }

    /** Der Baum zu diesem Stammblock, null wenn er nicht gewachsen ist. */
    Tree tree(Wood wood, Block log) {
        return TreeScan.of(look(wood), new Pos(log.getX(), log.getY(), log.getZ()));
    }

    private TreeScan.Look look(Wood wood) {
        return (x, y, z) -> {
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                return Thing.OTHER;
            }
            Material material = world.getType(x, y, z);
            if (Tag.LEAVES.isTagged(material)) {
                return isGrown(x, y, z) ? Thing.LEAF : Thing.OTHER;
            }
            Wood here = Wood.ofLog(material.getKey().getKey());
            if (here != null && (wood == null || here == wood)) {
                return material == Material.MANGROVE_ROOTS ? Thing.ROOT : Thing.LOG;
            }
            return Area.isRock(material) ? Thing.GROUND : Thing.OTHER;
        };
    }

    private boolean isGrown(int x, int y, int z) {
        return world.getBlockData(x, y, z) instanceof Leaves leaves && !leaves.isPersistent();
    }

    boolean isLoaded(Stump stump) {
        for (int chunkX = stump.at().x() - LOADED >> 4; chunkX <= stump.at().x() + LOADED >> 4; chunkX++) {
            for (int chunkZ = stump.at().z() - LOADED >> 4; chunkZ <= stump.at().z() + LOADED >> 4; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    return false;
                }
            }
        }
        return true;
    }

    Verdict judge(Stump stump) {
        if (!isLoaded(stump)) {
            return Verdict.of(State.UNLOADED);
        }
        Set<Pos> remains = new HashSet<>(stump.remains());
        List<Pos> left = stump.remains().stream().filter(pos -> Wood.ofLog(name(pos)) == stump.wood()).toList();
        Integer around = level(stump);
        int level = around == null ? stump.at().y() : around;
        if (isStanding(stump, left, level)) {
            return Verdict.of(State.STANDING);
        }
        if (isBuiltUp(stump, remains, level)) {
            return Verdict.of(State.BUILT);
        }
        if (hasSapling(stump, level)) {
            return Verdict.of(State.GROWING);
        }
        if (around == null) {
            return Verdict.of(State.UNFIT);
        }
        for (int[] shift : SHIFTS) {
            List<Pos> cells = cells(stump, remains, stump.at().x() + shift[0], stump.at().z() + shift[1], level);
            if (cells != null) {
                int ground = cells.getFirst().y();
                return new Verdict(State.READY, cells, left.stream().filter(pos -> pos.y() >= ground).toList());
            }
        }
        return Verdict.of(State.UNFIT);
    }

    private static final int[][] SHIFTS = shifts();

    /** Die Stelle selbst zuerst, dann immer weiter daneben. */
    private static int[][] shifts() {
        List<int[]> all = new ArrayList<>();
        for (int x = -SHIFT; x <= SHIFT; x++) {
            for (int z = -SHIFT; z <= SHIFT; z++) {
                all.add(new int[] {x, z});
            }
        }
        all.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        return all.toArray(int[][]::new);
    }

    /** Hängt noch Laub am Holz, ragt der Stamm auf oder schwebt der Rest darüber? */
    private boolean isStanding(Stump stump, List<Pos> left, int level) {
        Set<Pos> seen = new HashSet<>();
        for (Pos pos : left) {
            if (seen.contains(pos)) {
                continue;
            }
            Timber timber = TreeScan.timber(look(stump.wood()), pos, MAX_LOOSE);
            seen.addAll(timber.wood());
            if (timber.isAlive() || timber.wood().stream().anyMatch(log -> log.y() >= level + STUMP_HEIGHT)) {
                return true;
            }
        }
        int width = stump.square() ? 2 : 1;
        for (int i = 0; i < width * width; i++) {
            for (int up = 0; up <= HEADROOM; up++) {
                Pos above = new Pos(stump.at().x() + i % width, level + up, stump.at().z() + i / width);
                if (!left.contains(above) && Wood.ofLog(name(above)) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isBuiltUp(Stump stump, Set<Pos> remains, int level) {
        Set<Pos> trees = new HashSet<>();
        for (int x = stump.at().x() - BUILT_REACH; x <= stump.at().x() + BUILT_REACH; x++) {
            for (int z = stump.at().z() - BUILT_REACH; z <= stump.at().z() + BUILT_REACH; z++) {
                for (int y = level - 2; y <= level + BUILT_HEIGHT; y++) {
                    Pos pos = new Pos(x, y, z);
                    if (Surroundings.isBuilt(world, x, y, z)) {
                        return true;
                    }
                    if (y < level || remains.contains(pos) || trees.contains(pos) || !Tag.LOGS.isTagged(world.getType(x, y, z))) {
                        continue;
                    }
                    // Stämme ohne Laub hat jemand hingestellt, etwa als Wand oder Zaun
                    Timber timber = TreeScan.timber(look(null), pos, MAX_LOOSE);
                    if (!timber.isAlive() && timber.wood().stream().noneMatch(remains::contains)) {
                        return true;
                    }
                    trees.addAll(timber.wood());
                }
            }
        }
        return false;
    }

    private boolean hasSapling(Stump stump, int level) {
        for (int x = -SHIFT; x <= SHIFT + 1; x++) {
            for (int z = -SHIFT; z <= SHIFT + 1; z++) {
                for (int y = level - DEEPEST; y <= level + 2; y++) {
                    if (Tag.SAPLINGS.isTagged(world.getType(stump.at().x() + x, y, stump.at().z() + z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Höhe über dem Waldboden rings um den Stumpf, null wenn dort kaum Waldboden ist. */
    private Integer level(Stump stump) {
        List<Integer> heights = new ArrayList<>();
        for (int reach = 2; reach <= 4; reach++) {
            for (int side = 0; side < 9; side++) {
                Integer top = side == 4 ? null
                    : soil(stump.wood(), stump.at().x() + (side % 3 - 1) * reach, stump.at().y(), stump.at().z() + (side / 3 - 1) * reach);
                if (top != null) {
                    heights.add(top);
                }
            }
        }
        if (heights.size() < 6) {
            return null;
        }
        heights.sort(null);
        return heights.get(heights.size() / 2) + 1;
    }

    /** Oberster Waldboden der Spalte nahe dieser Höhe. */
    private Integer soil(Wood wood, int x, int near, int z) {
        for (int y = near + DEEPEST + 1; y >= near - DEEPEST; y--) {
            Material material = world.getType(x, y, z);
            if (isSoil(material)) {
                return y;
            }
            if (!isOpen(wood, x, y, z) && Wood.ofLog(material.getKey().getKey()) == null) {
                return null;
            }
        }
        return null;
    }

    private boolean isOpen(Wood wood, int x, int y, int z) {
        return Surroundings.isSoft(world, x, y, z) || wood == Wood.MANGROVE && world.getType(x, y, z) == Material.WATER;
    }

    private List<Pos> cells(Stump stump, Set<Pos> remains, int x, int z, int level) {
        int width = stump.square() ? 2 : 1;
        int y = Integer.MIN_VALUE;
        int rim = Integer.MAX_VALUE;
        for (int dx = -1; dx <= width; dx++) {
            for (int dz = -1; dz <= width; dz++) {
                Integer top = soil(stump.wood(), x + dx, level - 1, z + dz);
                if (dx >= 0 && dx < width && dz >= 0 && dz < width) {
                    y = top == null ? y : Math.max(y, top + 1);
                } else {
                    rim = top == null ? Integer.MIN_VALUE : Math.min(rim, top + 1);
                }
            }
        }
        if (y == Integer.MIN_VALUE) {
            return null;
        }
        // Ein Loch ringsum im Boden füllt er bis zum Rand, am Hang schüttet er nichts auf
        y = Math.max(y, rim);
        List<Pos> cells = new ArrayList<>();
        for (int i = 0; i < width * width; i++) {
            Pos cell = new Pos(x + i % width, y, z + i / width);
            for (int up = 0; up <= HEADROOM; up++) {
                Pos above = cell.plus(0, up, 0);
                if (!isOpen(up == 0 ? stump.wood() : null, above.x(), above.y(), above.z()) && !remains.contains(above)) {
                    return null;
                }
            }
            if (hole(stump, remains, cell) == null) {
                return null;
            }
            cells.add(cell);
        }
        return cells;
    }

    /** Was unter dem Setzling mit Erde aufzufüllen ist, null wenn es zu tief ist oder etwas anderes im Weg liegt. */
    private List<Pos> hole(Stump stump, Set<Pos> remains, Pos cell) {
        List<Pos> hole = new ArrayList<>();
        for (int down = 1; down <= DEEPEST + 1; down++) {
            Pos below = cell.plus(0, -down, 0);
            Material material = world.getType(below.x(), below.y(), below.z());
            if (isSoil(material) || down > 1 && Area.isRock(material)) {
                return hole;
            }
            if (!isOpen(stump.wood(), below.x(), below.y(), below.z()) && !remains.contains(below)) {
                return null;
            }
            hole.add(below);
        }
        return null;
    }

    static boolean isSoil(Material material) {
        return switch (material) {
            case GRASS_BLOCK, DIRT, COARSE_DIRT, ROOTED_DIRT, PODZOL, MYCELIUM, MOSS_BLOCK, PALE_MOSS_BLOCK, MUD,
                MUDDY_MANGROVE_ROOTS -> true;
            default -> false;
        };
    }

    private String name(Pos pos) {
        return world.getType(pos.x(), pos.y(), pos.z()).getKey().getKey();
    }

    // --------------------------------------------------------------- Arbeiten

    /** Nimmt ein Stück des Stumpfs weg. Es fällt nichts heraus. */
    void clear(Pos pos) {
        if (Tag.LOGS.isTagged(world.getType(pos.x(), pos.y(), pos.z())) || world.getType(pos.x(), pos.y(), pos.z()) == Material.MANGROVE_ROOTS) {
            world.getBlockAt(pos.x(), pos.y(), pos.z()).setType(Material.AIR);
        }
    }

    /** Füllt das Loch und setzt die Setzlinge. */
    void plant(Stump stump, Verdict verdict) {
        Set<Pos> remains = new HashSet<>(stump.remains());
        for (Pos cell : verdict.cells()) {
            List<Pos> hole = hole(stump, remains, cell);
            if (hole == null) {
                continue;
            }
            hole.reversed().forEach(pos -> world.getBlockAt(pos.x(), pos.y(), pos.z()).setType(Material.DIRT));
            boolean wet = world.getType(cell.x(), cell.y(), cell.z()) == Material.WATER;
            Planting.set(world, cell.x(), cell.y(), cell.z(), Planting.data("air"));
            world.getBlockAt(cell.x(), cell.y(), cell.z())
                .setBlockData(Planting.data(stump.wood().sapling() + (wet ? "[waterlogged=true]" : "")));
        }
    }

    /** Freie Stelle neben dem Pflanzloch, von der aus er arbeitet. */
    Location standing(Verdict verdict, Location from) {
        Pos cell = verdict.cells().getFirst();
        Location best = null;
        for (int x = -2; x <= 3; x++) {
            for (int z = -2; z <= 3; z++) {
                for (int y = -2; y <= 2; y++) {
                    Pos feet = cell.plus(x, y, z);
                    boolean inWay = verdict.cells().stream().anyMatch(other -> other.x() == feet.x() && other.z() == feet.z());
                    Location spot = new Location(world, feet.x() + 0.5, feet.y(), feet.z() + 0.5);
                    if (!inWay && canStand(feet) && (best == null || spot.distanceSquared(from) < best.distanceSquared(from))) {
                        best = spot;
                    }
                }
            }
        }
        return best;
    }

    boolean canStand(Pos feet) {
        Block block = world.getBlockAt(feet.x(), feet.y(), feet.z());
        return block.getRelative(0, -1, 0).isSolid() && isFree(block) && isFree(block.getRelative(0, 1, 0));
    }

    private static boolean isFree(Block block) {
        return block.isPassable() && !block.isLiquid();
    }
}
