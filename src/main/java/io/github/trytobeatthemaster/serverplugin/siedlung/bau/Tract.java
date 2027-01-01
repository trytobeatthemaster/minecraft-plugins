package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import org.bukkit.Location;

/** Der Bauplatz so, wie ihn der Hausgenerator kennt: relativ zur Mitte. */
record Tract(Parcel parcel) implements Terrain.Plot {

    /** Kleiner darf ein Grundstück dort nicht sein, der Rest gehört dann niemandem. */
    private static final int SMALLEST = 3;
    /** Mehr kann ein Bau in beide Richtungen von der Mitte aus nicht reichen. */
    static final int LARGEST = Site.MAX_EXTENT;

    @Override
    public int extent() {
        return Math.max(SMALLEST, Math.max(parcel.width(), parcel.depth()) / 2);
    }

    @Override
    public Side street() {
        return parcel.street();
    }

    @Override
    public boolean owns(int dx, int dz) {
        return parcel.owns(parcel.x() + dx, parcel.z() + dz);
    }

    @Override
    public String name(int dx, int dy, int dz) {
        return (parcel.x() + dx) + " " + (parcel.floor() + dy) + " " + (parcel.z() + dz);
    }

    /** Ein Ort schüttet zu, was bei ihm im Weg ist. */
    @Override
    public boolean closesCracks() {
        return true;
    }

    @Override
    public Integer curb(int dx, int dz) {
        Integer height = parcel.curb(parcel.x() + dx, parcel.z() + dz);
        return height == null ? null : height - parcel.floor();
    }

    /** Ein Schritt vor der Mitte der Straßenseite. */
    int gateX() {
        return parcel.street().dx > 0 ? parcel.maxX() + 1 - parcel.x() : parcel.street().dx < 0 ? parcel.minX() - 1 - parcel.x() : 0;
    }

    int gateZ() {
        return parcel.street().dz > 0 ? parcel.maxZ() + 1 - parcel.z() : parcel.street().dz < 0 ? parcel.minZ() - 1 - parcel.z() : 0;
    }

    double distance(Location location) {
        return distance(parcel, location);
    }

    /** Abstand zum Rand des Bauplatzes, 0 darauf. */
    static double distance(Parcel parcel, Location location) {
        return Audience.distance(location.getX(), location.getZ(), parcel.minX(), parcel.minZ(), parcel.maxX(), parcel.maxZ());
    }
}
