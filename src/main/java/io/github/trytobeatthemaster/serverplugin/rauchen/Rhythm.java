package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Wie oft in einem Dorf geraucht wird. Ein Dorf ist hier einfach die Umgebung eines Punktes. Zeiten in Ticks, die der
 * Aufrufer mitgibt.
 */
final class Rhythm {

    /** So weit reicht ein Dorf */
    static final int VILLAGE = 64;
    private static final int MINUTE = 60 * 20;
    private static final int FORGET = 60 * MINUTE;

    private record Pause(double x, double z, int until) {

        boolean near(double toX, double toZ) {
            return Math.hypot(x - toX, z - toZ) < VILLAGE;
        }
    }

    private final int pauseMinutes;
    private final RandomGenerator random;
    private final List<Pause> pauses = new ArrayList<>();

    /** pauseMinutes: im Schnitt so lange ist zwischen zwei Raucherpausen Ruhe */
    Rhythm(int pauseMinutes, RandomGenerator random) {
        this.pauseMinutes = Math.max(1, pauseMinutes);
        this.random = random;
    }

    /** Darf hier jemand rauchen? Wer ein Dorf gerade erst erreicht, sieht nicht sofort eine Pause. */
    boolean due(double x, double z, int now) {
        pauses.removeIf(pause -> now - pause.until > FORGET);
        List<Pause> here = pauses.stream().filter(pause -> pause.near(x, z)).toList();
        if (here.isEmpty()) {
            pauses.add(new Pause(x, z, now + (int) (pauseMinutes * MINUTE * (0.1 + 0.3 * random.nextDouble()))));
            return false;
        }
        return here.stream().allMatch(pause -> now >= pause.until);
    }

    /** Nach einer Runde ist wieder lange Ruhe. */
    void rest(double x, double z, int now) {
        pauses.removeIf(pause -> pause.near(x, z));
        pauses.add(new Pause(x, z, now + (int) (pauseMinutes * MINUTE * (0.75 + 0.75 * random.nextDouble()))));
    }
}
