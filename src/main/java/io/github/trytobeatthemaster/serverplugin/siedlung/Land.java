package io.github.trytobeatthemaster.serverplugin.siedlung;

/** Wo Spieler zu Hause sind. Dort baut kein Ort, auch nicht im Vorbeigehen. Nur im Haupt-Thread, lädt nie Chunks. */
@FunctionalInterface
public interface Land {

    /** Für Orte ohne Spieler, etwa im Test. */
    Land EMPTY = (world, x, z) -> false;

    /** Im Zweifel true. */
    boolean taken(String world, int x, int z);

    /** Beides zählt, etwa Gebautes und abgesteckte Grundstücke. */
    default Land and(Land other) {
        return (world, x, z) -> taken(world, x, z) || other.taken(world, x, z);
    }

    default boolean free(String world, int minX, int minZ, int maxX, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (taken(world, x, z)) {
                    return false;
                }
            }
        }
        return true;
    }
}
