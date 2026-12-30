package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

/** Plätze einer Gruppe relativ zu ihrer Mitte. */
public final class Formation {

    /** Verschiebung in Blöcken. */
    public record Offset(double x, double z) {
    }

    private Formation() {
    }

    /** Gleichmäßig im Kreis, turn dreht den ganzen Kreis (Grad). */
    public static Offset circle(int index, int count, double radius, double turn) {
        double angle = Math.toRadians(360.0 * index / Math.max(1, count) + turn);
        return new Offset(Math.cos(angle) * radius, Math.sin(angle) * radius);
    }

    /** Drehung des Reigens in Grad: wandert gleichmäßig und kehrt nach je period Ticks um. */
    public static double danceTurn(int tick, int period, double degreesPerTick) {
        int step = Math.floorMod(tick, 2 * period);
        return (step < period ? step : 2 * period - step) * degreesPerTick;
    }
}
