package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

/** Laufwege auf einer Baustelle, auf Höhe y = 1. Führt immer um alles herum, was gebaut ist oder noch gebaut wird. */
public final class Routes {

    private static final int[][] STEPS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}, {1, -1}, {1, 1}, {-1, 1}, {-1, -1}};

    private final Set<Pos> reachable = new LinkedHashSet<>();
    private final List<Pos> spots;
    private final Pos start;
    private final int extent;
    private final int width;
    private final boolean[] free;

    /** start: freie Stelle, von der aus alles erreichbar sein soll. */
    public Routes(BiPredicate<Integer, Integer> walkable, int extent, Pos start) {
        this.start = start;
        Deque<Pos> open = new ArrayDeque<>(List.of(start));
        reachable.add(start);
        while (!open.isEmpty()) {
            Pos from = open.poll();
            for (int side = 0; side < 4; side++) {
                Pos to = new Pos(from.x() + STEPS[side][0], 1, from.z() + STEPS[side][1]);
                if (Math.abs(to.x()) <= extent && Math.abs(to.z()) <= extent
                    && walkable.test(to.x(), to.z()) && reachable.add(to)) {
                    open.add(to);
                }
            }
        }
        spots = List.copyOf(reachable);
        this.extent = extent;
        width = 2 * extent + 3;
        free = new boolean[width * width];
        reachable.forEach(spot -> free[index(spot.x(), spot.z())] = true);
    }

    /** Alle Stellen, die man vom Platz aus zu Fuß erreicht. */
    public List<Pos> spots() {
        return spots;
    }

    public boolean isReachable(Pos pos) {
        return reachable.contains(new Pos(pos.x(), 1, pos.z()));
    }

    public Pos nearest(double x, double z) {
        Pos best = start;
        double bestDistance = Double.MAX_VALUE;
        for (Pos spot : spots) {
            double distance = Math.hypot(spot.x() - x, spot.z() - z);
            if (distance < bestDistance) {
                best = spot;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Stellen rund um einen Bauabschnitt, von denen aus man gut an ihm arbeiten kann. */
    public List<Pos> around(Blueprint.Part part) {
        Set<Pos> columns = new LinkedHashSet<>();
        part.blocks.keySet().forEach(pos -> columns.add(new Pos(pos.x(), 1, pos.z())));
        for (int reach = 1; reach <= 8; reach++) {
            Set<Pos> found = new LinkedHashSet<>();
            for (Pos column : columns) {
                for (int x = -reach; x <= reach; x++) {
                    for (int z = -reach; z <= reach; z++) {
                        Pos spot = new Pos(column.x() + x, 1, column.z() + z);
                        if (reachable.contains(spot)) {
                            found.add(spot);
                        }
                    }
                }
            }
            if (found.size() >= 4) {
                return List.copyOf(found);
            }
        }
        return spots;
    }

    /** Kürzester Weg ohne die Startstelle, leer wenn man schon da ist. */
    public List<Pos> path(Pos from, Pos to) {
        if (!reachable.contains(from) || !reachable.contains(to)) {
            return List.of();
        }
        // Auf großen Baustellen sind das Tausende Stellen, deshalb Felder statt Karten
        int[] cameFrom = new int[width * width];
        int[] open = new int[spots.size()];
        int start = index(from.x(), from.z());
        int goal = index(to.x(), to.z());
        cameFrom[start] = start + 1;
        open[0] = start;
        for (int head = 0, tail = 1; head < tail && cameFrom[goal] == 0; head++) {
            int current = open[head];
            for (int[] step : STEPS) {
                int next = current + step[0] + step[1] * width;
                // Nicht schräg durch Ecken
                if (free[next] && cameFrom[next] == 0 && free[current + step[0]] && free[current + step[1] * width]) {
                    cameFrom[next] = current + 1;
                    open[tail++] = next;
                }
            }
        }
        if (cameFrom[goal] == 0) {
            return List.of();
        }
        List<Pos> path = new ArrayList<>();
        for (int at = goal; at != start; at = cameFrom[at] - 1) {
            path.add(new Pos(at % width - extent - 1, 1, at / width - extent - 1));
        }
        Collections.reverse(path);
        return path;
    }

    /** Rundherum bleibt ein Rand, damit Nachbarn nie außerhalb liegen. */
    private int index(int x, int z) {
        return (z + extent + 1) * width + x + extent + 1;
    }
}
