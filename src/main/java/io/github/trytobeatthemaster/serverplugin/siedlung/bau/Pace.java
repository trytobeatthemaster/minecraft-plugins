package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

/** Wie schnell Hände bauen. Das ruhige Tempo gibt schon der erlaubte Anteil vor, hier steht, wie schnell sie aufholen dürfen. */
final class Pace {

    /** So lange ist an einem Haus gewöhnlich zu tun, in Ticks: zweieinhalb Dorftage mit je 13 000 Ticks Arbeitszeit */
    private static final double USUAL = 2.5 * 13_000;
    private static final double CATCH_UP = 3;
    /** Auch eine Bank braucht ein paar Minuten, aber keine Stunde */
    private static final double SLOWEST = 1 / 40.0;

    private Pace() {
    }

    /** Höchstens so viele Blöcke je Tick, dreimal so schnell wie sonst. */
    static double most(double blocks) {
        return Math.max(SLOWEST, CATCH_UP * blocks / USUAL);
    }
}
