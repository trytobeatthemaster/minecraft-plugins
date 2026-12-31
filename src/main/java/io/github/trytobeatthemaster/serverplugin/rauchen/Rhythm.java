package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Wie oft in einem Dorf geraucht wird. Ein Dorf ist hier einfach die Umgebung eines Punktes. Zeiten in Ticks der Welt,
 * die der Aufrufer mitgibt. Sie laufen nach einem Neustart weiter, deshalb lassen sich die Pausen speichern.
 */
final class Rhythm {

    /** So weit reicht ein Dorf */
    static final int VILLAGE = 64;
    private static final int MINUTE = 60 * 20;
    private static final int FORGET = 60 * MINUTE;

    private record Pause(int x, int z, long until) {

        boolean near(double toX, double toZ) {
            return Math.hypot(x - toX, z - toZ) < VILLAGE;
        }
    }

    private final int pauseMinutes;
    private final RandomGenerator random;
    private final List<Pause> pauses = new ArrayList<>();

    /**
     * @param pauseMinutes im Schnitt so lange ist zwischen zwei Raucherpausen Ruhe
     * @param saved        Ergebnis von {@link #save}, leer beim ersten Mal
     */
    Rhythm(int pauseMinutes, RandomGenerator random, String saved) {
        this.pauseMinutes = Math.max(1, pauseMinutes);
        this.random = random;
        for (String pause : saved.isEmpty() ? new String[0] : saved.split(";")) {
            String[] parts = pause.split(",");
            pauses.add(new Pause(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Long.parseLong(parts[2])));
        }
    }

    String save() {
        return pauses.stream().map(pause -> pause.x + "," + pause.z + "," + pause.until).collect(Collectors.joining(";"));
    }

    /** Darf hier jemand rauchen? Wer ein Dorf gerade erst erreicht, sieht nicht sofort eine Pause. */
    boolean due(double x, double z, long now) {
        pauses.removeIf(pause -> now - pause.until > FORGET);
        List<Pause> here = pauses.stream().filter(pause -> pause.near(x, z)).toList();
        if (here.isEmpty()) {
            add(x, z, now, 0.1 + 0.3 * random.nextDouble());
            return false;
        }
        return here.stream().allMatch(pause -> now >= pause.until);
    }

    /** Nach einer Runde ist wieder lange Ruhe. */
    void rest(double x, double z, long now) {
        pauses.removeIf(pause -> pause.near(x, z));
        add(x, z, now, 0.75 + 0.75 * random.nextDouble());
    }

    /** Die Runde hat niemand mitbekommen, also kommt die nächste früher. */
    void unnoticed(double x, double z, long now) {
        pauses.removeIf(pause -> pause.near(x, z));
        add(x, z, now, 0.2 + 0.1 * random.nextDouble());
    }

    private void add(double x, double z, long now, double share) {
        pauses.add(new Pause((int) x, (int) z, now + (long) (pauseMinutes * MINUTE * share)));
    }
}
