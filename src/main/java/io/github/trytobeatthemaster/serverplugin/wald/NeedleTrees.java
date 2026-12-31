package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.List;

/** Fichten: Äste in Quirlen, die unten lang und oben kurz sind, dazwischen Luft. */
final class NeedleTrees {

    private static final Vec SINGLE = new Vec(0.5, 0, 0.5);
    private static final Vec SQUARE = new Vec(1, 0, 1);
    /** Hängt mit vollem Alter nicht weiter nach unten. */
    static final String LIGHT = "cave_vines[age=25,berries=true]";
    static final String CONE = "spruce_button[face=ceiling]";

    private NeedleTrees() {
    }

    /**
     * @param from  Höhe des untersten Quirls
     * @param width halbe Breite der Krone ganz unten
     * @param gap   Abstand der Quirle
     */
    private static void whorls(Sketch s, List<Vec> trunk, double from, double width, double gap, int branches) {
        double height = trunk.getLast().y();
        double yaw = s.between(0, 360);
        // Auf der Wetterseite bleiben die Äste kürzer
        double weather = s.between(0, 360);
        double harsh = s.between(0.12, 0.3);
        for (double y = from; y < height - 1; y += gap * s.between(0.75, 1.25) * (1 - 0.4 * part(y, from, height))) {
            double part = part(y, from, height);
            // Unten etwas kürzer, dort nimmt der Schatten den Ästen das Licht
            double reach = width * StrictMath.pow(1 - part, 0.85) * Math.min(1, 0.72 + part * 2.2);
            Vec stem = trunk.get(Math.min(trunk.size() - 1, (int) (y * 2)));
            int count = Math.max(3, (int) Math.round(branches * (0.55 + 0.45 * (1 - part))));
            for (int i = 0; i < count; i++) {
                if (part < 0.8 && s.chance(0.1)) {
                    continue;
                }
                double side = yaw + 360.0 * i / count + s.between(-14, 14);
                double grown = 1 - harsh * (1 + StrictMath.cos(StrictMath.toRadians(side - weather)));
                bough(s, stem.plus(0, s.between(-0.6, 0.6), 0), side, Math.max(1.4, reach * grown * s.between(0.75, 1.3)));
            }
            yaw += 180.0 / count + s.between(-15, 15);
        }
        // Spitze: ringsum Nadeln am dünnen Stamm
        for (Vec at : trunk) {
            if (part(at.y(), from, height) > 0.72) {
                s.leaf(at.plus(Vec.direction(s.count(0, 3) * 90, 0), 1).pos());
            }
        }
        Vec tip = trunk.getLast();
        for (int y = 0; y < 3; y++) {
            s.leaf(tip.plus(0, y, 0).pos());
        }
        for (int side = 0; side < 4; side++) {
            s.leaf(tip.plus(Vec.direction(side * 90, 0), 1).pos());
        }
    }

    private static double part(double y, double from, double height) {
        return (y - from) / (height - from);
    }

    /** Ein Ast mit Nadeln: flacher Fächer, am Ende schmal, der Rücken etwas dicker. */
    private static void bough(Sketch s, Vec from, double yaw, double reach) {
        List<Vec> path = s.course(from, yaw, s.between(2, 12), Math.max(1, reach), -5 - 12 / (reach + 1), 2);
        // Das Ende besteht nur aus Nadeln
        s.timber(path.subList(0, Math.max(1, path.size() - 3)), 0.5, 0.5);
        for (int i = 0; i < path.size(); i++) {
            double out = i / (double) path.size();
            Vec at = path.get(i);
            double half = Math.min(2.3, reach * 0.36) * (0.5 + 1.1 * out) * (out > 0.8 ? 0.6 : 1);
            for (double side = -half; side <= half; side += 0.5) {
                Vec needle = at.plus(Vec.direction(yaw + 90, 0), side).plus(0, -Math.abs(side) * 0.22, 0);
                if (s.chance(0.9 - 0.25 * Math.abs(side) / (half + 0.1))) {
                    s.leaf(needle.pos());
                }
            }
            if (out < 0.75 && s.chance(0.82)) {
                s.leaf(at.plus(0, 1, 0).pos());
            }
        }
    }

    private static void stubs(Sketch s, List<Vec> trunk, double upTo, int count, double length) {
        for (int i = 0; i < count; i++) {
            Vec from = trunk.get((int) (2 * s.between(upTo * 0.35, upTo)));
            List<Vec> stub = s.limb(from, s.between(0, 360), s.between(-12, 8), length * s.between(0.6, 1.1), 0.5, 0.5, 0, 4);
            s.bark(stub.getLast().pos());
        }
    }

    static void slimSpruce(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(9, 15), 0.5, 0.5, s.between(0, 360), s.between(0, 0.9), 0.25);
        whorls(s, trunk, s.between(1.6, 3), s.between(2.4, 3.1), 1.7, 5);
    }

    static void snowySpruce(Sketch s) {
        snowy(s, s.between(14, 19));
        s.hangFromBranches(CONE, s.count(5, 9), 4, 3);
        s.snow(0.58);
    }

    static void glowingSpruce(Sketch s) {
        snowy(s, s.between(15, 19));
        s.hangFromBranches(LIGHT, s.count(5, 7), 4, 3);
        s.hangFromBranches(CONE, s.count(3, 5), 4, 3);
        s.snow(0.5);
    }

    private static void snowy(Sketch s, double height) {
        List<Vec> trunk = s.trunk(SINGLE, height, 0.6, 0.5, s.between(0, 360), s.between(0, 1.2), 0.3);
        s.roots(SINGLE, 0.7, 3, 1, 1.3);
        whorls(s, trunk, s.between(2, 3), s.between(4.8, 5.8), 2.7, 7);
    }

    static void tallSpruce(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(27, 35), 1.25, 0.5, s.between(0, 360), s.between(0, 2), 0.4);
        s.roots(SQUARE, 1.25, s.count(4, 6), 2.4, 3);
        double from = s.between(6, 10);
        whorls(s, trunk, from, s.between(6.4, 7.8), 3.5, 7);
        stubs(s, trunk, from, s.count(3, 5), 3);
        s.mossOnRoots(0.3, 3);
    }

    static void ancientSpruce(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(37, 43), 2.3, 0.6, s.between(0, 360), s.between(0.5, 2.5), 0.5);
        s.roots(SQUARE, 2.3, s.count(6, 8), 4.4, 5.5);
        double from = s.between(10, 14);
        whorls(s, trunk, from, s.between(9, 11), 4.2, 8);
        stubs(s, trunk, from, s.count(5, 8), 4.5);
        s.mossOnRoots(0.38, 5);
    }
}
