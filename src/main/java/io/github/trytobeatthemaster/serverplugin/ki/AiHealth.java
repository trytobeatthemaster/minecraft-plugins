package io.github.trytobeatthemaster.serverplugin.ki;

import java.time.Duration;

/** Nach mehreren Fehlern in Folge eine Pause, damit nicht jedes Gespräch erst auf eine Störung wartet. Zeiten in Millisekunden. */
final class AiHealth {

    private static final int PATIENCE = 3;
    static final long PAUSE = Duration.ofMinutes(5).toMillis();

    private int failures;
    private long pausedUntil;
    private String trouble;

    synchronized void worked() {
        failures = 0;
        pausedUntil = 0;
        trouble = null;
    }

    /**
     * @param forGood wird von selbst nicht besser
     * @return true, wenn damit eine Pause beginnt
     */
    synchronized boolean failed(String problem, boolean forGood, long now) {
        trouble = problem;
        failures++;
        if (!forGood && failures < PATIENCE) {
            return false;
        }
        boolean begins = !rests(now);
        pausedUntil = forGood ? Long.MAX_VALUE : now + PAUSE;
        return begins;
    }

    synchronized boolean rests(long now) {
        return now < pausedUntil;
    }

    /** Für Admins. null, wenn zuletzt alles ging. */
    synchronized String describe(long now) {
        return trouble == null ? null : !rests(now) ? "Letzter Fehler: " + trouble
            : (pausedUntil == Long.MAX_VALUE ? "Pause, bis jemand sie wieder einschaltet: "
                : "Pause für noch " + Math.ceilDiv(pausedUntil - now, 60_000) + " min: ") + trouble;
    }
}
