package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;

/** Sucht Plätze zum Rauchen: trocken, eben, am liebsten mit einer Wand im Rücken und nie in einer Tür. */
final class Spots {

    private static final int RADIUS = 4;
    private static final int PATH_TRIES = 3;
    private static final double PAIR_DISTANCE = 1.5;
    private static final float PAIR_ANGLE = 28;
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private Spots() {
    }

    private record Rated(Location spot, double score) {
    }

    /** Platz in der Nähe, zur Not dort, wo er steht. */
    static Location alone(Villager villager) {
        Location here = villager.getLocation();
        List<Rated> choice = new ArrayList<>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                Location spot = standing(here, here.getBlockX() + x, here.getBlockZ() + z);
                BlockFace wall = spot == null ? null : wall(spot.getBlock());
                if (wall != null) {
                    spot.setYaw(yaw(wall.getOppositeFace()) + ThreadLocalRandom.current().nextFloat(-20, 20));
                    choice.add(new Rated(spot, spot.distance(here) + ThreadLocalRandom.current().nextDouble(2)));
                }
            }
        }
        choice.sort(Comparator.comparingDouble(Rated::score));
        return choice.stream().limit(PATH_TRIES).map(Rated::spot).filter(spot -> reachable(villager, spot)).findFirst()
            .orElseGet(() -> {
                Location stay = here.clone();
                stay.setYaw(villager.getBodyYaw());
                return stay;
            });
    }

    /** Neben dem Platz des ersten, beide schräg zueinander gedreht. Dreht auch den ersten. Null, wenn kein Platz ist. */
    static Location beside(Location first, Villager second) {
        float front = first.getYaw();
        for (float side : new float[] {60, -60, 90, -90, 20, -20, 130, -130, 180}) {
            double angle = Math.toRadians(front + side);
            Location spot = exact(first, first.getX() - Math.sin(angle) * PAIR_DISTANCE,
                first.getZ() + Math.cos(angle) * PAIR_DISTANCE);
            if (spot != null && reachable(second, spot)) {
                // Beide drehen sich zur selben offenen Seite, so sieht man die Gesichter
                float open = side > 0 ? -PAIR_ANGLE : PAIR_ANGLE;
                first.setYaw(SmokeBreak.yawTo(first, spot) + open);
                spot.setYaw(SmokeBreak.yawTo(spot, first) - open);
                return spot;
            }
        }
        return null;
    }

    /** Zu einem Spieler, am liebsten seitlich vor ihn. Null, wenn kein Platz ist. */
    static Location facing(Entity target, Villager villager) {
        Location there = target.getLocation();
        for (float side : new float[] {40, -40, 70, -70, 100, -100, 150, -150}) {
            double angle = Math.toRadians(there.getYaw() + side);
            Location spot = exact(there, there.getX() - Math.sin(angle) * 2.1, there.getZ() + Math.cos(angle) * 2.1);
            if (spot != null && reachable(villager, spot)) {
                spot.setYaw(SmokeBreak.yawTo(spot, there));
                return spot;
            }
        }
        return null;
    }

    private static Location exact(Location near, double x, double z) {
        Location spot = standing(near, (int) Math.floor(x), (int) Math.floor(z));
        if (spot != null) {
            spot.setX(x);
            spot.setZ(z);
        }
        return spot;
    }

    /** Mitte des Blocks, höchstens eine Stufe höher oder tiefer. */
    private static Location standing(Location near, int x, int z) {
        World world = near.getWorld();
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return null;
        }
        for (int y : new int[] {near.getBlockY(), near.getBlockY() + 1, near.getBlockY() - 1}) {
            Block block = world.getBlockAt(x, y, z);
            if (block.getRelative(BlockFace.DOWN).isSolid() && free(block) && free(block.getRelative(BlockFace.UP))
                && !(rains(block) && world.getHighestBlockYAt(x, z) < y)) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        }
        return null;
    }

    /** Unter dieser Temperatur schneit es, das stört niemanden. */
    private static boolean rains(Block block) {
        return block.getWorld().hasStorm() && block.getTemperature() >= 0.15;
    }

    private static boolean free(Block block) {
        return block.isPassable() && !block.isLiquid() && !Tag.DOORS.isTagged(block.getType())
            && !Tag.FIRE.isTagged(block.getType()) && !Tag.PORTALS.isTagged(block.getType());
    }

    /** Seite mit zwei vollen Blöcken übereinander, null wenn es keine gibt oder daneben gleich eine Tür ist. */
    private static BlockFace wall(Block block) {
        BlockFace wall = null;
        for (BlockFace side : SIDES) {
            Block next = block.getRelative(side);
            if (Tag.DOORS.isTagged(next.getType())) {
                return null;
            }
            if (next.getType().isOccluding() && next.getRelative(BlockFace.UP).getType().isOccluding()) {
                wall = side;
            }
        }
        // In einer Ecke schaut er sonst gegen die nächste Wand
        return wall != null && free(block.getRelative(wall.getOppositeFace())) ? wall : null;
    }

    private static float yaw(BlockFace face) {
        return switch (face) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> -90;
            default -> 0;
        };
    }

    private static boolean reachable(Villager villager, Location spot) {
        if (villager.getLocation().distanceSquared(spot) < 1) {
            return true;
        }
        var path = villager.getPathfinder().findPath(spot);
        return path != null && path.canReachFinalPoint();
    }
}
