package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.List;

/** Laubbäume der gemäßigten Wälder: Eichen, Birken, Kirschen und Pappeln. */
final class LeafTrees {

    private static final Vec SINGLE = new Vec(0.5, 0, 0.5);
    private static final Vec SQUARE = new Vec(1, 0, 1);

    private LeafTrees() {
    }

    /**
     * Äste rundum an einem Stamm, jeder mit eigener Laubmasse.
     *
     * @param from   ab welchem Anteil der Stammhöhe Äste wachsen
     * @param pitch  Winkel des untersten Asts, nach oben werden sie steiler
     * @param length Länge des untersten Asts, nach oben werden sie kürzer
     * @param tuft   halbe Breite einer Laubmasse
     */
    private record Crown(double from, int branches, double pitch, double length, double thick, double tuft, double height,
                         double density, double lift) {
    }

    private static void crown(Sketch s, List<Vec> trunk, Crown crown) {
        double yaw = s.between(0, 360);
        for (int i = 0; i < crown.branches; i++) {
            double up = crown.branches == 1 ? 1 : (double) i / (crown.branches - 1);
            Vec base = trunk.get((int) ((trunk.size() - 1) * (crown.from + (1 - crown.from) * up * 0.94)));
            double length = crown.length * (1 - 0.45 * up) * s.between(0.72, 1.18);
            List<Vec> branch = s.limb(base, yaw, crown.pitch + 26 * up + s.between(-9, 9), length, crown.thick, 0.5, crown.lift, 7);
            double size = s.between(0.8, 1.15) * (1 - 0.15 * up);
            s.tuft(branch.getLast().plus(0, 0.6, 0), crown.tuft * size, crown.height * size, crown.density);
            if (length > crown.tuft * 1.6) {
                sideBranch(s, branch, yaw, crown);
            }
            // Goldener Winkel mit Schwankung: rundum, aber nie gleichmäßig
            yaw += 137.5 + s.between(-22, 22);
        }
        Vec top = trunk.getLast();
        s.tuft(top.plus(0, 0.4, 0), crown.tuft * 0.95, crown.height * 1.1, crown.density);
    }

    private static void sideBranch(Sketch s, List<Vec> branch, double yaw, Crown crown) {
        int side = s.chance(0.5) ? 1 : -1;
        for (double at = 0.45; at < 0.8; at += 0.3) {
            List<Vec> twig = s.limb(branch.get((int) (branch.size() * at)), yaw + side * s.between(35, 65), crown.pitch + s.between(0, 20),
                crown.length * s.between(0.28, 0.42), 0.5, 0.5, crown.lift, 8);
            s.tuft(twig.getLast().plus(0, 0.5, 0), crown.tuft * s.between(0.62, 0.85), crown.height * 0.8, crown.density);
            side = -side;
        }
    }

    // ----------------------------------------------------------------- Eichen

