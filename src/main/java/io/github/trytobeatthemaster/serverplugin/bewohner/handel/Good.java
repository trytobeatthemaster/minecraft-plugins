package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

/**
 * Was im Lager eines Dorfs liegt, gezählt in Lasten. Namen und Reihenfolge nie ändern, sie stehen in den gespeicherten
 * Dateien.
 */
public enum Good {
    HOLZ("Holz"), STEIN("Stein"), NAHRUNG("Nahrung"), WOLLE("Wolle"), METALL("Metall");

    private final String title;

    Good(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
