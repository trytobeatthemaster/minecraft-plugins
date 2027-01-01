package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.List;

/**
 * Wohin Bewohner in einem Bau gehören, relativ zur Mitte des Bauplatzes.
 *
 * @param door null, wenn man dort gar nicht hineingeht
 * @param beds Fußenden
 */
record Furnishing(Pos door, List<Pos> beds, List<Pos> workplaces, List<Pos> stores) {

    static final Furnishing NONE = new Furnishing(null, List.of(), List.of(), List.of());

    Furnishing {
        beds = List.copyOf(beds);
        workplaces = List.copyOf(workplaces);
        stores = List.copyOf(stores);
    }

    boolean isEmpty() {
        return door == null && beds.isEmpty() && workplaces.isEmpty() && stores.isEmpty();
    }
}
