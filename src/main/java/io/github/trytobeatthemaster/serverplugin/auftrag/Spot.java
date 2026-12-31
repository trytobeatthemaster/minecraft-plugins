package io.github.trytobeatthemaster.serverplugin.auftrag;

/** Ein Punkt in einer Welt. */
public record Spot(String world, double x, double y, double z) {

    /** Unendlich, wenn der andere in einer anderen Welt liegt. */
    public double distance(Spot other) {
        return world.equals(other.world)
            ? Math.sqrt((x - other.x) * (x - other.x) + (y - other.y) * (y - other.y) + (z - other.z) * (z - other.z))
            : Double.POSITIVE_INFINITY;
    }
}
