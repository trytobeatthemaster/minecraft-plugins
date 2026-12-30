package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.ChristmasMarket;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.GiantSnowman;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.GiantTree;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.GiftPile;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.GingerbreadHouse;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.IcePalace;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.IceRink;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.Nativity;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.Nutcrackers;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.ReindeerSleigh;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.SnowGlobe;
import io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen.Workshop;
import java.util.List;

/**
 * Alle eingebauten Strukturen. Eine neue braucht eine Klasse in strukturen/ und eine Zeile hier.
 */
public final class Designs {

    public static final List<Design> ALL = List.of(
        new Design("weihnachtsmarkt", "Weihnachtsmarkt", 8, ChristmasMarket::build),
        new Design("riesenbaum", "Riesiger Weihnachtsbaum", 10, GiantTree::build),
        new Design("werkstatt", "Werkstatt des Weihnachtsmanns", 8, Workshop::build),
        new Design("lebkuchenhaus", "Lebkuchenhaus", 10, GingerbreadHouse::build),
        new Design("schlitten", "Rentierschlitten", 8, ReindeerSleigh::build),
        new Design("riesenschneemann", "Riesenschneemann", 10, GiantSnowman::build),
        new Design("schneekugel", "Schneekugel", 8, SnowGlobe::build),
        new Design("eisbahn", "Eisbahn", 8, IceRink::build),
        new Design("eispalast", "Eispalast", 5, IcePalace::build),
        new Design("krippe", "Krippe", 8, Nativity::build),
        new Design("nussknacker", "Nussknacker-Tor", 8, Nutcrackers::build),
        new Design("geschenkeberg", "Geschenkeberg", 10, GiftPile::build));

    private Designs() {
    }
}
