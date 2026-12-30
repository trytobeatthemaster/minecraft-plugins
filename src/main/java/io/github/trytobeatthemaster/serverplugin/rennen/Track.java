package io.github.trytobeatthemaster.serverplugin.rennen;

import java.util.ArrayList;
import java.util.List;

/**
 * Eine geschlossene Rennstrecke als Mittellinie mit einem Messpunkt pro Block.
 * Bewusst ohne Bukkit, damit sich Strecken und Fahrphysik testen lassen.
 */
final class Track {

    /** Zone neben der Fahrbahn: 3 Blöcke Tiefschnee, dann die Bande. */
    static final int SHOULDER = 3;
    /** So viel Höhe muss zwischen zwei Streckenteilen liegen, die sich kreuzen. */
    static final double BRIDGE_CLEARANCE = 6;
    private static final int SEARCH = 12;

    /** Ort auf der Strecke. s: Blöcke ab Start, lateral: Abstand zur Mitte, rechts positiv. */
    record Spot(int index, double s, double lateral) {
    }

    record Point(double x, double y, double z) {
    }

    final String id;
    final String title;
    final String blurb;
    final int laps;
    final int halfWidth;
    final int length;

    private final double[] x;
    private final double[] y;
    private final double[] z;
    private final boolean[] bridge;
    private final boolean[] tunnel;
    private final boolean[] canyon;
    private final boolean[] used;

    final List<Integer> itemRows = new ArrayList<>();
    final List<Integer> boostPads = new ArrayList<>();
    final List<Integer> hurdles = new ArrayList<>();
    final List<Integer> ramps = new ArrayList<>();
    int starGate = -1;
    int canyonStart = -1;
    int canyonEnd = -1;

    /** points: Stützpunkte {x, z, y} im Uhrzeigersinn oder dagegen, der erste liegt am Start. */
    Track(String id, String title, String blurb, int laps, int halfWidth, int originX, double[][] points) {
        this.id = id;
        this.title = title;
        this.blurb = blurb;
        this.laps = laps;
        this.halfWidth = halfWidth;

        List<double[]> fine = new ArrayList<>();
        int steps = 200;
        for (int i = 0; i < points.length; i++) {
            for (int k = 0; k < steps; k++) {
                double[] p = new double[3];
                for (int axis = 0; axis < 3; axis++) {
                    p[axis] = catmullRom(points[Math.floorMod(i - 1, points.length)][axis], points[i][axis],
                        points[(i + 1) % points.length][axis], points[(i + 2) % points.length][axis], k / (double) steps);
                }
                fine.add(p);
            }
        }
        double[] distance = new double[fine.size() + 1];
        for (int i = 0; i < fine.size(); i++) {
            double[] a = fine.get(i);
            double[] b = fine.get((i + 1) % fine.size());
            distance[i + 1] = distance[i] + Math.hypot(b[0] - a[0], b[1] - a[1]);
        }
        length = (int) Math.round(distance[fine.size()]);
        double[][] even = new double[length][];
        int cursor = 0;
        for (int i = 0; i < length; i++) {
            double wanted = distance[fine.size()] * i / length;
            while (distance[cursor + 1] < wanted) {
                cursor++;
            }
            double t = (wanted - distance[cursor]) / Math.max(1e-9, distance[cursor + 1] - distance[cursor]);
            double[] a = fine.get(cursor);
            double[] b = fine.get((cursor + 1) % fine.size());
            even[i] = new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
        }

        x = new double[length];
        y = new double[length];
        z = new double[length];
        bridge = new boolean[length];
        tunnel = new boolean[length];
        canyon = new boolean[length];
        used = new boolean[length];
        fill(even, originX, 0);
        fill(even, originX, straightest(0, 14, 14));
        findBridges();
        reserve(-16, 8);
    }

    private void fill(double[][] points, int originX, int shift) {
        for (int i = 0; i < length; i++) {
            double[] p = points[(i + shift) % length];
            x[i] = p[0] + originX;
            z[i] = p[1];
            y[i] = terrace(p[2]);
        }
    }

    /** Fasst Steigungen zu weichen Stufen zusammen, damit dazwischen ebene Fahrbahn sichtbar bleibt. */
    private static double terrace(double height) {
        double full = Math.floor(height + 1e-6);
        double t = Math.clamp((height - full - 0.2) / 0.6, 0, 1);
        return full + t * t * (3 - 2 * t);
    }

    private static double catmullRom(double a, double b, double c, double d, double t) {
        return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }

    private void findBridges() {
        for (int i = 0; i < length; i++) {
            for (int j = 0; j < length && !bridge[i]; j++) {
                bridge[i] = isFar(i, j) && y[i] > y[j]
                    && Math.hypot(x[i] - x[j], z[i] - z[j]) <= 2 * (halfWidth + SHOULDER + 1) + 1;
            }
        }
    }

    // ----------------------------------------------------------- Ausstattung

    Track tunnel(double at, int size) {
        int from = (int) (at * length);
        for (int i = from; i < from + size; i++) {
            tunnel[wrap(i)] = !bridge[wrap(i)];
        }
        return this;
    }

    /** Schanze: steigt an und bricht dann ab, so dass man abhebt. */
    Track ramp(double at, int size, double height) {
        int from = place(at, size + 24);
        for (int i = 0; i <= size; i++) {
            double t = i / (double) size;
            y[wrap(from + i)] += height * t * t;
        }
        ramps.add(from);
        return this;
    }

    Track boost(double... at) {
        for (double fraction : at) {
            boostPads.add(place(fraction, 6));
        }
        return this;
    }

