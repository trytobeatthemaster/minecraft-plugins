package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Snow;

/**
 * Legt echten Schnee, Schicht für Schicht. Er fällt nur ins Freie und ersetzt nichts außer Gras. Volle Blöcke bleiben
 * acht Schichten Schnee statt Schneeblöcken, daran ist die Höhe eines Haufens jederzeit abzulesen.
 */
final class SnowBed {

    /** So viel höher oder tiefer als die Kanone darf es noch schneien. */
    private static final int UP = 10;
    private static final int DOWN = 20;
    private static final Set<Material> GRASS = Set.of(Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN,
        Material.SHORT_DRY_GRASS, Material.TALL_DRY_GRASS, Material.DEAD_BUSH, Material.LEAF_LITTER);
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    private static final Snow LAYER = (Snow) Material.SNOW.createBlockData();

    interface Limit {
        boolean forbids(int x, int z);
    }

    private final World world;
    private final int level;
    private final Limit limit;

    SnowBed(World world, int level, Limit limit) {
        this.world = world;
        this.level = level;
        this.limit = limit;
    }

    void drop(int x, int z) {
        SnowPile.Spot spot = SnowPile.settle(this::column, x, z, ThreadLocalRandom.current());
        if (spot != null) {
            add(spot.x(), spot.z());
        }
    }

    /** Oberster Block ohne Gras, null außerhalb der Reichweite. */
    private Block top(int x, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return null;
        }
        Block top = world.getHighestBlockAt(x, z, HeightMap.WORLD_SURFACE);
        while (GRASS.contains(top.getType()) && top.getY() > world.getMinHeight()) {
            top = top.getRelative(BlockFace.DOWN);
        }
        int y = top.getY();
        return y > level + UP || y < level - DOWN || y + 1 >= world.getMaxHeight() ? null : top;
    }

    private SnowPile.Column column(int x, int z) {
        Block top = top(x, z);
        if (top == null) {
            return null;
        }
        int depth = 0;
        int height = (top.getY() + 1) * SnowPile.LAYERS;
        if (top.getBlockData() instanceof Snow snow) {
            height += snow.getLayers() - SnowPile.LAYERS;
            for (Block block = top; depth < SnowPile.MAX_DEPTH && block.getBlockData() instanceof Snow below; block = block.getRelative(BlockFace.DOWN)) {
                depth += below.getLayers();
            }
        }
        Block above = top.getRelative(BlockFace.UP);
        boolean holds = depth > 0 || (above.isEmpty() || GRASS.contains(above.getType())) && LAYER.isSupported(above);
        return new SnowPile.Column(height, depth, holds && !limit.forbids(x, z) && !isAtDoor(depth > 0 ? top : above));
    }

    private static boolean isAtDoor(Block block) {
        for (BlockFace side : SIDES) {
            if (Tag.DOORS.isTagged(block.getRelative(side).getType())) {
                return true;
            }
        }
        return false;
    }

    private void add(int x, int z) {
        Block top = top(x, z);
        if (top.getBlockData() instanceof Snow snow && snow.getLayers() < snow.getMaximumLayers()) {
            snow.setLayers(snow.getLayers() + 1);
            top.setBlockData(snow);
            return;
        }
        Block target = top.getRelative(BlockFace.UP);
        Block upper = target.getRelative(BlockFace.UP);
        if (GRASS.contains(upper.getType())) {
            upper.setType(Material.AIR, false); // obere Hälfte von hohem Gras
        }
        target.setBlockData(LAYER);
    }
}
