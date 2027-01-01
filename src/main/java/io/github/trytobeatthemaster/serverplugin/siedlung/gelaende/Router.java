package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.BiPredicate;

/** Sucht einen begehbaren Weg um Hindernisse herum: kurz, flach und trocken. */
final class Router {

    private static final int[][] STEPS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}, {1, -1}, {1, 1}, {-1, 1}, {-1, -1}};
    /** So viel Umweg ist eine Stufe wert */
    private static final double CLIMB = 3;

    private record Open(int index, double cost, int turn) implements Comparable<Open> {

        @Override
        public int compareTo(Open other) {
            int byCost = Double.compare(cost, other.cost);
            // Bei Gleichstand immer derselbe Weg
            return byCost != 0 ? byCost : Integer.compare(turn, other.turn);
        }
    }

    private Router() {
    }

    /**
     * @param frame weiter weg wird nicht gesucht
     * @param free  darf man hier gehen? Start und Ziel müssen es nicht sein
     * @return von from bis zum ersten Feld, das goal erfüllt, beide eingeschlossen. Leer, wenn es keinen Weg gibt
     */
    static List<Point> find(Field field, Area frame, Point from, BiPredicate<Integer, Integer> goal, BiPredicate<Integer, Integer> free) {
        int width = frame.width();
        double[] cost = new double[width * frame.depth()];
        int[] before = new int[cost.length];
        Arrays.fill(cost, Double.MAX_VALUE);
        PriorityQueue<Open> queue = new PriorityQueue<>();
        int start = (from.z() - frame.minZ()) * width + from.x() - frame.minX();
        int turn = 0;
        cost[start] = 0;
        before[start] = -1;
        queue.add(new Open(start, 0, turn++));
        while (!queue.isEmpty()) {
            Open now = queue.poll();
            if (now.cost > cost[now.index]) {
                continue;
            }
            int x = now.index % width + frame.minX();
            int z = now.index / width + frame.minZ();
            if (goal.test(x, z)) {
                return path(before, now.index, width, frame);
            }
            for (int[] step : STEPS) {
                int nextX = x + step[0];
                int nextZ = z + step[1];
                if (!frame.has(nextX, nextZ) || !field.knows(nextX, nextZ) || !goal.test(nextX, nextZ) && !free.test(nextX, nextZ)
                    || step[0] != 0 && step[1] != 0 && !(free.test(nextX, z) && free.test(x, nextZ))) {
                    continue;
                }
                int climb = Math.abs(field.walk(nextX, nextZ) - field.walk(x, z));
                if (climb > 1) {
                    continue;
                }
                double next = now.cost + Math.hypot(step[0], step[1]) + CLIMB * climb;
                int index = (nextZ - frame.minZ()) * width + nextX - frame.minX();
                if (next < cost[index] - 1e-9) {
                    cost[index] = next;
                    before[index] = now.index;
                    queue.add(new Open(index, next, turn++));
                }
            }
        }
        return List.of();
    }

    private static List<Point> path(int[] before, int last, int width, Area frame) {
        Deque<Point> path = new ArrayDeque<>();
        for (int at = last; at >= 0; at = before[at]) {
            path.addFirst(new Point(at % width + frame.minX(), at / width + frame.minZ()));
        }
        return List.copyOf(path);
    }
}
