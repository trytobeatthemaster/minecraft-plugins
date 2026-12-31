package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;

/** Punkt oder Richtung beim Zeichnen eines Baums. Rechnet überall gleich, damit Chunks zueinander passen. */
record Vec(double x, double y, double z) {

    /** Grad, 0 zeigt nach Osten (+x), 90 nach Süden (+z). pitch: 90 heißt senkrecht nach oben. */
    static Vec direction(double yaw, double pitch) {
        double flat = StrictMath.cos(StrictMath.toRadians(pitch));
        return new Vec(StrictMath.cos(StrictMath.toRadians(yaw)) * flat, StrictMath.sin(StrictMath.toRadians(pitch)),
            StrictMath.sin(StrictMath.toRadians(yaw)) * flat);
    }

    Vec plus(double dx, double dy, double dz) {
        return new Vec(x + dx, y + dy, z + dz);
    }

    Vec plus(Vec other, double times) {
        return new Vec(x + other.x * times, y + other.y * times, z + other.z * times);
    }

    double flatDistance(Vec other) {
        return StrictMath.hypot(x - other.x, z - other.z);
    }

    Pos pos() {
        return new Pos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }
}
