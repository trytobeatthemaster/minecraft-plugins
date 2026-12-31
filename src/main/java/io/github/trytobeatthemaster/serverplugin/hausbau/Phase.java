package io.github.trytobeatthemaster.serverplugin.hausbau;

/** Gewerke in der Reihenfolge, in der sie auf die Baustelle kommen. */
public enum Phase {
    FUNDAMENT("Fundament"), ROHBAU("Rohbau"), DACH("Dach"), AUSBAU("Ausbau"), EINRICHTUNG("Einrichtung"), SCHMUCK("Schmuck"),
    WEIHNACHT("Weihnachtsschmuck");

    public final String title;

    Phase(String title) {
        this.title = title;
    }
}
