package io.github.trytobeatthemaster.serverplugin.roulette.spiel;

/** Der Lauf der Kugel gegen den Kessel. share geht von 0 (Abwurf) bis 1 (liegt im Fach). */
public final class Spin {

    public static final int TICKS = 170;
    public static final double TRACK = 1.5;
    public static final double POCKET = 1.12;
    private static final double TRACK_HEIGHT = 0.24;
    private static final double POCKET_HEIGHT = 0.2;
    private static final double TURNS = 5;
    /** Ab hier verlässt sie die Bahn und hüpft ins Fach. */
    private static final double DROP = 0.74;

    private Spin() {
    }

    /** Winkel der Kugel gegenüber ihrem Fach, am Ende 0. Der Kessel dreht sich andersherum. */
    public static double angle(double share) {
        return 2 * Math.PI * TURNS * Math.pow(1 - share, 2.2);
    }

    public static double radius(double share) {
        double x = drop(share);
        return TRACK + (POCKET - TRACK) * x * x * (3 - 2 * x);
    }

    public static double height(double share) {
        double x = drop(share);
        return TRACK_HEIGHT + (POCKET_HEIGHT - TRACK_HEIGHT) * x + 0.16 * Math.abs(Math.sin(3 * Math.PI * x)) * (1 - x);
    }

    private static double drop(double share) {
        return Math.clamp((share - DROP) / (1 - DROP), 0, 1);
    }
}
