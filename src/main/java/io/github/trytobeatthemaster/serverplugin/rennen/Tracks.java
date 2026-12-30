package io.github.trytobeatthemaster.serverplugin.rennen;

import java.util.List;

/** Alle Strecken. Jede liegt weit weg von den anderen in derselben Welt. */
final class Tracks {

    private Tracks() {
    }

    /** Breiter Rundkurs zum Einsteigen. */
    static final Track CANDY_RING = new Track("zuckerstangen_ring", "Zuckerstangen-Ring",
        "Breit und flott, zwei Schanzen", 3, 6, 0, new double[][] {
            {0, 0, 100}, {40, -6, 100}, {80, 0, 100}, {106, 25, 102}, {97, 56, 104}, {62, 62, 104}, {42, 84, 102},
            {58, 112, 100}, {40, 136, 100}, {0, 134, 100}, {-32, 108, 101}, {-28, 74, 103}, {-56, 54, 103},
            {-80, 30, 101}, {-72, 4, 100}, {-40, -4, 100}})
        .tunnel(0.15, 38)
        .ramp(0.51, 10, 2.6).ramp(0.70, 10, 2.6)
        .items(0.10, 0.30, 0.63, 0.86)
        .boost(0.05, 0.26, 0.45, 0.80, 0.93);

    /** Acht mit Brücke, enger und mit mehr Höhe. */
    static final Track GLACIER_PASS = new Track("gletscherpass", "Gletscherpass",
        "Achterkurs mit Brücke und Eistunnel", 3, 5, 1000, new double[][] {
            {-72, -42, 100}, {-36, -38, 100}, {0, 0, 100}, {40, 42, 100}, {84, 62, 102}, {116, 36, 105},
            {110, -12, 108}, {78, -44, 110}, {38, -36, 110}, {0, 2, 110}, {-40, 44, 110}, {-84, 64, 108},
            {-120, 40, 104}, {-114, -10, 101}})
        .tunnel(0.33, 40)
        .ramp(0.21, 10, 3).ramp(0.74, 10, 3)
        .items(0.10, 0.29, 0.45, 0.59, 0.87)
        .boost(0.06, 0.41, 0.53, 0.83, 0.94);

    /** Reitweg durch den Winterwald mit Hindernissen und Schlucht. */
    static final Track REINDEER_TRAIL = new Track("rentierpfad", "Rentierpfad",
        "Hindernisse, Karotten und eine Schlucht", 2, 5, 2000, new double[][] {
            {0, 0, 100}, {45, -6, 100}, {88, 4, 101}, {114, 36, 103}, {102, 74, 104}, {66, 90, 103}, {30, 74, 102},
            {-2, 88, 101}, {-36, 108, 100}, {-74, 92, 100}, {-84, 48, 100}, {-52, 14, 100}})
        .canyon(0.74, 14)
        .hurdles(0.07, 0.17, 0.28, 0.38, 0.48, 0.58, 0.91);

    static final List<Track> SLED = List.of(CANDY_RING, GLACIER_PASS);
    static final List<Track> REINDEER = List.of(REINDEER_TRAIL);
}
