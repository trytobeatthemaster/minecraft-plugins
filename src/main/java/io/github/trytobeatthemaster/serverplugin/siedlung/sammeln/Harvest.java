package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Möglichst viele reife Pflanzen in einem Griffkreis, bei Gleichstand zuerst die vordere Reihe. */
record Harvest(Point stand, List<Point> crops) {

    static Harvest choose(Set<Point> ripe) {
        Harvest best = null;
        for (Point p : ripe) {
            List<Point> near = ripe.stream().filter(other -> distance(p, other) <= 9)
                .sorted(Comparator.<Point>comparingInt(other -> distance(p, other)).thenComparingInt(Point::z)
                    .thenComparingInt(Point::x)).limit(8).toList();
            if (near.size() >= 4 && (best == null || near.size() > best.crops.size())) {
                best = new Harvest(p, near);
                if (near.size() == 8) {
                    break;
                }
            }
        }
        return best;
    }

    private static int distance(Point a, Point b) {
        int x = a.x() - b.x();
        int z = a.z() - b.z();
        return x * x + z * z;
    }
}
