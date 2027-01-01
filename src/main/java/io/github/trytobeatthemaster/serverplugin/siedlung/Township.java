package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/** Ein Ort mit allem, was dazugehört: Lage in der Welt, Stand der Rechnung und was sich die Welt dazu merkt. Nur im Haupt-Thread. */
public record Township(Town town, Settlement settlement, Ledger.Page page) {

    /** So nah ist jemand im Ort */
    private static final double NEAR = 128;
    private static final double CORE = 96;
    private static final double AROUND = 32;
    private static final int BELL_DEPTH = 24;
    /** So nah an einem Haus hält der Ort nachts Wache. Ein Zombie wittert Bewohner etwa so weit */
    private static final int GUARDED = 40;
    /** Tiefer unter dem Boden oder einem Dach wacht niemand, Höhlen bleiben gefährlich */
    private static final int GUARD_DEPTH = 16;
    /** So nah sähe man jemanden auch aus dem Augenwinkel auftauchen */
    private static final double CLOSE = 12;
    private static final double SIGHT = 96;

    public String id() {
        return town.id();
    }

    public World world() {
        return Bukkit.getWorld(town.world());
    }

    /** Platz neben der Glocke, null solange dort nichts geladen ist. */
    public Location bell() {
        World world = world();
        if (world == null || !world.isChunkLoaded(town.x() >> 4, town.z() >> 4)) {
            return null;
        }
        Block bell = bellBlock(world);
        int y = bell == null ? top(world) + 1 : bell.getY();
        return new Location(world, town.x() + 0.5, y, town.z() + 0.5);
    }

    private int top(World world) {
        return world.getHighestBlockYAt(town.x(), town.z(), HeightMap.MOTION_BLOCKING_NO_LEAVES);
    }

    /** null, wenn dort keine hängt. */
    private Block bellBlock(World world) {
        int top = top(world);
        for (int i = 0; i < BELL_DEPTH; i++) {
            Block block = world.getBlockAt(town.x(), top - i, town.z());
            if (block.getType() == Material.BELL) {
                return block;
            }
        }
        return null;
    }

    /** Stellt die Glocke auf, wenn die Karte keine mitbringt. Der Chunk muss geladen sein. */
    void hangBell() {
        if (bellBlock(world()) == null) {
            Block foot = world().getBlockAt(town.x(), top(world()), town.z());
            foot.setType(Material.STONE_BRICKS);
            foot.getRelative(BlockFace.UP).setType(Material.BELL);
        }
    }

    /** Boden an dieser Stelle, null wenn dort nichts geladen ist oder niemand stehen kann. */
    public Location ground(double x, double z) {
        World world = world();
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        if (world == null || !world.isChunkLoaded(blockX >> 4, blockZ >> 4)) {
            return null;
        }
        int y = world.getHighestBlockYAt(blockX, blockZ, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
        return Stage.ground(new Location(world, x, y, z), x, z, 4);
    }

    /** Wie {@link #ground}, aber nie auf einem Dach oder Baum. Dort käme niemand hinauf oder hinunter. */
    public Location outdoors(double x, double z) {
        Location spot = ground(x, z);
        Material below = spot == null ? null : spot.getBlock().getRelative(BlockFace.DOWN).getType();
        return below == null || Tag.STAIRS.isTagged(below) || Tag.SLABS.isTagged(below) || Tag.LEAVES.isTagged(below) ? null : spot;
    }

    /** Boden an einem Bau, null wie bei {@link #ground} oder wenn er keinen festen Ort hat. */
    public Location at(Building building) {
        return building.x() == 0 && building.z() == 0 ? null
            : ground(town.worldX(building.x()) + 0.5, town.worldZ(building.z()) + 0.5);
    }

    public Location at(Goal goal) {
        return goal.x() == 0 && goal.z() == 0 ? null : ground(town.worldX(goal.x()) + 0.5, town.worldZ(goal.z()) + 0.5);
    }

    public boolean inhabits(Location spot, double radius) {
        return spot.getWorld().getName().equals(town.world())
            && Math.hypot(spot.getX() - town.x(), spot.getZ() - town.z()) <= radius;
    }

    /** Bis zum äußersten Bau und ein Stück darum herum. */
    public boolean owns(Location spot) {
        return inhabits(spot, Math.max(CORE, edge() + AROUND));
    }

    /** Zwischen den Häusern wird nachts gewacht. Sonst holten sich Zombies jede Nacht jemanden, schneller als Neue ankommen. */
    public boolean guards(Location spot) {
        if (!owns(spot) || spot.getWorld().getHighestBlockYAt(spot) - spot.getBlockY() > GUARD_DEPTH) {
            return false;
        }
        int x = spot.getBlockX() - town.x();
        int z = spot.getBlockZ() - town.z();
        return Math.hypot(x, z) <= GUARDED
            || settlement.buildings().stream().anyMatch(building -> Math.hypot(building.x() - x, building.z() - z) <= GUARDED);
    }

    public boolean visitedBy(Player player) {
        return inhabits(player.getLocation(), Math.max(NEAR, edge() + AROUND));
    }

    private double edge() {
        return settlement.buildings().stream().mapToDouble(building -> Math.hypot(building.x(), building.z())).max().orElse(0);
    }

    /** Kann gerade jemand sehen, wie hier etwas auftaucht? Wer in die andere Richtung schaut, sieht es nicht. */
    public static boolean watched(Location spot) {
        Location middle = spot.clone().add(0, 1, 0);
        for (Player player : spot.getWorld().getPlayers()) {
            Location eye = player.getEyeLocation();
            double distance = eye.distance(middle);
            if (distance < CLOSE) {
                return true;
            }
            if (distance < SIGHT && eye.getDirection().angle(middle.toVector().subtract(eye.toVector())) < Math.toRadians(70)
                && clear(eye, middle, distance)) {
                return true;
            }
        }
        return false;
    }

    private static boolean clear(Location eye, Location middle, double distance) {
        return eye.getWorld().rayTraceBlocks(eye, middle.toVector().subtract(eye.toVector()), distance - 0.5,
            FluidCollisionMode.NEVER, true) == null;
    }
}
