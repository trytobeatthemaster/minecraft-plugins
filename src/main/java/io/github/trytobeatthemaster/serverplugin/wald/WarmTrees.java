package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.List;

/** Bäume warmer Gegenden: Dschungel, Savanne und Mangrovensumpf. */
final class WarmTrees {

    private static final Vec SINGLE = new Vec(0.5, 0, 0.5);
    private static final Vec SQUARE = new Vec(1, 0, 1);
    private static final String STILT = "mangrove_roots";

    private WarmTrees() {
    }

    /** Flacher Schirm auf Speichen, oben mit einer kleineren zweiten Lage. */
    private static void umbrella(Sketch s, Vec center, double width) {
        s.tuft(center.plus(0, 0.5, 0), width, 1.15, 0.97);
        s.tuft(center.plus(s.between(-1, 1), 1.4, s.between(-1, 1)), width * 0.55, 0.9, 0.95);
    }

    // --------------------------------------------------------------- Dschungel

    static void vineTree(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(9, 13), 0.6, 0.5, s.between(0, 360), s.between(0.8, 2.6), 0.7);
        s.roots(SINGLE, 0.7, s.count(3, 4), 1.8, 2.6);
        double yaw = s.between(0, 360);
        for (int i = s.count(4, 5); i > 0; i--) {
            List<Vec> branch = s.limb(trunk.get((int) (trunk.size() * s.between(0.62, 0.95))), yaw, s.between(20, 45), s.between(2.5, 4.5), 0.5, 0.5, 0, 8);
            s.tuft(branch.getLast().plus(0, 0.6, 0), s.between(2, 2.8), 1.6, 0.9);
            yaw += 137.5;
        }
        s.tuft(trunk.getLast().plus(0, 0.6, 0), 2.8, 1.8, 0.92);
        s.vines(0.16, 6);
    }

    static void tieredTree(Sketch s) {
        double height = s.between(16, 21);
        List<Vec> trunk = s.trunk(SINGLE, height, 0.75, 0.5, s.between(0, 360), s.between(0.5, 2), 0.6);
        s.roots(SINGLE, 0.8, 4, 2.4, 4);
        double yaw = s.between(0, 360);
        for (double at = 0.45; at < 1; at += s.between(0.15, 0.2)) {
            for (int i = s.count(2, 3); i > 0; i--) {
                List<Vec> branch = s.limb(trunk.get((int) (trunk.size() * at)), yaw, s.between(8, 24), s.between(3.5, 5.5) * (1.25 - 0.5 * at), 0.5, 0.5, 0, 6);
                umbrella(s, branch.getLast(), s.between(2.3, 3.2));
                yaw += 130 + s.between(-20, 20);
            }
        }
        umbrella(s, trunk.getLast(), 3.4);
        s.vines(0.07, 5);
    }

    static void kapok(Sketch s) {
        double height = s.between(31, 37);
        List<Vec> trunk = s.trunk(SQUARE, height, 1.9, 1.1, s.between(0, 360), s.between(0.5, 3), 0.8);
        // Brettwurzeln, hoch und schmal
        s.roots(SQUARE, 1.9, s.count(5, 6), 5.5, 9);
        double yaw = s.between(0, 360);
        for (int i = s.count(8, 10); i > 0; i--) {
            List<Vec> branch = s.limb(trunk.get((int) (trunk.size() * s.between(0.66, 0.97))), yaw, s.between(14, 42), s.between(8, 13), 0.9, 0.5, -1, 5);
            umbrella(s, branch.getLast(), s.between(3.6, 4.8));
            if (s.chance(0.4)) {
                umbrella(s, branch.get(branch.size() / 2).plus(0, 1.5, 0), s.between(2.4, 3.2));
            }
            yaw += 137.5 + s.between(-20, 20);
        }
        umbrella(s, trunk.getLast().plus(0, 1, 0), 5);
        for (int i = 0; i < 2; i++) {
            List<Vec> low = s.limb(trunk.get((int) (trunk.size() * s.between(0.4, 0.6))), yaw + 170 * i, 25, s.between(4, 6), 0.6, 0.5, 2, 6);
            s.tuft(low.getLast().plus(0, 0.5, 0), 2.6, 1.6, 0.9);
        }
        s.vines(0.06, 9);
    }

    // --------------------------------------------------------------- Akazien

    static void umbrellaAcacia(Sketch s) {
        List<Vec> trunk = s.trunk(SINGLE, s.between(3, 4.5), 0.5, 0.5, s.between(0, 360), s.between(0.4, 1.5), 0.3);
        s.roots(SINGLE, 0.7, s.count(1, 2), 1, 1);
        double yaw = s.between(0, 360);
        int arms = s.count(2, 3);
        for (int i = 0; i < arms; i++) {
            List<Vec> arm = s.limb(trunk.getLast(), yaw + 360.0 * i / arms + s.between(-25, 25), s.between(38, 58), s.between(3.5, 6.5), 0.5, 0.5, 2, 7);
            umbrella(s, arm.getLast(), s.between(3.2, 4.4));
        }
    }

    /** Vom Wind schräg gezogen, alle Schirme auf einer Seite. */
    static void windAcacia(Sketch s) {
        double yaw = s.between(0, 360);
        List<Vec> trunk = s.trunk(SINGLE, s.between(6, 8), 0.6, 0.5, yaw, s.between(2.6, 3.8), 0.4);
        s.roots(SINGLE, 0.7, s.count(2, 3), 1.6, 1.5);
        for (int i = 0; i < 3; i++) {
            List<Vec> arm = s.limb(trunk.get((int) (trunk.size() * (0.5 + 0.24 * i))), yaw + s.between(-48, 48), s.between(16, 40),
                s.between(4, 7), 0.5, 0.5, 2, 6);
            umbrella(s, arm.getLast(), s.between(2.8, 4));
        }
        List<Vec> dead = s.limb(trunk.get(trunk.size() / 2), yaw + 180 + s.between(-30, 30), 45, 2.5, 0.5, 0.5, 4, 8);
        s.bark(dead.getLast().pos());
    }

    static void oldAcacia(Sketch s) {
        List<Vec> trunk = s.trunk(SQUARE, s.between(7, 10), 1.4, 1, s.between(0, 360), s.between(1, 2.5), 0.5);
        s.roots(SQUARE, 1.4, s.count(5, 6), 2.8, 3);
        double yaw = s.between(0, 360);
        int arms = s.count(5, 6);
        for (int i = 0; i < arms; i++) {
            Vec from = trunk.get((int) (trunk.size() * s.between(0.7, 0.98)));
            List<Vec> arm = s.limb(from, yaw + 360.0 * i / arms + s.between(-18, 18), s.between(28, 62), s.between(9, 14), 0.8, 0.5, 0.5, 5);
            umbrella(s, arm.getLast(), s.between(4.2, 5.6));
            Vec fork = arm.get((int) (arm.size() * 0.55));
            List<Vec> side = s.limb(fork, yaw + 360.0 * i / arms + (s.chance(0.5) ? 50 : -50), 38, s.between(3.5, 5.5), 0.5, 0.5, 1, 6);
            umbrella(s, side.getLast(), s.between(2.8, 3.8));
        }
    }

    // -------------------------------------------------------------- Mangroven

    /** Stamm auf Stelzen, start ist die Höhe, in der er beginnt. */
    private static List<Vec> onStilts(Sketch s, Vec foot, double start, double height, double thick, int stilts, double reach) {
        List<Vec> trunk = s.trunk(foot.plus(0, start, 0), height, thick, 0.5, s.between(0, 360), s.between(0.5, 2), 0.5);
        double yaw = s.between(0, 360);
        for (int i = 0; i < stilts; i++) {
            s.stilt(trunk.get(s.count(0, 3)).plus(Vec.direction(yaw, 0), Math.max(0, thick - 0.4)), yaw, reach * s.between(0.55, 1.15), STILT);
            yaw += 360.0 / stilts + s.between(-18, 18);
        }
        for (int y = 0; y < start; y++) {
            s.stilt(foot.plus(0, y, 0).pos(), STILT);
            if (thick > 1) {
                // Bei vier Setzlingen eine Wurzel aus jedem
                s.stilt(foot.plus(-1, y, -1).pos(), STILT);
                s.stilt(foot.plus(0, y, -1).pos(), STILT);
                s.stilt(foot.plus(-1, y, 0).pos(), STILT);
            }
        }
        return trunk;
    }

    private static void mangroveCrown(Sketch s, List<Vec> trunk, int branches, double from, double length, double tuft) {
        double yaw = s.between(0, 360);
        for (int i = 0; i < branches; i++) {
            List<Vec> branch = s.limb(trunk.get((int) (trunk.size() * s.between(from, 0.97))), yaw, s.between(12, 40), length * s.between(0.7, 1.2), 0.5, 0.5, 2, 8);
            s.tuft(branch.getLast().plus(0, 0.5, 0), tuft * s.between(0.8, 1.15), 1.5, 0.92);
            yaw += 137.5 + s.between(-20, 20);
        }
        s.tuft(trunk.getLast().plus(0, 0.5, 0), tuft, 1.7, 0.92);
        s.vines(0.05, 4);
    }

    static void stiltMangrove(Sketch s) {
        List<Vec> trunk = onStilts(s, SINGLE, s.count(2, 3), s.between(5, 7), 0.5, s.count(5, 6), 2.6);
        mangroveCrown(s, trunk, s.count(3, 4), 0.55, 3, 2.4);
    }

    static void wideMangrove(Sketch s) {
        List<Vec> trunk = onStilts(s, SINGLE, 3, s.between(5, 7), 0.6, 8, 4);
        mangroveCrown(s, trunk, s.count(6, 8), 0.3, 6, 2.9);
    }

    static void tallMangrove(Sketch s) {
        List<Vec> trunk = onStilts(s, SQUARE, 5, s.between(17, 21), 1.2, 11, 5.5);
        mangroveCrown(s, trunk, s.count(10, 12), 0.45, 7, 3.2);
    }
}
