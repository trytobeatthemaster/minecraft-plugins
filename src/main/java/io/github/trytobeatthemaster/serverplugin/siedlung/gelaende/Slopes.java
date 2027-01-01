package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Höhen für ein Wegenetz: so nah am Boden wie möglich, aber höchstens eine Stufe je zwei Schritte. Für alle Wege zusammen gerechnet,
 * damit sie an jeder Kreuzung zusammenpassen. Was schon gebaut ist, behält seine Höhe.
 */
final class Slopes {

    static final int UNKNOWN = Integer.MIN_VALUE;
    /** Stufen je Schritt */
    private static final double STEEPEST = 0.5;
    /** Wege, die so nah beieinander liegen, berühren sich */
    private static final int TOUCH = 3;

    private record Open(int node, double value) {
    }

    private final List<Point> nodes;
    private final int[][] neighbours;

    Slopes(List<Point> nodes) {
        this.nodes = nodes;
        Map<Point, Integer> index = new HashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            index.put(nodes.get(i), i);
        }
        neighbours = new int[nodes.size()][];
        for (int i = 0; i < neighbours.length; i++) {
            List<Integer> near = new ArrayList<>();
            for (int dz = -TOUCH; dz <= TOUCH; dz++) {
                for (int dx = -TOUCH; dx <= TOUCH; dx++) {
                    Integer other = index.get(new Point(nodes.get(i).x() + dx, nodes.get(i).z() + dz));
                    if (other != null && other != i) {
                        near.add(other);
                    }
                }
            }
            neighbours[i] = near.stream().mapToInt(Integer::intValue).toArray();
        }
    }

    /**
     * @param wanted Höhe des Bodens oder {@link #UNKNOWN}
     * @param fixed  feste Höhe oder {@link #UNKNOWN}
     * @return {@link #UNKNOWN}, wo es nichts gibt, woran sich der Weg halten kann
     */
    int[] solve(int[] wanted, int[] fixed) {
        double[] low = spread(wanted, 1);
        double[] high = spread(wanted, -1);
        double[] atMost = spread(fixed, 1);
        double[] atLeast = spread(fixed, -1);
        int[] result = new int[wanted.length];
        for (int i = 0; i < result.length; i++) {
            boolean free = Double.isInfinite(low[i]);
            double middle = free ? atLeast[i] : (low[i] + high[i]) / 2;
            result[i] = fixed[i] != UNKNOWN ? fixed[i] : free && Double.isInfinite(atLeast[i]) ? UNKNOWN
                : (int) Math.floor(Math.max(atLeast[i], Math.min(atMost[i], middle)) + 1e-6);
        }
        return result;
    }

    /** Vorzeichen 1: Wie hoch darf es hier höchstens sein, wenn man von jeder Vorgabe aus steigt? -1: wie tief mindestens. */
    private double[] spread(int[] given, int sign) {
        double[] best = new double[given.length];
        Arrays.fill(best, Double.POSITIVE_INFINITY);
        PriorityQueue<Open> queue = new PriorityQueue<>((a, b) -> a.value != b.value ? Double.compare(a.value, b.value)
            : Integer.compare(a.node, b.node));
        for (int i = 0; i < given.length; i++) {
            if (given[i] != UNKNOWN) {
                best[i] = sign * given[i];
                queue.add(new Open(i, best[i]));
            }
        }
        while (!queue.isEmpty()) {
            Open now = queue.poll();
            if (now.value > best[now.node]) {
                continue;
            }
            Point from = nodes.get(now.node);
            for (int next : neighbours[now.node]) {
                Point to = nodes.get(next);
                double value = now.value + STEEPEST * Math.hypot(to.x() - from.x(), to.z() - from.z());
                if (value < best[next] - 1e-9) {
                    best[next] = value;
                    queue.add(new Open(next, value));
                }
            }
        }
        for (int i = 0; i < best.length; i++) {
            best[i] *= sign;
        }
        return best;
    }
}
