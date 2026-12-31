package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;

/** Findet Orte, an denen etwas stattfinden kann. Nur geladene Chunks, nur lesen. */
public final class Spots {

    private static final int DOOR_RADIUS = 6;

    private Spots() {
    }

    /** Draußen vor der nächsten Tür am Bett, null wenn es keine gibt. */
    public static Point door(Location bed) {
        World world = bed.getWorld();
        Block best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = -DOOR_RADIUS; x <= DOOR_RADIUS; x++) {
            for (int z = -DOOR_RADIUS; z <= DOOR_RADIUS; z++) {
                if (!world.isChunkLoaded(bed.getBlockX() + x >> 4, bed.getBlockZ() + z >> 4)) {
                    continue;
                }
                for (int y = -2; y <= 1; y++) {
                    Block block = world.getBlockAt(bed.getBlockX() + x, bed.getBlockY() + y, bed.getBlockZ() + z);
                    double distance = x * x + z * z + 4 * y * y;
                    if (distance < bestDistance && block.getBlockData() instanceof Door door
                        && door.getHalf() == Bisected.Half.BOTTOM && block.getType() != Material.IRON_DOOR) {
                        best = block;
                        bestDistance = distance;
                    }
                }
            }
        }
        if (best == null) {
            return null;
        }
        BlockFace facing = ((Door) best.getBlockData()).getFacing();
        // Türen zeigen in Setzrichtung, meist also nach innen. Verlässlicher ist der freie Himmel
        for (BlockFace side : new BlockFace[] {facing.getOppositeFace(), facing}) {
            Block outside = best.getRelative(side, 2);
            Location spot = Stage.ground(outside.getLocation(), outside.getX() + 0.5, outside.getZ() + 0.5, 2);
            if (spot != null && openSky(spot)) {
                return point(spot);
            }
        }
        return null;
    }

    public static boolean openSky(Location spot) {
        return spot.getWorld().getHighestBlockYAt(spot) < spot.getBlockY();
    }

    public static Point point(Location spot) {
        return new Point(spot.getBlockX(), spot.getBlockY(), spot.getBlockZ());
    }
}
