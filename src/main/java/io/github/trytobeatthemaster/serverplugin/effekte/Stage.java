package io.github.trytobeatthemaster.serverplugin.effekte;

import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;

/** Bühne eines Effekts: ein Punkt mit Blickrichtung. Alles wird relativ dazu platziert. */
record Stage(World world, double x, double y, double z, float yaw) {

    /** Weicht der Boden stärker ab, steht man wohl unter der Erde oder im Nether. */
    private static final double MAX_GROUND_OFFSET = 20;

    static Stage of(Location location) {
        return new Stage(location.getWorld(), location.getX(), location.getY(), location.getZ(), location.getYaw());
    }

    /** Punkt aus Sicht des Zuschauers: nach rechts, nach oben und nach vorn. */
    Location at(double right, double up, double forward) {
        Vector offset = direction(right, up, forward);
        return new Location(world, x + offset.getX(), y + offset.getY(), z + offset.getZ(), yaw, 0);
    }

    Vector direction(double right, double up, double forward) {
        double angle = Math.toRadians(yaw);
        double sin = Math.sin(angle);
        double cos = Math.cos(angle);
        return new Vector(-cos * right - sin * forward, up, -sin * right + cos * forward);
    }

    /** Wie at, aber auf dem Boden an dieser Stelle. */
    Location ground(double right, double forward) {
        Location spot = at(right, 0, forward);
        double ground = world.getHighestBlockYAt(spot, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
        if (Math.abs(ground - y) <= MAX_GROUND_OFFSET) {
            spot.setY(ground);
        }
        return spot;
    }
}
