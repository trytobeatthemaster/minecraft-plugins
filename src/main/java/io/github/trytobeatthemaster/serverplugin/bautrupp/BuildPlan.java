package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayList;
import java.util.Comparator;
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

    /** Höhe, auf die das Gelände in dieser Spalte gebracht wird: darüber wird geräumt, darunter aufgefüllt. */
    default int level(int x, int z) {
        return 0;
    }

    /** Wird die Spalte bis zu dieser Höhe aufgefüllt? Im Wasser etwa nicht, dort wird nur darüber geräumt. */
    default boolean fills(int x, int z) {
        return true;
    }

    /** So tief wird unter dem Boden aufgefüllt. */
    default int depth() {
        return Builder.DEPTH;
    }

    /** Beim Umbau: was vom Alten zuerst wegkommt, von oben nach unten, mit dem Block, der dort noch steht. */
    default List<Map.Entry<Pos, String>> removed() {
        return List.of();
    }

    /** Alle Spalten der Baustelle in der Reihenfolge, in der sie geräumt werden: von innen nach außen. */
    default List<Pos> columns() {
        List<Pos> columns = new ArrayList<>();
        for (int z = -extent(); z <= extent(); z++) {
            for (int x = -extent(); x <= extent(); x++) {
                if (usesColumn(x, z)) {
                    columns.add(new Pos(x, level(x, z), z));
                }
            }
        }
        columns.sort(Comparator.comparingInt(column -> (int) Math.hypot(column.x(), column.z())));
        return columns;
    }

    /** Stellen, von denen aus der Trupp an einem Abschnitt arbeitet. */
    default List<Pos> spots(Part part) {
        return routes().around(part);
    }

    /** Was die Leute über den Fortschritt lesen, turn ist die Reihe, die gerade dran ist. */
    default String activity(int turn, int done, int total) {
        return done + " von " + total + " Bauwerken fertig";
    }

    /** Zahl der Villager. */
    default int crew() {
        return 14;
    }

    /** So lange dauern die Bauabschnitte ungefähr, in Ticks. */
    default int duration() {
        return 1900;
    }
}