    static void crookedOak(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(4.5, 7), 0.5, 0.5, s.between(0, 360), s.between(1.4, 3), 0.7);
        s.roots(SINGLE, 0.7, s.count(1, 3), 1, 1);
        crown(s, trunk, new Crown(0.55, s.count(3, 4), 18, 3, 0.5, 2.3, 1.7, 0.92, 4));
    }

    static void fieldOak(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(7, 10), 0.6, 0.5, s.between(0, 360), s.between(0.3, 1.4), 0.5);
        s.roots(SINGLE, 0.7, s.count(3, 4), 1.6, 1.8);
        crown(s, trunk, new Crown(0.42, s.count(5, 7), 14, 4.6, 0.5, 2.7, 1.8, 0.92, 4));
    }

    static void forkedOak(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(5, 7), 0.75, 0.6, s.between(0, 360), 0.6, 0.3);
        s.roots(SINGLE, 0.8, 4, 2, 2.4);
        double yaw = s.between(0, 360);
        for (int side = 0; side < 2; side++) {
            List<Vec> arm = s.limb(trunk.getLast(), yaw + 180 * side + s.between(-25, 25), s.between(46, 60), s.between(7, 10.5), 0.6, 0.5, 3, 6);
            crown(s, arm, new Crown(0.45, s.count(3, 5), 10, 4.3, 0.5, 2.7, 1.8, 0.9, 4));
        }
    }

    static void oldOak(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(18, 23), 1.7, 0.8, s.between(0, 360), s.between(0.5, 2.5), 0.7);
        s.roots(SQUARE, 1.7, s.count(5, 7), 3.6, 4);
        crown(s, trunk, new Crown(0.42, s.count(8, 10), 14, 9.5, 0.95, 3.6, 2.3, 0.9, 3.4));
        deadBranch(s, trunk, 0.27, 4);
        s.mossOnRoots(0.35, 4);
    }

    /** Abgestorbener Ast ohne Laub unter der Krone. */
    private static void deadBranch(Sketch s, List<Vec> trunk, double at, double length) {
        List<Vec> stub = s.limb(trunk.get((int) (trunk.size() * at)), s.between(0, 360), s.between(5, 30), length, 0.5, 0.5, 3, 9);
        s.bark(stub.getLast().pos());
    }

    // ---------------------------------------------------- Schwarz- und Blasseichen

    static void gnarledDarkOak(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(7, 10), 1.35, 1.1, s.between(0, 360), s.between(0.8, 2), 0.6);
        s.roots(SQUARE, 1.3, s.count(4, 6), 2.4, 2.8);
        crown(s, trunk, new Crown(0.5, s.count(6, 8), 8, 6, 0.7, 3.2, 1.8, 0.95, 3));
    }

    static void twinDarkOak(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(4, 5.5), 1.5, 1.3, s.between(0, 360), 0.3, 0.2);
        s.roots(SQUARE, 1.5, 6, 2.8, 3);
        double yaw = s.between(0, 360);
        for (int side = 0; side < 2; side++) {
            List<Vec> arm = s.limb(trunk.getLast(), yaw + 180 * side + s.between(-20, 20), s.between(52, 66), s.between(8, 12), 1.1, 0.7, 2.5, 5);
            crown(s, arm, new Crown(0.45, s.count(5, 6), 4, 5.5, 0.6, 3.2, 1.8, 0.94, 3));
        }
    }

    static void giantDarkOak(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(22, 27), 2.1, 1, s.between(0, 360), s.between(1, 3), 0.9);
        s.roots(SQUARE, 2.2, s.count(6, 8), 4.6, 5.5);
        crown(s, trunk, new Crown(0.42, s.count(10, 13), 2, 10, 1, 3.8, 2.1, 0.94, 3));
        deadBranch(s, trunk, 0.3, 5);
        deadBranch(s, trunk, 0.22, 3);
        s.mossOnRoots(0.42, 5);
    }

    static void leaningPaleOak(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(9, 12), 1.35, 0.9, s.between(0, 360), s.between(2.5, 4), 0.5);
        s.roots(SQUARE, 1.3, s.count(4, 5), 2.6, 3);
        crown(s, trunk, new Crown(0.55, s.count(5, 7), 10, 5.5, 0.6, 3, 1.7, 0.88, 3));
        s.moss(0.1, 3);
    }

    static void mossyPaleOak(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(12, 15), 1.4, 0.9, s.between(0, 360), 1, 0.7);
        s.roots(SQUARE, 1.4, s.count(5, 6), 3, 3.5);
        crown(s, trunk, new Crown(0.45, s.count(7, 9), 4, 6.5, 0.7, 3.2, 1.7, 0.9, 2));
        s.moss(0.36, 6);
    }

    static void giantPaleOak(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(25, 30), 2, 0.9, s.between(0, 360), s.between(1, 3), 0.9);
        s.roots(SQUARE, 2.1, s.count(6, 8), 4.5, 5.5);
        crown(s, trunk, new Crown(0.5, s.count(9, 11), 4, 9, 0.9, 3.6, 2, 0.9, 2.5));
        deadBranch(s, trunk, 0.38, 5);
        deadBranch(s, trunk, 0.28, 4);
        s.moss(0.22, 6);
    }

    // ----------------------------------------------------------------- Birken

    static void weepingBirch(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(9, 13), 0.5, 0.5, s.between(0, 360), s.between(0.4, 1.8), 0.5);
        crown(s, trunk, new Crown(0.45, s.count(6, 8), 38, 3.6, 0.5, 1.8, 1.5, 0.85, -9));
        s.droop(0.4, 4);
    }

    static void frostedBirch(Sketch s) {
        // Zwei Stämme aus einer Wurzel
        double yaw = s.between(0, 360);
        for (int side = 0; side < 2; side++) {
            List<Vec> trunk = s.trunk(SINGLE, s.between(9, 13) - 2.5 * side, 0.5, 0.5, yaw + 180 * side, s.between(1.8, 3), 0.4);
            crown(s, trunk, new Crown(0.45, s.count(4, 6), 34, 3.2, 0.5, 1.9, 1.5, 0.82, -4));
        }
        s.roots(SINGLE, 0.7, 2, 1, 1);
        s.moss(0.13, 2);
        s.snow(0.62);
    }

    static void tallBirch(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(24, 29), 1.15, 0.5, s.between(0, 360), s.between(1, 3), 0.8);
        s.roots(SQUARE, 1.2, 4, 1.8, 2.4);
        crown(s, trunk, new Crown(0.42, s.count(12, 15), 32, 6.4, 0.5, 2.4, 1.8, 0.85, -5));
        s.droop(0.22, 4);
        deadBranch(s, trunk, 0.34, 2.5);
    }

    // ---------------------------------------------------------------- Kirschen

    static void umbrellaCherry(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(4, 5.5), 0.6, 0.5, s.between(0, 360), s.between(0.6, 1.8), 0.4);
        s.roots(SINGLE, 0.7, s.count(2, 3), 1, 1.4);
        crown(s, trunk, new Crown(0.6, s.count(4, 5), 28, 5, 0.5, 3, 1.5, 0.95, -2));
    }

    static void weepingCherry(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(7, 9), 0.7, 0.5, s.between(0, 360), s.between(0.6, 1.6), 0.5);
        s.roots(SINGLE, 0.8, s.count(3, 4), 1.6, 1.8);
        crown(s, trunk, new Crown(0.6, s.count(6, 7), 42, 5, 0.5, 2.2, 1.4, 0.92, -13));
        s.droop(0.55, 5);
    }

    static void oldCherry(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(7, 9), 1.5, 1.2, s.between(0, 360), 1, 0.4);
        s.roots(SQUARE, 1.5, s.count(5, 6), 3, 3);
        double yaw = s.between(0, 360);
        int arms = 3;
        for (int i = 0; i < arms; i++) {
            List<Vec> arm = s.limb(trunk.getLast(), yaw + 360.0 * i / arms + s.between(-20, 20), s.between(34, 56), s.between(8, 13), 1, 0.5, 1, 6);
            crown(s, arm, new Crown(0.4, s.count(4, 6), 12, 5.5, 0.5, 3.2, 1.7, 0.93, -2));
        }
        s.droop(0.16, 3);
    }

    // ---------------------------------------------------------------- Pappeln

    /** Schmale Säule: viele kurze Äste, die fast senkrecht am Stamm hochlaufen. */
    private static void column(Sketch s, List<Vec> trunk, double from, double width) {
        double yaw = s.between(0, 360);
        for (int i = (int) (trunk.size() * from); i < trunk.size(); i += 2) {
            double part = (i / (double) trunk.size() - from) / (1 - from);
            double size = width * StrictMath.pow(StrictMath.sin(StrictMath.toRadians(180 * StrictMath.pow(0.12 + 0.8 * part, 0.75))), 0.6);
            List<Vec> twig = s.limb(trunk.get(i), yaw, 50, size * s.between(0.75, 1.3), 0.5, 0.5, 6, 6);
            s.cover(twig);
            s.tuft(twig.getLast().plus(0, 0.4, 0), Math.max(1.5, size * 0.85), 2.3, 0.92);
            yaw += 137.5 + s.between(-25, 25);
        }
        s.tuft(trunk.getLast().plus(0, 1, 0), 1.4, 2.4, 0.95);
    }

    static void columnPoplar(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(12, 17), 0.5, 0.5, s.between(0, 360), s.between(0, 1), 0.3);
        s.roots(SINGLE, 0.7, 2, 1, 1);
        column(s, trunk, 0.16, 1.8);
    }

    static void aspen(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(12, 16), 0.5, 0.5, s.between(0, 360), s.between(1, 2.4), 0.6);
        s.roots(SINGLE, 0.7, s.count(2, 3), 1, 1.3);
        crown(s, trunk, new Crown(0.5, s.count(6, 8), 30, 3.8, 0.5, 2.1, 1.7, 0.75, 2));
    }

    static void giantPoplar(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(27, 33), 1.3, 0.6, s.between(0, 360), s.between(0.5, 2), 0.7);
        s.roots(SQUARE, 1.3, s.count(5, 6), 2.6, 3.4);
        double yaw = s.between(0, 360);
        for (double at = 0.24; at < 0.7; at += s.between(0.1, 0.16)) {
            List<Vec> arm = s.limb(trunk.get((int) (trunk.size() * at)), yaw, 48, s.between(6, 9.5), 0.6, 0.5, 5, 5);
            column(s, arm, 0.3, 2.2);
            yaw += 137.5 + s.between(-25, 25);
        }
        column(s, trunk, 0.4, 3.4);
    }
}
