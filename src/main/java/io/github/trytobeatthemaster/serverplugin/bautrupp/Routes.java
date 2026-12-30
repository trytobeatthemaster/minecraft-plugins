package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

/** Laufwege auf einer Baustelle, auf Höhe y = 1. Führt immer um alles herum, was gebaut ist oder noch gebaut wird. */
public final class Routes {

    private static final int[][] STEPS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}, {1, -1}, {1, 1}, {-1, 1}, {-1, -1}};

    private final Set<Pos> reachable = new LinkedHashSet<>();
    private final List<Pos> spots;
    private final Pos start;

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
        Map<Pos, Pos> cameFrom = new HashMap<>();
        Deque<Pos> open = new ArrayDeque<>(List.of(from));
        cameFrom.put(from, from);
        while (!open.isEmpty() && !cameFrom.containsKey(to)) {
            Pos current = open.poll();
            for (int[] step : STEPS) {
                Pos next = new Pos(current.x() + step[0], 1, current.z() + step[1]);
                // Nicht schräg durch Ecken
                if (reachable.contains(next) && !cameFrom.containsKey(next)
                    && reachable.contains(new Pos(current.x() + step[0], 1, current.z()))
                    && reachable.contains(new Pos(current.x(), 1, current.z() + step[1]))) {
                    cameFrom.put(next, current);
                    open.add(next);
                }
            }
        }
        if (!cameFrom.containsKey(to)) {
            return List.of();
        }
        List<Pos> path = new ArrayList<>();
        for (Pos at = to; !at.equals(from); at = cameFrom.get(at)) {
            path.add(at);
        }
        Collections.reverse(path);
        return path;
    }
}
