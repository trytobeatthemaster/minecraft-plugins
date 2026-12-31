package io.github.trytobeatthemaster.serverplugin.bewohner;

import org.bukkit.configuration.file.FileConfiguration;

/**
 * Schalter aus config.yml, Abschnitt bewohner.
 *
 * @param reach    so nah muss jemand sein, damit sie voll aktiv sind
 * @param limit    so viele sind höchstens zugleich aktiv
 * @param everyday Handlungen von allein
 * @param favors   Bitten mit kleinem Lohn
 * @param visits   gehen von sich aus auf Spieler zu
 * @param decor    Laternen an Türen und Schneemänner, als Anzeige
 */
record BewohnerSettings(boolean active, int reach, int limit, boolean everyday, boolean favors, boolean visits,
                        boolean decor) {

    static final String ACTIVE = "bewohner.aktiv";

    static BewohnerSettings load(FileConfiguration config) {
        return new BewohnerSettings(config.getBoolean(ACTIVE), Math.clamp(config.getInt("bewohner.reichweite"), 16, 96),
            Math.clamp(config.getInt("bewohner.hoechstens"), 0, 150), config.getBoolean("bewohner.alltag"),
            config.getBoolean("bewohner.bitten"), config.getBoolean("bewohner.besuche"),
            config.getBoolean("bewohner.deko"));
    }
}
