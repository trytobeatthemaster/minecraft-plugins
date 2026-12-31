package io.github.trytobeatthemaster.serverplugin;

import org.bukkit.Location;

/** Wie weit etwas weg ist und in welche Richtung man muss. */
public final class Distance {

    private static final String[] NAMES =
        {"Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten", "Osten", "Südosten"};

    private Distance() {
    }

    /** Etwa "340 Blöcke Richtung Osten". */
    public static String text(Location from, int x, int z) {
        return text(x - from.getX(), z - from.getZ());
    }

    static String text(double dx, double dz) {
        int index = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45), NAMES.length);
        return Math.round(Math.hypot(dx, dz)) + " Blöcke Richtung " + NAMES[index];
    }
}
