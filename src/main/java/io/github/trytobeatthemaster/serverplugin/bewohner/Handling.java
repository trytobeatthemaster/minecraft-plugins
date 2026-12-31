package io.github.trytobeatthemaster.serverplugin.bewohner;

/** Einstufung eines Villagers. Im Zweifel VANILLA. */
public enum Handling {
    BEWOHNER("lebt auf"),
    VANILLA("bleibt Vanilla"),
    /** Figur von Markt, Bautrupp oder einem Befehl mit eigener Markierung */
    FREMD("gehört jemand anderem");

    private final String title;

    Handling(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
