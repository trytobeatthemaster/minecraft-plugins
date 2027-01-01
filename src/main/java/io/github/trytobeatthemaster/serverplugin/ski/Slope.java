package io.github.trytobeatthemaster.serverplugin.ski;

import io.github.trytobeatthemaster.serverplugin.ski.SkiPhysics.Ground;
import io.github.trytobeatthemaster.serverplugin.ski.SkiPhysics.Surface;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.BoundingBox;

/** Misst das Gelände unter und vor einem Skifahrer. */
final class Slope {

    /** Höher reicht keine Stufe, alles darüber ist eine Wand oder eine Decke. */
    private static final double HEAD = 2.6;

    private Slope() {
    }

    /** Tiefer unter den Füßen ist es ein Abgrund und keine Stufe, über deren Kante man noch hängt. */
    private static final double EDGE = -2.5;

    /** onGround: ob der Spieler selbst sagt, dass er steht. Seine Figur reicht über eine Kante hinaus, seine Mitte nicht. */
    static Ground measure(Location feet, double heading, boolean onGround) {
        double angle = Math.toRadians(heading);
        double x = -Math.sin(angle) * SkiPhysics.REACH;
        double z = Math.cos(angle) * SkiPhysics.REACH;
        double below = height(feet, 0, 0);
        double base = below < EDGE ? 0 : below;
        return new Ground(height(feet, x, z) - base, height(feet, -x, -z) - base, onGround ? 0 : Math.max(0, -below), surface(feet));
    }

    /** Oberkante des Bodens, von den Füßen aus gemessen. */
    private static double height(Location feet, double dx, double dz) {
        World world = feet.getWorld();
        double x = feet.getX() + dx;
        double z = feet.getZ() + dz;
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) {
            return 0;
        }
        // Unter den Füßen zählt nur, was nicht über ihnen liegt
        double start = feet.getY() + (dx == 0 && dz == 0 ? 0.5 : HEAD - 1);
        for (int y = (int) Math.floor(start); y >= feet.getY() - SkiPhysics.DEPTH; y--) {
            double top = top(world.getBlockAt(blockX, y, blockZ), x - blockX, z - blockZ);
            if (top >= 0) {
                return Math.clamp(y + top - feet.getY(), -SkiPhysics.DEPTH, HEAD);
            }
        }
        return -SkiPhysics.DEPTH;
    }

    /** -1, wenn man hindurchfällt. Skier tragen auf Pulverschnee. */
    private static double top(Block block, double x, double z) {
        if (block.getType() == Material.POWDER_SNOW) {
            return 1;
        }
        double top = -1;
        if (!block.isPassable()) {
            for (BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
                if (x >= box.getMinX() && x <= box.getMaxX() && z >= box.getMinZ() && z <= box.getMaxZ()) {
                    top = Math.max(top, box.getMaxY());
                }
            }
        }
        return top;
    }

    /** Worauf man steht oder gleich landet. */
    static Surface surface(Location feet) {
        Block block = feet.getBlock();
        for (int i = 0; i < 3; i++) {
            Material type = block.getType();
            if (type == Material.SNOW || type == Material.SNOW_BLOCK || type == Material.POWDER_SNOW) {
                return Surface.SNOW;
            }
            if (Tag.ICE.isTagged(type)) {
                return Surface.ICE;
            }
            if (!block.isPassable()) {
                return Surface.ROUGH;
            }
            block = block.getRelative(0, -1, 0);
        }
        return Surface.ROUGH;
    }

    /** Wie viel Schwung die eigenen Schritte des Spielers hier geben, so wie Minecraft es rechnet. */
    static double grip(Location feet) {
        double slipperiness = feet.clone().subtract(0, 0.5, 0).getBlock().getType().getSlipperiness();
        return slipperiness <= 0 ? 1 : 0.216 / (slipperiness * slipperiness * slipperiness);
    }
}
