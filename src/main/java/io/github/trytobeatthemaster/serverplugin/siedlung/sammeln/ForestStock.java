package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Ein mehrstämmiger Baum zählt nur an seinem Fuß. */
final class ForestStock {

    final Set<Point> trees = new HashSet<>();
    final Set<Point> young = new HashSet<>();
    private int cursor;
    private boolean counted;
    private int seed;

    /** Über den ganzen Ring streuen, nach einem Umlauf reicht die Schätzung für die Schonung. */
    Point next(int bellX, int bellZ) {
        cursor = (cursor + 7919) % (181 * 181);
        counted |= cursor == 0;
        int dx = cursor % 181 - 90;
        int dz = cursor / 181 - 90;
        int distance = dx * dx + dz * dz;
        return distance >= 24 * 24 && distance <= 90 * 90 ? new Point(bellX + dx, bellZ + dz) : null;
    }

    boolean scarce() {
        return counted && trees.size() + young.size() < 8;
    }

    Point nearest(double x, double z, Predicate<Point> available) {
        return trees.stream().filter(available).min(Comparator.comparingDouble(p -> Math.hypot(x - p.x(), z - p.z()))).orElse(null);
    }

    Point tend(List<Point> spots, boolean plant, Predicate<Point> available) {
        Point care = null;
        for (int i = 0; i < spots.size(); i++) {
            Point p = spots.get(Math.floorMod(seed++, spots.size()));
            if (trees.contains(p) || !available.test(p)) {
                continue;
            }
            if (young.contains(p)) {
                care = p;
            } else if (plant) {
                return p;
            }
        }
        return care;
    }
}
