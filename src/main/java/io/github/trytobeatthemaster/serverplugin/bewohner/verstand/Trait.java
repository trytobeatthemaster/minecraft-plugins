package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Achse der Persönlichkeit, je von -2 bis 2. Reihenfolge nie ändern, sie steht in den gespeicherten Dateien. */
public enum Trait {
    GESELLIG("eigenbrötlerisch", "gesellig"),
    MUTIG("ängstlich", "mutig"),
    FLEISSIG("gemütlich", "fleißig"),
    GROSSZUEGIG("sparsam", "großzügig"),
    ALBERN("ernst", "albern");

    private final String low;
    private final String high;

    Trait(String low, String high) {
        this.low = low;
        this.high = high;
    }

    /** Marke fürs Antwortbuch, leer wenn nicht auffällig. */
    public String tag(int value) {
        return value == 0 ? "" : value < 0 ? low : high;
    }

    /** Eigenschaftswort zum Wert, leer wenn nicht auffällig. */
    public String word(int value) {
        return value == 0 ? "" : (Math.abs(value) == 1 ? "etwas " : "") + (value < 0 ? low : high);
    }
}
