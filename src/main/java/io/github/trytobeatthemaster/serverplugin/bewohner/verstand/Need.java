package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Bedürfnis von 0 (dringend) bis 100 (gestillt). Reihenfolge nie ändern, sie steht in den gespeicherten Dateien. */
public enum Need {
    SATT("Hunger", 100),
    WARM("Kälte", 40),
    GESELLSCHAFT("Einsamkeit", 80),
    SPASS("Langeweile", 70),
    RUHE("Müdigkeit", 110),
    /** Fällt nur durch Ereignisse und erholt sich von selbst */
    SICHERHEIT("Angst", -50);

    private final String lack;
    private final double perDay;

    Need(String lack, double perDay) {
        this.lack = lack;
        this.perDay = perDay;
    }

    /** Wie der Mangel heißt. */
    public String lack() {
        return lack;
    }

    double perDay() {
        return perDay;
    }
}
