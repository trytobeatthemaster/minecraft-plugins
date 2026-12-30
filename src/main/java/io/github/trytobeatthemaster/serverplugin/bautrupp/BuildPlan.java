package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.List;
import java.util.Map;

/**
 * Was ein {@link Builder} bauen soll. Koordinaten sind relativ zur Mitte, y = 0 ist der Boden.
 * Muss bei gleichem Seed immer gleich sein, damit es nach einem Neustart weitergehen kann.
 */
public interface BuildPlan {

    /** Alles liegt waagerecht innerhalb dieses Abstands zur Mitte. */
    int extent();

    /** Bauabschnitte, die gleichzeitig entstehen. */
    List<Part> parts();

    /** Der Boden in der Reihenfolge, in der er verlegt wird. */
    List<Map.Entry<Pos, String>> floorOrder();

    Routes routes();

    /** Geplanter Block an dieser Stelle, null wenn dort nichts hinkommt. */
    String blockAt(Pos pos);

    /** Gehört die Spalte zur Baustelle? Nur dort wird geräumt. */
    boolean usesColumn(int x, int z);

    /** Zahl der Villager. */
    default int crew() {
        return 14;
    }

    /** So lange dauern die Bauabschnitte ungefähr, in Ticks. */
    default int duration() {
        return 1900;
    }
}
