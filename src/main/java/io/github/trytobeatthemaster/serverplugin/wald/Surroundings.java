package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Block;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Part;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Room;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.RegionAccessor;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;

/** Sagt an einer Stelle der Welt, wo ein Baum Platz hat. Neben Gebautem wächst nichts, ersetzt wird nur Grünzeug. */
final class Surroundings {

    /** Blöcke, die zwischen Baum und Bauwerk frei bleiben. */
    static final int DISTANCE = 3;
    /** So weit darf der Boden unter den Wurzeln abfallen. */
    static final int DROP = 4;
    /** So viel zusammenhängendes Holz ohne Laub ist ein Bauwerk. Weniger kann ein Stumpf oder ein umgefallener Baum sein. */
    private static final int BUILDING = 12;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final Wood wood;
    /** Setzlinge, aus denen der Baum wird. */
    private final Set<Pos> saplings;
    private final PlacedLogs.Memory placed;
    /** Holz lebender Bäume und kleine Stümpfe, schon geprüft und in Koordinaten der Welt. */
    private final Set<Pos> harmless = new HashSet<>();

    Surroundings(World world, int x, int y, int z, Wood wood, Set<Pos> saplings, PlacedLogs.Memory placed) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.wood = wood;
        this.saplings = saplings;
        this.placed = placed;
    }

    /** Steht etwas Gebautes zu nah, oder ist die Gegend nicht geladen? */
    boolean isTooClose(TreePlan plan) {
        Set<Pos> tree = new HashSet<>();
        int reach = plan.reach() + DISTANCE;
        plan.blocks().forEach(block -> tree.add(block.pos()));
        for (int chunkX = x - reach >> 4; chunkX <= x + reach >> 4; chunkX++) {
            for (int chunkZ = z - reach >> 4; chunkZ <= z + reach >> 4; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    return true;
                }
            }
        }
        int top = plan.height() + DISTANCE;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int highest = Math.min(top, world.getHighestBlockYAt(x + dx, z + dz, HeightMap.WORLD_SURFACE) - y);
                for (int dy = -DISTANCE - 1; dy <= highest; dy++) {
                    Pos pos = new Pos(dx, dy, dz);
                    if (isBuilt(world, x + dx, y + dy, z + dz) ? isNear(tree, pos) : isLogWall(tree, pos)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Gehört der Stamm zu einem Haus oder einer Mauer? */
    private boolean isLogWall(Set<Pos> tree, Pos pos) {
        Pos at = pos.plus(x, y, z);
        Wood here = harmless.contains(at) ? null : Wood.ofLog(world.getType(at.x(), at.y(), at.z()).getKey().getKey());
        if (here == null || !isNear(tree, pos)) {
            return false;
        }
        if (placed.contains(at)) {
            return true;
        }
        Set<Pos> dead = TreeScan.dead(ForestFloor.look(world, here, placed), at, harmless);
        if (dead == null || dead.size() < BUILDING) {
            harmless.addAll(dead == null ? Set.of(at) : dead);
            return false;
        }
        return true;
    }

    private static boolean isNear(Set<Pos> tree, Pos pos) {
        for (int dx = -DISTANCE; dx <= DISTANCE; dx++) {
            for (int dy = -DISTANCE; dy <= DISTANCE; dy++) {
                for (int dz = -DISTANCE; dz <= DISTANCE; dz++) {
                    if (tree.contains(pos.plus(dx, dy, dz))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Hat das jemand gebaut? Dazu zählen auch Fackeln, Wege und Äcker. Ob Stämme zu einem Baum gehören, zeigt erst das Laub. */
    static boolean isBuilt(World world, int blockX, int blockY, int blockZ) {
        Material material = world.getType(blockX, blockY, blockZ);
        if (Tag.LEAVES.isTagged(material)) {
            return isHedge(world.getBlockData(blockX, blockY, blockZ));
        }
        return !isNatural(material) && !Area.isTreeOrnament(world, blockX, blockY, blockZ);
    }

    /** Laub von Hand gesetzt, etwa als Hecke. */
    private static boolean isHedge(BlockData data) {
        return data instanceof Leaves leaves && leaves.isPersistent();
    }

    /** Wächst von selbst in der Welt, auch unter der Erde. */
    private static boolean isNatural(Material material) {
        return Area.isRock(material) || Area.isRemovable(material) || Area.isWater(material) || Tag.REPLACEABLE_BY_TREES.isTagged(material)
            || switch (material) {
                case LAVA, BEDROCK, CAVE_VINES, CAVE_VINES_PLANT, POINTED_DRIPSTONE, AMETHYST_BLOCK, BUDDING_AMETHYST,
                    BIG_DRIPLEAF, BIG_DRIPLEAF_STEM, SMALL_DRIPLEAF, SPORE_BLOSSOM -> true;
                default -> false;
            };
    }

    Room room(Block block) {
        if (y + block.y() >= world.getMaxHeight()) {
            return Room.TAKEN;
        }
        if (saplings.contains(block.pos())) {
            return Room.FREE;
        }
        Material here = world.getType(x + block.x(), y + block.y(), z + block.z());
        boolean soft = isSoft(world, x + block.x(), y + block.y(), z + block.z());
        if (!block.part().isWood()) {
            // Laub der Nachbarn bleibt, wie es ist
            return soft && !Tag.LEAVES.isTagged(here) ? Room.FREE : Room.TAKEN;
        }
        if (block.y() == 0 && !hasGround(block)) {
            return Room.TAKEN;
        }
        return soft || wood == Wood.MANGROVE && here == Material.WATER ? Room.FREE : Area.isRock(here) ? Room.EARTH : Room.TAKEN;
    }

    private boolean hasGround(Block block) {
        for (int down = 1; down <= DROP; down++) {
            if (Area.isRock(world.getType(x + block.x(), y - down, z + block.z()))) {
                return true;
            }
        }
        return false;
    }

    /** Darf einem Baum weichen: Luft, Pflanzen, Schnee und Laub, das niemand gesetzt hat. */
    static boolean isSoft(RegionAccessor region, int x, int y, int z) {
        Material material = region.getType(x, y, z);
        if (Tag.LEAVES.isTagged(material)) {
            return !isHedge(region.getBlockData(x, y, z));
        }
        return material.isAir() || material == Material.SNOW || material == Material.MOSS_CARPET
            || Tag.REPLACEABLE_BY_TREES.isTagged(material) && !Area.isWater(material);
    }
}
