package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.List;

/**
 * Zufall, der sich wiederholen lässt. Jede Entscheidung würfelt mit eigenem Schlüssel, deshalb ändert eine neue
 * Entscheidung keine andere und ein Haus sieht nach dem Ausbau an den alten Stellen genauso aus wie vorher.
 */
public final class Dice {

    private final long seed;
    private long state;

    public Dice(long seed) {
        this.seed = seed;
        state = mix(seed);
    }

    /** Eigener Würfel für eine Entscheidung, unabhängig davon, wie oft hier schon gewürfelt wurde. */
    public Dice of(String key, int... more) {
        long hash = seed;
        for (int i = 0; i < key.length(); i++) {
            hash = mix(hash + key.charAt(i));
        }
        for (int value : more) {
            hash = mix(hash ^ value * 0x9E3779B97F4A7C15L);
        }
        return new Dice(hash);
    }

    private static long mix(long value) {
        long hash = value + 0x9E3779B97F4A7C15L;
        hash = (hash ^ hash >>> 30) * 0xBF58476D1CE4E5B9L;
        hash = (hash ^ hash >>> 27) * 0x94D049BB133111EBL;
        return hash ^ hash >>> 31;
    }

    public double next() {
        state = mix(state);
        return (state >>> 11) * 0x1.0p-53;
    }

    /** 0 bis bound - 1. */
    public int next(int bound) {
        return (int) (next() * bound);
    }

    public int between(int from, int to) {
        return from + next(to - from + 1);
    }

    public boolean chance(double share) {
        return next() < share;
    }

    public <T> T pick(List<T> choices) {
        return choices.get(next(choices.size()));
    }

    /** Weiches Rauschen von 0 bis 1 mit Flecken von etwa scale Blöcken. */
    public double patch(int x, int z, double scale) {
        double fx = x / scale;
        double fz = z / scale;
        int x0 = (int) Math.floor(fx);
        int z0 = (int) Math.floor(fz);
        double tx = ease(fx - x0);
        double tz = ease(fz - z0);
        return (value(x0, z0) * (1 - tx) + value(x0 + 1, z0) * tx) * (1 - tz)
            + (value(x0, z0 + 1) * (1 - tx) + value(x0 + 1, z0 + 1) * tx) * tz;
    }

    private double value(int x, int z) {
        return (mix(mix(seed + x) + z * 31L) >>> 11) * 0x1.0p-53;
    }

    private static double ease(double t) {
        return t * t * (3 - 2 * t);
    }
}
