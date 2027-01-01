package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Part;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.ArrayList;
import java.util.List;

/** Die Formen zu {@link Landmark}. */
final class LandmarkTrees {

    private static final String BARK = "spruce_wood";
    private static final String STRIPPED = "stripped_spruce_wood";

    private LandmarkTrees() {
    }

    // -------------------------------------------------------- Gefallene Fichte

    private static final double FALLEN = -45;
    private static final double FALLEN_HALF = 23;
    private static final double PLATE = 8.5;

    static void fallenSpruce(Sketch s) {
        Vec along = Vec.direction(FALLEN, 0);
        Vec across = Vec.direction(FALLEN + 90, 0);
        Vec foot = new Vec(0.5, 0, 0.5).plus(along, -FALLEN_HALF + 4);
        pit(s, foot.plus(along, -4.5));
        // Der Stamm liegt auf, deshalb sinkt seine Mitte, wo er dünner wird
        double length = 2 * FALLEN_HALF - 1;
        for (double done = 0; done < length; done += 0.4) {
            double thick = 2.1 - 1.5 * StrictMath.pow(done / length, 1.3);
            Vec middle = foot.plus(along, done).plus(0, Math.max(0.5, thick - 0.1), 0);
            s.timber(List.of(middle.plus(along, -0.4), middle, middle.plus(along, 0.4)), thick, thick);
        }
        for (double at = 9; at < length - 3; at += s.between(1.6, 2.6)) {
            fallenBranch(s, foot.plus(along, at).plus(0, 1.6 - at / length, 0), at / length);
        }
        s.tuft(foot.plus(along, length).plus(0, 1, 0), 1.8, 1.4, 0.8);
        rootPlate(s, foot, along, across);
        s.snow(0.38);
    }

    /** Äste nur seitlich, damit der Rücken des Stamms als Steg frei bleibt. */
    private static void fallenBranch(Sketch s, Vec from, double part) {
        double side = s.chance(0.5) ? 1 : -1;
        double yaw = FALLEN + side * s.between(48, 82);
        boolean bare = part < 0.5 || s.chance(0.35);
        double length = bare ? s.between(2.5, 5) : s.between(4, 7.5) * (1.15 - 0.6 * part);
        List<Vec> branch = s.limb(from, yaw, s.between(2, 24), length, 0.5, 0.5, -4, 6);
        if (!bare) {
            s.tuft(branch.getLast(), 2, 1.1, 0.72);
            s.tuft(branch.get(branch.size() * 2 / 3), 1.7, 1, 0.7);
        }
    }

