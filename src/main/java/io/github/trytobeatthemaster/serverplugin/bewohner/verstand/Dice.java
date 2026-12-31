package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.SplittableRandom;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Zufall, der sich nachspielen lässt: gleiche Zutaten, gleiches Ergebnis. */
public final class Dice {

    private Dice() {
    }

    public static RandomGenerator of(UUID id, String purpose) {
        return new SplittableRandom(id.getMostSignificantBits() * 31 + id.getLeastSignificantBits() + purpose.hashCode() * 7919L);
    }

    /** Fester Wert von 0 bis unter 1 für diese Person, diesen Zweck und diesen Zeitpunkt. */
    public static double roll(UUID id, String purpose, long moment) {
        long mix = id.getMostSignificantBits() ^ id.getLeastSignificantBits() ^ purpose.hashCode() * 0x9E3779B97F4A7C15L
            ^ moment * 0xBF58476D1CE4E5B9L;
        mix = (mix ^ mix >>> 30) * 0xBF58476D1CE4E5B9L;
        mix = (mix ^ mix >>> 27) * 0x94D049BB133111EBL;
        return ((mix ^ mix >>> 31) >>> 11) * 0x1.0p-53;
    }
}
