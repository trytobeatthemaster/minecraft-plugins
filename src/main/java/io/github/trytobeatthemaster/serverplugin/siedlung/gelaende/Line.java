package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.ArrayList;
import java.util.List;

/**
 * Ein Weg als Kette benachbarter Felder in seiner Mitte.
 *
 * @param id    Kennung der Straße, bei einem Zugang {@link #APPROACH} und die Nummer des Bauplatzes
 * @param phase Etappe des Plans. 0 ist von Anfang an da
 */
record Line(String id, int width, int phase, List<Point> nodes) {

    static final String APPROACH = "zugang_";

    Line {
        nodes = List.copyOf(nodes);
    }

    /** Alle Felder von Punkt zu Punkt, jedes berührt das vorige mindestens an einer Ecke. */
    static List<Point> raster(List<Point> points) {
        List<Point> nodes = new ArrayList<>();
        nodes.add(points.getFirst());
        for (int i = 1; i < points.size(); i++) {
            Point from = points.get(i - 1);
            Point to = points.get(i);
            int steps = Math.max(Math.abs(to.x() - from.x()), Math.abs(to.z() - from.z()));
            for (int step = 1; step <= steps; step++) {
                nodes.add(new Point(from.x() + Math.round((to.x() - from.x()) * step / (float) steps),
                    from.z() + Math.round((to.z() - from.z()) * step / (float) steps)));
            }
        }
        return nodes;
    }

    /** Wie weit ein Feld neben der Mitte liegt, im Quadrat. Gerade Breiten haben ihre Mitte auf der Kante. */
    static double away(int width, int dx, int dz) {
        double shift = width % 2 == 0 ? 0.5 : 0;
        return (dx - shift) * (dx - shift) + (dz - shift) * (dz - shift);
    }

    static boolean covers(int width, int dx, int dz) {
        return away(width, dx, dz) <= width * width / 4.0;
    }

    boolean isApproach() {
        return id.startsWith(APPROACH);
    }
}