    private static void pit(Sketch s, Vec middle) {
        double width = 6.2;
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                Pos pos = middle.plus(x, 0, z).pos();
                double out = StrictMath.hypot(x, z) / (width * (0.8 + 0.4 * s.bump(pos)));
                if (out < 1) {
                    int depth = (int) Math.round(3.6 * (1 - out * out));
                    for (int y = 1; y >= -depth; y--) {
                        s.hollow(pos.plus(0, y, 0));
                    }
                    s.soil(pos.plus(0, -depth - 1, 0), s.chance(0.55) ? "coarse_dirt" : s.chance(0.5) ? "rooted_dirt" : "dirt");
                }
            }
        }
    }

    /** Hochgerissene Wurzeln mit Erde dazwischen. Seitlich vom Stamm ist ein Durchschlupf mit Stufen in die Mulde. */
    private static void rootPlate(Sketch s, Vec foot, Vec along, Vec across) {
        Vec heart = foot.plus(along, -0.6).plus(0, 2.4, 0);
        for (double side = -PLATE; side <= PLATE; side += 0.45) {
            for (double up = -4; up <= PLATE; up += 0.5) {
                Vec at = heart.plus(across, side).plus(0, up, 0);
                double out = StrictMath.hypot(side, up) / PLATE;
                // Nach oben wird die Scheibe schüsselförmig und dünner
                Vec bent = at.plus(along, -1.6 * out * out);
                if (out < 0.5 + 0.42 * s.bump(at.pos()) && !isGap(side, at.y())) {
                    for (double deep = 0; deep < 2.2 - 1.6 * out; deep += 0.5) {
                        s.soil(bent.plus(along, -deep).pos(), s.chance(0.5) ? "coarse_dirt" : s.chance(0.6) ? "rooted_dirt" : "dirt");
                    }
                }
            }
        }
        int roots = 19;
        for (int i = 0; i < roots; i++) {
            double turn = -28 + 236.0 * i / (roots - 1) + s.between(-6, 6);
            double length = PLATE * s.between(0.85, 1.35);
            double bend = s.between(-9, 9);
            Vec at = heart.plus(along, -0.8);
            List<Vec> path = new ArrayList<>();
            for (double done = 0; done < length; done += 0.5) {
                path.add(at);
                double out = done / length;
                turn += bend * out;
                at = at.plus(across, 0.5 * StrictMath.cos(StrictMath.toRadians(turn)))
                    .plus(0, 0.5 * StrictMath.sin(StrictMath.toRadians(turn)), 0).plus(along, -0.42 * out);
                if (isGap(at.flatDistance(heart) * Math.signum(StrictMath.cos(StrictMath.toRadians(turn))), at.y())) {
                    break;
                }
            }
            s.timber(path, 0.9, 0.5);
        }
        for (int step = 0; step < 7; step++) {
            for (double wide = 2.4; wide <= 3.6; wide += 0.6) {
                Pos pos = heart.plus(along, -0.4 - step * 0.95).plus(across, wide).plus(0, 0.2 - step * 0.85, 0).pos();
                s.timber(pos, Part.BARK, BARK);
                s.hollow(pos.plus(0, 1, 0));
                s.hollow(pos.plus(0, 2, 0));
                s.hollow(pos.plus(0, 3, 0));
            }
        }
    }

    private static boolean isGap(double side, double y) {
        return side > 1.6 && side < 4.4 && y > 1.8 && y < 6.2;
    }

    // ------------------------------------------------------- Ertrunkene Bäume

    static void drownedTrunk(Sketch s) {
        double height = s.chance(0.3) ? s.between(3, 7) : s.between(8, 20);
        boolean thick = height > 9 && s.chance(0.5);
        Vec foot = thick ? new Vec(1, -2, 1) : new Vec(0.5, -2, 0.5);
        List<Vec> trunk = s.trunk(foot, height + 2, thick ? 1.2 : 0.55, 0.5, s.between(0, 360), s.between(0, height / 9), 0.3);
        s.roots(foot.plus(0, 2, 0), thick ? 1.2 : 0.7, s.count(2, 4), 1.4, 1.6);
        if (height > 10 && s.chance(0.6)) {
            s.limb(trunk.get((int) (trunk.size() * s.between(0.55, 0.85))), s.between(0, 360), s.between(5, 40), s.between(1.5, 3), 0.5, 0.5, 6, 6);
        }
        weather(s, height);
    }

    /** Ein krummer Stamm, der sich weit oben in zwei ungleiche Arme teilt. Darunter hängen nur noch abgebrochene Äste. */
    static void drownedFork(Sketch s) {
        Vec foot = new Vec(1, -2, 1);
        List<Vec> trunk = s.trunk(foot, 17, 2.2, 1.35, 125, 4.2, 1.5);
        s.roots(foot.plus(0, 2, 0), 2.1, 7, 4.6, 4.5);
        Vec split = trunk.getLast();
        List<Vec> high = s.limb(split, 8, 34, 20.5, 1.2, 0.5, 2.9, 3);
        List<Vec> low = s.limb(split.plus(0, -1, 0), 196, 26, 13.5, 1.1, 0.5, 4.4, 3);
        s.limb(high.get(high.size() * 3 / 5), 70, 30, 4.5, 0.5, 0.5, 5, 6);
        s.limb(low.get(low.size() / 2), 160, 20, 3.5, 0.5, 0.5, 6, 6);
        int side = 1;
        for (double at = 0.34; at < 0.95; at += s.between(0.13, 0.2)) {
            // Erst hinaus, dann hängt der morsche Rest herab
            s.limb(trunk.get((int) (trunk.size() * at)), 100 + side * s.between(60, 120), s.between(10, 35), s.between(3, 6.5), 0.6, 0.5,
                s.between(-9, -2), 5);
            side = -side;
        }
        weather(s, 31);
    }

    /** Kahles Holz: überall Rinde, oben blättert sie ab, und die Bruchkante ist ungleich hoch. */
    private static void weather(Sketch s, double height) {
        for (Pos pos : s.timber()) {
            double worn = Math.max(0, pos.y() / height - 0.45) * 0.9;
            s.timber(pos, pos.y() <= 0 ? Part.ROOT : Part.BARK, s.bump(pos.plus(9, 9, 9)) < worn ? STRIPPED : BARK);
        }
        s.timber().stream().filter(pos -> !s.isTimber(pos.plus(0, 1, 0)) && pos.y() > height - 3 && s.isTimber(pos.plus(0, -1, 0)))
            .forEach(pos -> {
                if (s.chance(0.5)) {
                    s.timber(pos.plus(0, 1, 0), Part.BARK, STRIPPED);
                }
            });
        s.snow(0.3);
    }

    // --------------------------------------------------------------- Windfahne

    static void windVane(Sketch s) {
        Vec foot = new Vec(-13, 0, 0.5);
        // Erst steil, dann vom Wind umgelegt
        List<Vec> rise = s.limb(foot, 8, 80, 7, 1.6, 1.3, -4.5, 1);
        List<Vec> trunk = s.limb(rise.getLast(), 0, 44, 24, 1.3, 0.6, -1.7, 1.6);
        for (int i = 0; i < 6; i++) {
            s.root(foot, 1.5, 180 + s.between(-105, 105), s.between(3, 5.5), s.between(2, 3.6));
        }
        // Der unterste Ast hängt bis auf den Boden
        List<Vec> low = s.limb(rise.get(rise.size() / 2), 22, 14, 14, 0.7, 0.5, -3.4, 2);
        streamer(s, low, 2.3);
        for (int i = 0; i < 13; i++) {
            Vec from = trunk.get((int) (trunk.size() * (0.12 + 0.86 * i / 12)));
            double side = (i % 2 == 0 ? 1 : -1) * s.between(12, 52);
            streamer(s, s.limb(from, side, s.between(0, 26), s.between(6, 10) * (1.1 - 0.35 * i / 12), 0.5, 0.5, -1.5 - Math.abs(side) * 0.02, 3),
                s.between(2, 3));
        }
        streamer(s, trunk, 2.4);
        List<Vec> dead = s.limb(rise.get(rise.size() * 2 / 3), 40, 60, 4, 0.5, 0.5, -8, 4);
        s.bark(dead.getLast().pos());
        s.snow(0.3);
    }

    /** Flaches Büschel nur am Ende eines Asts, in Windrichtung lang gezogen. */
    private static void streamer(Sketch s, List<Vec> branch, double width) {
        Vec tip = branch.getLast();
        for (int i = 0; i < 4; i++) {
            Vec at = i < 2 ? branch.get(Math.max(0, branch.size() - 6 + 3 * i)) : tip.plus((i - 1) * 1.5, 0, 0);
            s.tuft(at.plus(0, 0.4, 0), width * (1 - 0.17 * Math.abs(i - 1)), 1, 0.86);
        }
    }

    // ----------------------------------------------------------------- Kiefern

    static void tallPine(Sketch s) {
        List<Vec> trunk = s.trunk(new Vec(1, 0, 1), s.between(29, 38), 1.25, 0.55, s.between(0, 360), s.between(0.5, 3), 0.8);
        s.roots(new Vec(1, 0, 1), 1.25, s.count(4, 5), 2, 2.4);
        for (int i = s.count(4, 7); i > 0; i--) {
            // Was im Schatten stand, ist abgestorben und abgebrochen
            List<Vec> stub = s.limb(trunk.get((int) (trunk.size() * s.between(0.24, 0.6))), s.between(0, 360), s.between(-6, 18), s.between(1.4, 3),
                0.5, 0.5, 0, 5);
            s.bark(stub.getLast().pos());
        }
        plates(s, trunk, 0.63, s.count(8, 11), 6.6, 2.7);
        s.mossOnRoots(0.24, 3);
    }

    static void pine(Sketch s) {
        List<Vec> trunk = s.trunk(new Vec(0.5, 0, 0.5), s.between(13, 20), 0.6, 0.5, s.between(0, 360), s.between(0.4, 2.4), 0.6);
        s.roots(new Vec(0.5, 0, 0.5), 0.7, s.count(1, 3), 1, 1.2);
        List<Vec> stub = s.limb(trunk.get(trunk.size() * 2 / 5), s.between(0, 360), 8, 1.6, 0.5, 0.5, 0, 4);
        s.bark(stub.getLast().pos());
        plates(s, trunk, 0.58, s.count(5, 7), 3.6, 2);
    }

    /** Krone aus flachen Büscheln in mehreren Höhen, dazwischen sieht man den Himmel. */
    private static void plates(Sketch s, List<Vec> trunk, double from, int branches, double length, double width) {
        double yaw = s.between(0, 360);
        for (int i = 0; i < branches; i++) {
            double up = (double) i / branches;
            Vec base = trunk.get((int) ((trunk.size() - 1) * (from + (0.97 - from) * up)));
            // In der Mitte am breitesten
            double far = length * (0.62 + 0.55 * StrictMath.sin(StrictMath.toRadians(180 * (0.15 + 0.7 * up)))) * s.between(0.7, 1.15);
            List<Vec> branch = s.limb(base, yaw, s.between(8, 26), far, 0.5, 0.5, 2, 6);
            s.tuft(branch.getLast().plus(0, 0.4, 0), width * s.between(0.8, 1.15), 1.1, 0.88);
            if (far > width * 2) {
                s.tuft(branch.get(branch.size() * 3 / 5).plus(0, 0.6, 0), width * 0.7, 0.9, 0.8);
            }
            yaw += 137.5 + s.between(-24, 24);
        }
        s.tuft(trunk.getLast().plus(0, 0.2, 0), width, 1.5, 0.9);
    }

    static void windPine(Sketch s) {
        Vec foot = new Vec(0.5, 0, 0.5);
        List<Vec> rise = s.limb(foot, s.between(-25, 25), s.between(72, 84), s.between(3, 5), 0.8, 0.6, -4, 2);
        List<Vec> trunk = s.limb(rise.getLast(), s.between(-15, 15), s.between(48, 62), s.between(4, 7), 0.6, 0.5, -2.5, 3);
        s.root(foot, 0.6, 180 + s.between(-30, 30), 2.4, 1.4);
        s.root(foot, 0.6, s.between(60, 120), 1.6, 1);
        for (int i = 0; i < 3; i++) {
            Vec from = i == 0 ? rise.getLast() : trunk.get(trunk.size() * i / 3);
            List<Vec> branch = s.limb(from, (i % 2 == 0 ? 1 : -1) * s.between(18, 48), s.between(2, 16), s.between(2.5, 4.5), 0.5, 0.5, 0, 4);
            streamer(s, branch, s.between(1.4, 1.8));
        }
        streamer(s, trunk, 2);
    }

    // -------------------------------------------------------------- Hohle Eiche

    private static final double ROOM = 4.8;
    private static final double ROOM_HEIGHT = 9;
    private static final double SOUTH = 90;
    private static final double NORTH = 270;

    static void hollowOak(Sketch s) {
        Vec foot = new Vec(0.5, 0, 0.5);
        for (double y = 0; y < 34; y += 1) {
            double thick = 4.2 + 5.2 / (1 + StrictMath.pow(y / 13, 2.4)) - y * 0.05;
            Vec at = foot.plus(StrictMath.sin(y / 11) * 1.4, y, StrictMath.cos(y / 14) - 1);
            s.timber(List.of(at, at.plus(0, 0.4, 0)), thick, thick);
        }
        for (int i = 0; i < 11; i++) {
            double yaw = 360.0 * i / 11 + s.between(-9, 9);
            if (angle(yaw, SOUTH) > 24 && angle(yaw, NORTH) > 17) {
                // Wenige tragen den Stamm, die übrigen kriechen nur
                boolean great = i % 3 == 0 || s.chance(0.2);
                greatRoot(s, foot.plus(Vec.direction(yaw, 0), 6.5), yaw, great ? s.between(17, 25) : s.between(9, 17),
                    great ? s.between(8, 12) : s.between(2.5, 6), true);
            }
        }
        for (int i = 0; i < 8; i++) {
            greatLimb(s, foot.plus(0, s.between(17, 25), 0), 45.0 * i + s.between(-12, 12));
        }
        // Oben breit statt spitz: keiner der Wipfel ragt allein heraus
        for (int i = 0; i < 6; i++) {
            List<Vec> leader = s.limb(foot.plus(0, 30, 0), 60.0 * i + s.between(-14, 14), i % 2 == 0 ? s.between(62, 68) : s.between(42, 52),
                s.between(25, 28), 1.9, 0.7, -1.3, 1.6);
            leafy(s, leader, 60.0 * i, 0.42, 10);
        }
        room(s, foot);
        s.vines(0.012, 7);
        s.mossOnRoots(0.42, 12);
        s.snow(0.2);
    }

    private static double angle(double a, double b) {
        double apart = Math.abs(a - b) % 360;
        return Math.min(apart, 360 - apart);
    }

    /**
     * Wurzel, die am Stamm steil abfällt und dann in Windungen über den Boden kriecht, stellenweise darunter verschwindet
     * und sich weiter draußen teilt.
     */
    private static void greatRoot(Sketch s, Vec from, double yaw, double reach, double height, boolean forks) {
        double swing = s.between(16, 34) * (s.chance(0.5) ? 1 : -1);
        double phase = s.between(0, 6);
        double fork = forks ? reach * s.between(0.4, 0.6) : reach * 2;
        Vec at = from;
        for (double done = 0; done < reach; done += 0.5) {
            double part = done / reach;
            double back = height * StrictMath.exp(-done / (1.6 + height * 0.28)) + 2.1 * (1 - part)
                + (0.4 + 0.9 * part) * StrictMath.sin(done * 0.75 + phase);
            double wide = 0.55 + 1.35 * (1 - part) * (0.75 + 0.5 * s.bump(at.pos()));
            // Nah am Stamm eine Rippe bis zum Boden, weiter draußen ein runder Strang
            for (double y = back > 3.2 ? 0 : Math.max(-2, back - 1.4); y < Math.max(back, -1); y += 1) {
                Vec point = at.plus(0, y, 0);
                s.timber(List.of(point, point.plus(0, 0.4, 0)), Math.max(0.5, wide * (1 - 0.45 * Math.max(0, y) / Math.max(1, back))), 0.5);
            }
            if (done >= fork) {
                fork = reach * 2;
                double turn = Math.signum(swing) * s.between(32, 55);
                greatRoot(s, at, yaw - turn, (reach - done) * s.between(0.7, 1.1), Math.max(0, back - 2), false);
            }
            double heading = yaw + swing * StrictMath.sin(done * 0.34 + phase) * Math.min(1, done / 4);
            at = at.plus(Vec.direction(heading, 0), 0.5);
        }
    }

    private static void greatLimb(Sketch s, Vec from, double yaw) {
        List<Vec> limb = s.limb(from, yaw, s.between(8, 24), s.between(44, 49), 2.4, 0.8, s.between(-0.3, 0.5), 2.4);
        leafy(s, limb, yaw, 0.3, 11);
    }

    private static void leafy(Sketch s, List<Vec> limb, double yaw, double from, double length) {
        int side = 1;
        for (double at = from; at < 0.97; at += s.between(0.13, 0.19)) {
            List<Vec> branch = s.limb(limb.get((int) (limb.size() * at)), yaw + side * s.between(28, 70), s.between(12, 40),
                length * s.between(0.6, 1.1) * (1.15 - 0.4 * at), 0.9, 0.5, 0.5, 5);
            s.tuft(branch.getLast().plus(0, 0.6, 0), s.between(4.6, 6.2), 2.5, 0.92);
            if (s.chance(0.85)) {
                s.tuft(branch.get(branch.size() / 2).plus(0, 1, 0), s.between(3, 4), 1.9, 0.9);
            }
            side = -side;
        }
        s.tuft(limb.getLast().plus(0, 0.6, 0), s.between(5, 6.4), 2.7, 0.92);
    }

    /** Ein Raum für die ganze Gruppe, im Süden ein hoher Eingang, im Norden ein niedriger zum Bach. */
    private static void room(Sketch s, Vec foot) {
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                for (int y = 0; y < ROOM_HEIGHT; y++) {
                    double wide = ROOM * (0.92 + 0.2 * s.bump(new Pos(x, y, z)));
                    if (StrictMath.pow(StrictMath.hypot(x, z) / wide, 2) + StrictMath.pow(y / ROOM_HEIGHT, 2) < 1) {
                        s.hollow(new Pos(x, y, z));
                    }
                }
                if (StrictMath.hypot(x, z) < ROOM) {
                    s.soil(new Pos(x, -1, z), s.chance(0.5) ? "podzol" : s.chance(0.5) ? "rooted_dirt" : "moss_block");
                }
            }
        }
        for (int z = 3; z <= 17; z++) {
            for (int x = -2; x <= 2; x++) {
                for (int y = 0; y < 6 - Math.max(0, Math.abs(x) - 1) * 2 - (x == 0 ? 0 : 1); y++) {
                    s.hollow(new Pos(x, y, z));
                }
            }
            for (int x = -1; x <= 1 && z < 16; x++) {
                for (int y = 0; y < (x == 0 ? 4 : 3); y++) {
                    s.hollow(new Pos(x, y, -z));
                }
            }
        }
    }
}
