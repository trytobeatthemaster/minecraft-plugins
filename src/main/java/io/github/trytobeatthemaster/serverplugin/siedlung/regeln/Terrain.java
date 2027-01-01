package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Gelände um eine Glocke, gemessen von ihr aus. Muss auch außerhalb des Haupt-Threads und ohne Laden antworten. */
public interface Terrain {

    enum Ground { WIESE, WALD, FELS, ERZ, WASSER, SAND }

    int height(int x, int z);

    Ground ground(int x, int z);

    /** Spielerland mit Abstand, gesperrte Gebiete, Geschichte. Im Zweifel true. */
    boolean closed(int x, int z);

    /** Der Stadtplan hält das Feld frei: Straße, Platz, Garten oder Landschaft. Ohne Plan nie. */
    default boolean kept(int x, int z) {
        return false;
    }

    /** Liegt Schnee, braucht jedes Haus doppelt so viel Holz. */
    boolean snowy();

    /** Ein Burgplatz liegt in der Nähe. */
    boolean castle();
}
