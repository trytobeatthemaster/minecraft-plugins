package io.github.trytobeatthemaster.serverplugin.rennen;

/**
 * Fahrphysik eines Schlittens, ein Aufruf von {@link #step} pro Tick.
 * Der Server rechnet selbst, dadurch gelten für Spieler und Computergegner dieselben Regeln.
 */
final class SledPhysics {

    static final double TOP_SPEED = 1.05;
    static final double BOOST_SPEED = 1.5;
    private static final double OFF_ROAD_SPEED = 0.5;
    private static final double SLOWED_SPEED = 0.65;
    private static final double GRAVITY = 0.05;
    private static final double TURN = 4.0;
    private static final double DRIFT_TURN = 6.5;
    /** Ab so vielen Ticks Driften gibt es Stufe 1, 2, 3 des Mini-Turbos. */
    private static final int[] DRIFT_LEVELS = {18, 40, 70};
    private static final int[] DRIFT_BOOST = {12, 22, 36};

    /** gas: 1 vorwärts, 0 rollen, -1 bremsen. */
    record Controls(double yaw, int gas, boolean hop) {
    }

    private final Track track;
    double x;
    double y;
    double z;
    double heading;
    double speed;
    double pushX;
    double pushZ;
    Track.Spot spot;
    /** Feineinstellung, etwa für die Stärke der Computergegner. */
    double tuning = 1;

    int boost;
    int slowed;
    int spin;
    int star;
    int driftCharge;
    boolean drifting;
    boolean airborne;

    // Was im letzten Schritt passiert ist, für Klang und Partikel
    boolean landed;
    boolean bumped;
    int releasedLevel;

    private double course;
    private double rise;
    private boolean hopBefore;
    private boolean trick;
    private boolean atWall;

    SledPhysics(Track track, double s, double lateral) {
        this.track = track;
        Track.Point start = track.point(s, lateral);
        x = start.x();
        y = start.y();
        z = start.z();
        heading = track.yaw(s);
        course = heading;
        spot = track.locate(x, z, track.wrap((int) Math.round(s)));
    }

    void step(Controls controls) {
        landed = false;
        bumped = false;
        releasedLevel = 0;
        int gas = spin > 0 ? 0 : controls.gas();
        steer(controls);
        accelerate(gas);
        slide();
        fall(controls.hop() && !hopBefore);
        hopBefore = controls.hop();
        boost = Math.max(0, boost - 1);
        slowed = Math.max(0, slowed - 1);
        spin = Math.max(0, spin - 1);
        star = Math.max(0, star - 1);
    }

    private void steer(Controls controls) {
        if (spin > 0) {
            stopDrift(false);
            return;
        }
        if (controls.hop() && !airborne && speed > 0.55) {
            drifting = true;
        } else if (drifting && !airborne && (!controls.hop() || speed < 0.4)) {
            stopDrift(!controls.hop());
        }
        double limit = airborne ? 1.5 : drifting ? DRIFT_TURN : TURN;
        double turn = Math.clamp(Track.degrees(controls.yaw() - heading), -limit, limit);
        heading = Track.degrees(heading + turn * Math.min(1, Math.abs(speed) / 0.25));
        if (drifting && Math.abs(turn) > 1.2) {
            driftCharge++;
        }
        double grip = airborne ? 0.05 : drifting ? 0.18 : 0.45;
        course = Track.degrees(course + Track.degrees(heading - course) * grip);
    }

    private void stopDrift(boolean reward) {
        if (reward && driftLevel() > 0) {
            releasedLevel = driftLevel();
            boost = Math.max(boost, DRIFT_BOOST[releasedLevel - 1]);
        }
        drifting = false;
        driftCharge = 0;
    }

    int driftLevel() {
        int level = 0;
        while (level < DRIFT_LEVELS.length && driftCharge >= DRIFT_LEVELS[level]) {
            level++;
        }
        return level;
    }

    private void accelerate(int gas) {
        double top = TOP_SPEED * tuning;
        if (boost > 0) {
            top = BOOST_SPEED;
        } else if (star > 0) {
            top *= 1.18;
        } else if (slowed > 0) {
            top = SLOWED_SPEED;
        } else if (isOffRoad()) {
            top = OFF_ROAD_SPEED;
        }
        if (boost > 0 && spin == 0) {
            speed = Math.min(top, speed + 0.09);
        } else if (speed > top) {
            speed = Math.max(top, speed - (isOffRoad() ? 0.06 : 0.025));
        } else if (gas > 0) {
            speed = Math.min(top, speed + 0.03 * (1 - 0.6 * Math.max(0, speed) / top));
        } else if (gas < 0) {
            speed = Math.max(-0.2, speed - 0.05);
        } else {
            speed *= spin > 0 ? 0.92 : 0.985;
        }
    }

    boolean isOffRoad() {
        return !airborne && Math.abs(spot.lateral()) > track.halfWidth;
    }

    private void slide() {
        double angle = Math.toRadians(course);
        x += -Math.sin(angle) * speed + pushX;
        z += Math.cos(angle) * speed + pushZ;
        pushX *= 0.8;
        pushZ *= 0.8;
        spot = track.locate(x, z, spot.index());

        double limit = track.limit(spot.index()) - 0.8;
        boolean wall = Math.abs(spot.lateral()) > limit;
        if (wall) {
            double side = Math.signum(spot.lateral());
            Track.Point edge = track.point(spot.s(), side * limit);
            x = edge.x();
            z = edge.z();
            spot = new Track.Spot(spot.index(), spot.s(), side * limit);
            double along = track.yaw(spot.s());
            double angleToWall = Track.degrees(course - along);
            if (Math.abs(angleToWall) < 90 && angleToWall * side > 0) {
                course = Track.degrees(along - angleToWall * 0.3);
            }
            bumped = !atWall && speed > 0.4;
            speed *= bumped ? 0.75 : 0.97;
        }
        atWall = wall;
    }

    private void fall(boolean hopPressed) {
        double ground = track.height(spot.s());
        double flying = y + rise - GRAVITY;
        if (airborne || flying > ground + 0.15) {
            trick |= airborne && hopPressed;
            airborne = true;
            rise -= GRAVITY;
            y = flying;
            if (y <= ground) {
                airborne = false;
                landed = true;
                y = ground;
                rise = 0;
                if (trick) {
                    boost = Math.max(boost, 14);
                }
                trick = false;
            }
        } else {
            rise = Math.clamp(ground - y, -0.6, 0.6);
            y = ground;
        }
    }

    double rise() {
        return rise;
    }

    boolean hasTrick() {
        return trick;
    }

    /** Dreher nach einem Treffer. */
    void spinOut() {
        spin = 24;
        speed *= 0.35;
        boost = 0;
    }
}
