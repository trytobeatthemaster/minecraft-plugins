package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Set;

/**
 * Weihnachtliche Landschaft. Zugrunde liegt ein verschneites Vanilla-Biom für Schneefall und Tiere,
 * Boden, Bäume und Deko kommen von uns.
 */
enum Zone {
    CANDY("zuckerstangenwald", "Zuckerstangenwald", "snowy_taiga", Set.of("schlitten", "geschenkeberg", "schneekugel")),
    GINGERBREAD("lebkuchenhuegel", "Lebkuchenhügel", "snowy_plains", Set.of("lebkuchenhaus", "nussknacker", "geschenkeberg")),
    FROSTLIGHT("frostlichtwald", "Frostlichtwald", "grove", Set.of("riesenbaum", "krippe", "weihnachtsmarkt", "werkstatt")),
    NORTH_POLE("nordpolebene", "Nordpolebene", "snowy_plains", Set.of("eispalast", "eisbahn", "riesenschneemann", "werkstatt"));

    private final String id;
    private final String title;
    private final String biome;
    private final Set<String> favorites;

    Zone(String id, String title, String biome, Set<String> favorites) {
        this.id = id;
        this.title = title;
        this.biome = biome;
        this.favorites = favorites;
    }

    String id() {
        return id;
    }

    String title() {
        return title;
    }

    String biome() {
        return biome;
    }

    /** Strukturen, die hier besonders oft stehen. */
    Set<String> favorites() {
        return favorites;
    }
}
