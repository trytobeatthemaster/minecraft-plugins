package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/**
 * Dorfzeit in Ticks. Sie läuft nur, solange jemand wirklich spielt, und höchstens so schnell wie sonst auch.
 * {@code /time set}, {@code /time add} und {@code /tick sprint} lassen damit weder Fristen ablaufen noch Erinnerungen
 * verblassen.
 */
public final class VillageClock {

    public static final int DAY = 24_000;
    private static final int MINUTE = 60 * 20;
    private static final double TICKS_PER_MILLI = 0.02;
    /** So viel wird nach einem Ruckler nachgeholt */
    private static final double RESERVE = 100;

    private long time;
    private double reserve = RESERVE;
    private long last = -1;

    public VillageClock(long time) {
        this.time = time;
    }

    public long time() {
        return time;
    }

    public int day() {
        return (int) (time / DAY);
    }

    /** Echte Minuten bis zum nächsten Dorftag, wenn die Zeit normal läuft. Aufgerundet, also mindestens eine. */
    public int minutesLeft() {
        return Math.ceilDiv(DAY - (int) (time % DAY), MINUTE);
    }

    /**
     * Jeden Server-Tick.
     *
     * @param millis echte Zeit
     * @param played ein Spieler spielt gerade wirklich
     * @param free   ohne Höchstgeschwindigkeit, nur für Tests mit /tick sprint
     */
    public void tick(long millis, boolean played, boolean free) {
        if (last >= 0) {
            reserve = Math.min(RESERVE, reserve + (millis - last) * TICKS_PER_MILLI);
        }
        last = millis;
        if (played && (free || reserve >= 1)) {
            time++;
            reserve = Math.max(0, reserve - 1);
        }
    }

    /** Die Nacht wurde im Bett übersprungen, das gehört zum Spiel. */
    public void slept(long ticks) {
        time += Math.clamp(ticks, 0, DAY);
    }
}
