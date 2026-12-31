package io.github.trytobeatthemaster.serverplugin.kreaturen;

/** Ergebnis beim Feilschen: Änderung des Preises in Smaragden. */
final class Haggle {

    private Haggle() {
    }

    /** roll zwischen 0 und 1: zur Hälfte billiger, manchmal gleich, selten teurer. */
    static int outcome(double roll) {
        return roll < 0.5 ? -1 : roll < 0.8 ? 0 : 1;
    }
}
