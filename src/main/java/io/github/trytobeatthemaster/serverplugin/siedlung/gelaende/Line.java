package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.List;

/**
 * Ein Weg als Kette benachbarter Felder in seiner Mitte.
 *
 * @param id    Kennung der Straße, bei einem Zugang {@link #APPROACH} und die Nummer des Bauplatzes
 * @param phase Etappe des Plans. 0 ist von Anfang an da
 */
record Line(String id, int width, int phase, List<Point> nodes) {

    static final String APPROACH = "zugang_";
    static final String FORECOURT = APPROACH + "vor_";

    Line {
        nodes = List.copyOf(nodes);
    }

    /** Führt rund um einen Platz und hat unterwegs keine Lücke. */
    boolean closes() {
        return nodes.size() > 4 && nodes.getFirst().equals(nodes.getLast());
    }

    boolean isApproach() {
        return id.startsWith(APPROACH);
    }

    boolean isForecourt() {
        return id.startsWith(FORECOURT);
    }
}
