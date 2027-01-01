package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

/** Wer zusieht, bestimmt, wie gebaut wird. Nie ploppt etwas vor jemandem auf. */
enum Audience {

    /** Nur echte Bewohner bauen, jeder Block fliegt aus einer Hand */
    HAENDE,
    /** Aus der Ferne: ab und zu ein einzelner Block ohne Figur */
    EINZELN,
    /** Der Anfang eines Orts, und es ist schon jemand da: zügig, aber Block für Block, auch nachts */
    EILIG,
    /** Niemand sieht hin, leise in Portionen */
    STILL,
    RUHE;

    static final double NEAR = 48;
    static final double FAR = 96;
    private static final long DUSK = 12_800;
    private static final long DAWN = 23_500;

    /** @param distance vom nächsten Spieler zum Rand des Bauplatzes, unendlich ohne Spieler */
    static Audience of(double distance, boolean night) {
        if (distance > FAR) {
            return STILL;
        }
        return night ? RUHE : distance < NEAR ? HAENDE : EINZELN;
    }

    static boolean isNight(long time) {
        return time >= DUSK && time < DAWN;
    }

    /** Abstand eines Punkts zu einem Rechteck, 0 darauf. */
    static double distance(double x, double z, int minX, int minZ, int maxX, int maxZ) {
        double dx = Math.max(0, Math.max(minX - x, x - (maxX + 1)));
        double dz = Math.max(0, Math.max(minZ - z, z - (maxZ + 1)));
        return Math.hypot(dx, dz);
    }
}
