package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/**
 * Achtet auf die eigene Rechenzeit. Teures ist je Tick gedeckelt, und dauert trotzdem alles zu lang, geht es seltener
 * weiter. Der Alltag ruht zuerst.
 */
public final class Pace {

    private static final double SLOW_MS = 1.5;
    private static final double STOP_MS = 2;
    private static final double GOOD_MS = 1;
    private static final double SMOOTH = 0.05;
    private static final int DECISIONS = 2;

    private double average;
    private double peak;
    private boolean resting;
    private boolean slow;
    private int decisions;
    private boolean searched;

    public void start() {
        decisions = 0;
        searched = false;
    }

    public void finish(long nanos) {
        double ms = nanos / 1e6;
        average += (ms - average) * SMOOTH;
        peak = Math.max(peak * 0.999, ms);
        slow = average > (slow ? GOOD_MS : SLOW_MS);
        resting = average > (resting ? GOOD_MS : STOP_MS);
    }

    /** Höchstens eine Wegsuche je Tick. */
    public boolean search() {
        if (searched) {
            return false;
        }
        searched = true;
        return true;
    }

    public boolean decide() {
        return decisions < DECISIONS && decisions++ < DECISIONS;
    }

    /** Alltag von allein ist gerade erlaubt. */
    public boolean everyday() {
        return !resting;
    }

    /** Ticks zwischen zwei Schritten des Körpers. */
    public int step() {
        return slow ? 4 : 2;
    }

    public double average() {
        return average;
    }

    public double peak() {
        return peak;
    }
}
