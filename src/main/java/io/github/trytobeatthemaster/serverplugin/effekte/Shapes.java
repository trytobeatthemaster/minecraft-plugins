package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Flache Umrisse mit Radius 1 um den Mittelpunkt, für Feuerwerk und Drohnen. */
final class Shapes {

    record Point(double x, double y) {
    }

    static final List<Point> FLAKE = flake();
    static final List<Point> HEART = heart(56);
    static final List<Point> STAR = star(7);
    static final List<Point> RING = ring(48);

    private Shapes() {
    }

    private static List<Point> flake() {
        List<Point> points = new ArrayList<>();
        points.add(new Point(0, 0));
        for (int arm = 0; arm < 6; arm++) {
            double angle = Math.PI / 2 + arm * Math.PI / 3;
            for (int i = 1; i <= 10; i++) {
                points.add(polar(0, 0, angle, i / 10.0));
            }
            for (double start : new double[] {0.4, 0.7}) {
                Point base = polar(0, 0, angle, start);
                for (int side = -1; side <= 1; side += 2) {
                    points.add(polar(base.x, base.y, angle + side * Math.PI / 4, 0.14));
                    points.add(polar(base.x, base.y, angle + side * Math.PI / 4, 0.28));
                }
            }
        }
        return Collections.unmodifiableList(points);
    }

    private static List<Point> heart(int count) {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double t = i * 2 * Math.PI / count;
            points.add(new Point(Math.pow(Math.sin(t), 3) * 16 / 17,
                (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 17));
        }
        return Collections.unmodifiableList(points);
    }

    private static List<Point> star(int perEdge) {
        List<Point> points = new ArrayList<>();
        for (int corner = 0; corner < 10; corner++) {
            Point from = starCorner(corner);
            Point to = starCorner(corner + 1);
            for (int i = 0; i < perEdge; i++) {
                double t = (double) i / perEdge;
                points.add(new Point(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t));
            }
        }
        return Collections.unmodifiableList(points);
    }

    private static Point starCorner(int corner) {
        return polar(0, 0, Math.PI / 2 + corner * Math.PI / 5, corner % 2 == 0 ? 1 : 0.42);
    }

    private static List<Point> ring(int count) {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            points.add(polar(0, 0, i * 2 * Math.PI / count, 1));
        }
        return Collections.unmodifiableList(points);
    }

    private static Point polar(double x, double y, double angle, double radius) {
        return new Point(x + Math.cos(angle) * radius, y + Math.sin(angle) * radius);
    }
}
