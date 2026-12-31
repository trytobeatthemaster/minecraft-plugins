package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Was im Lager liegt, gezählt in Lasten. Reihenfolge nie ändern, sie steht in den gespeicherten Dateien. */
public enum Good {
    HOLZ("Holz", true), STEIN("Stein", true), NAHRUNG("Nahrung", true), WOLLE("Wolle", true), METALL("Metall", true),
    BROT("Brot", false), WERKZEUG("Werkzeug", false), KEKSE("Kekse", false);

    private final String title;
    private final boolean raw;

    Good(String title, boolean raw) {
        this.title = title;
        this.raw = raw;
    }

    public String title() {
        return title;
    }

    public boolean raw() {
        return raw;
    }

    boolean food() {
        return this == NAHRUNG || this == BROT;
    }
}