    Track items(double... at) {
        for (double fraction : at) {
            itemRows.add(place(fraction, 3));
        }
        return this;
    }

    Track hurdles(double... at) {
        for (double fraction : at) {
            hurdles.add(wrap(place(fraction, 24) + 10));
        }
        return this;
    }

    /** Schlucht zum Überfliegen, davor ein Sternentor. */
    Track canyon(double at, int size) {
        int from = place(at, size + 44);
        starGate = from;
        canyonStart = wrap(from + 22);
        canyonEnd = wrap(canyonStart + size);
        for (int i = 0; i < size; i++) {
            canyon[wrap(canyonStart + i)] = true;
        }
        return this;
    }

    /** Sucht rund um den Wunschort das geradeste freie Stück und belegt es. */
    private int place(double at, int size) {
        int best = straightest((int) (at * length), 0, size);
        reserve(best - 3, best + size + 3);
        return best;
    }

    private void reserve(int from, int to) {
        for (int i = from; i < to; i++) {
            used[wrap(i)] = true;
        }
    }

    private int straightest(int around, int before, int after) {
        int best = -1;
        double bestBend = Double.POSITIVE_INFINITY;
        for (int offset = -30; offset <= 30; offset++) {
            int candidate = wrap(around + offset);
            double bend = Math.abs(offset) * 0.1;
            boolean free = true;
            for (int i = -before; i < after; i++) {
                int here = wrap(candidate + i);
                free &= !used[here] && !tunnel[here] && !bridge[here];
                bend += Math.abs(bend(candidate + i, 1));
            }
            if (free && bend < bestBend) {
                bestBend = bend;
                best = candidate;
            }
        }
        if (best < 0) {
            throw new IllegalStateException(id + ": kein Platz bei " + around);
        }
        return best;
    }

    // -------------------------------------------------------------- Abfragen

    /** Nächster Messpunkt in der Nähe des letzten. So bleibt man auch auf einer Brücke auf der richtigen Ebene. */
    Spot locate(double px, double pz, int hint) {
        int best = wrap(hint);
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int i = hint - SEARCH; i <= hint + SEARCH; i++) {
            int here = wrap(i);
            double distance = square(px - x[here]) + square(pz - z[here]);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = here;
            }
        }
        double dx = px - x[best];
        double dz = pz - z[best];
        double along = dx * directionX(best) + dz * directionZ(best);
        return new Spot(best, floorMod(best + Math.clamp(along, -0.5, 0.5)), sideways(best, dx, dz));
    }

    double sideways(int i, double dx, double dz) {
        return -dx * directionZ(i) + dz * directionX(i);
    }

    Point point(double s, double lateral) {
        double at = floorMod(s);
        int i = (int) at;
        int next = wrap(i + 1);
        double t = at - i;
        double dx = directionX(i) + (directionX(next) - directionX(i)) * t;
        double dz = directionZ(i) + (directionZ(next) - directionZ(i)) * t;
        return new Point(x[wrap(i)] + (x[next] - x[wrap(i)]) * t - dz * lateral, height(s),
            z[wrap(i)] + (z[next] - z[wrap(i)]) * t + dx * lateral);
    }

    double height(double s) {
        double at = floorMod(s);
        int i = wrap((int) at);
        return y[i] + (y[wrap(i + 1)] - y[i]) * (at - Math.floor(at));
    }

    /** Fahrtrichtung als Minecraft-Blickwinkel. */
    float yaw(double s) {
        int i = wrap((int) Math.round(floorMod(s)));
        return (float) Math.toDegrees(Math.atan2(-directionX(i), directionZ(i)));
    }

    /** Richtungsänderung in Grad über die nächsten Blöcke, rechts positiv. */
    double bend(int from, int blocks) {
        return degrees(yaw(from + blocks) - yaw(from));
    }

    private double directionX(int i) {
        return (x[wrap(i + 1)] - x[wrap(i - 1)]) / span(i);
    }

    private double directionZ(int i) {
        return (z[wrap(i + 1)] - z[wrap(i - 1)]) / span(i);
    }

    private double span(int i) {
        return Math.hypot(x[wrap(i + 1)] - x[wrap(i - 1)], z[wrap(i + 1)] - z[wrap(i - 1)]);
    }

    double x(int i) {
        return x[wrap(i)];
    }

    double y(int i) {
        return y[wrap(i)];
    }

    double z(int i) {
        return z[wrap(i)];
    }

    boolean isBridge(int i) {
        return bridge[wrap(i)];
    }

    boolean isTunnel(int i) {
        return tunnel[wrap(i)];
    }

    boolean isCanyon(int i) {
        return canyon[wrap(i)];
    }

    /** So weit kommt man seitlich, bevor die Bande im Weg ist. */
    double limit(int i) {
        return isBridge(i) || isTunnel(i) ? halfWidth : halfWidth + SHOULDER;
    }

    boolean isFar(int i, int j) {
        int gap = Math.abs(wrap(i) - wrap(j));
        return Math.min(gap, length - gap) > 60;
    }

    int wrap(int i) {
        return Math.floorMod(i, length);
    }

    /** Kürzester Weg von a nach b, vorwärts positiv. */
    double delta(double a, double b) {
        double gap = floorMod(b - a);
        return gap > length / 2.0 ? gap - length : gap;
    }

    private double floorMod(double s) {
        double rest = s % length;
        return rest < 0 ? rest + length : rest;
    }

    private static double square(double value) {
        return value * value;
    }

    /** Winkel auf -180 bis 180 Grad bringen. */
    static double degrees(double angle) {
        double rest = angle % 360;
        return rest > 180 ? rest - 360 : rest < -180 ? rest + 360 : rest;
    }
}
