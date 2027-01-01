package io.github.trytobeatthemaster.serverplugin.ski;

/**
 * Rechnet eine Fahrt auf Skiern, je Aufruf einen Tick. Ohne Bukkit. Geschwindigkeiten in Blöcken je Tick, Winkel in Grad.
 * Sie gibt auch in der Luft jede Bewegung selbst vor: Der Client führt dieselbe Folge nur etwas später aus, deshalb ruckelt
 * es auch bei schlechter Verbindung nicht.
 */
final class SkiPhysics {

    /** So weit vor und hinter dem Fahrer wird das Gelände gemessen. Über diese Strecke verschwinden einzelne Stufen. */
    static final double REACH = 2.5;
    /** Tiefer wird nicht nachgesehen. */
    static final double DEPTH = 5;
    static final double MAX_SPEED = 2;
    /** So schnell geht es mit W mindestens voran, auch bergauf. */
    static final double STRIDE = 0.15;

    private static final double PUSH = 0.03;
    private static final double PUSH_LIMIT = 0.5;
    private static final double PULL = 0.05;
    private static final double DRAG = 0.0138;
    private static final double TUCK_DRAG = 0.0085;
    private static final double BRAKE = 0.04;
    private static final double STOPPED = 0.03;
    private static final double TURN = 14;
    /** So viel Tempo kostet jedes Grad einer Kurve. */
    private static final double CARVE = 0.0022;
    private static final double GRAVITY = 0.08;
    private static final double AIR = 0.98;
    private static final double JUMP = 0.42;
    private static final double JUMP_SPEED = 0.1;
    private static final double MAX_LAUNCH = 0.7;
    /** Eine Stufe tiefer gilt noch als Hang, erst darüber hebt man ab. */
    private static final double STEP = 1.3;
    private static final double MAX_SLOPE = 1.2;
    private static final double CLIFF = -4;
    private static final double LANDED = 0.1;
    /** So viel schneller als gemessen darf die Rechnung sein, sonst steht etwas im Weg. */
    private static final double SLACK = 0.25;

    enum Surface {
        SNOW(0.004), ICE(0.002), ROUGH(0.045);

        final double friction;

        Surface(double friction) {
            this.friction = friction;
        }
    }

    /** Höhe des Bodens vor und hinter dem Fahrer, gemessen vom Boden unter ihm, und wie hoch er darüber schwebt. */
    record Ground(double ahead, double behind, double gap, Surface surface) {
    }

    record Controls(double yaw, boolean push, boolean brake, boolean tuck, boolean jump) {
    }

    double heading;
    double speed;
    /** Steigung in Fahrtrichtung, bergab negativ. */
    double slope;
    double turned;
    boolean airborne;
    double motionX;
    double motionY;
    double motionZ;
    /** Steigung beim letzten Kontakt zum Boden: So steil geht es von einer Schanze ab. */
    private double ramp;
    private double fall;

    boolean isMoving() {
        return speed > 0 || airborne;
    }

    void stop() {
        speed = 0;
        slope = 0;
        turned = 0;
        airborne = false;
        ramp = 0;
        motionX = 0;
        motionY = 0;
        motionZ = 0;
    }

    /** measured: wie schnell der Spieler zuletzt wirklich war. Liefert false, wenn er steht und normal laufen darf. */
    boolean step(Ground ground, Controls controls, double measured) {
        speed = Math.min(speed, measured + SLACK);
        if (airborne && fall <= 0 && ground.gap <= LANDED) {
            airborne = false;
        }
        if (airborne) {
            turn(controls.yaw, 0.35, 0);
            fall = (fall - GRAVITY) * AIR;
        } else {
            slide(ground, controls);
            if (speed == 0) {
                stop();
                return false;
            }
        }
        double angle = Math.toRadians(heading);
        motionX = -Math.sin(angle) * speed;
        motionZ = Math.cos(angle) * speed;
        // Bergab nach unten gedrückt, damit man nicht über jede Stufe hüpft
        motionY = airborne ? fall : -0.1 - speed * Math.max(0, -slope);
        return true;
    }

    private void slide(Ground ground, Controls controls) {
        boolean glides = ground.surface != Surface.ROUGH;
        if (speed == 0) {
            heading = controls.yaw;
            if (!controls.push || !glides) {
                return;
            }
        }
        double climb = Math.clamp(-ground.behind / REACH, -MAX_SLOPE, MAX_SLOPE);
        // Hinter einer Kante geht es nicht bergab, sondern in die Luft
        slope = ground.ahead < CLIFF ? Math.max(climb, 0)
            : Math.clamp((ground.ahead - ground.behind) / (2 * REACH), -MAX_SLOPE, MAX_SLOPE);
        if (ground.gap > STEP + (speed + 0.5) * Math.max(0, -slope)) {
            launch(Math.clamp(ramp * speed, -MAX_SPEED, MAX_LAUNCH));
            return;
        }
        ramp = climb;
        turn(controls.yaw, 1, CARVE);

        double pull = -PULL * slope / Math.hypot(1, slope);
        speed += pull - ground.surface.friction - (controls.tuck ? TUCK_DRAG : DRAG) * speed * speed;
        if (controls.brake) {
            speed -= BRAKE;
        } else if (controls.push && glides) {
            speed = Math.max(STRIDE, speed + PUSH * Math.max(0, 1 - speed / PUSH_LIMIT));
        }
        speed = speed < STOPPED ? 0 : Math.min(speed, MAX_SPEED);
        if (controls.jump && speed > 0) {
            launch(JUMP + JUMP_SPEED * speed + Math.clamp(ramp * speed, 0, MAX_LAUNCH) / 2);
        }
    }

    private void launch(double up) {
        airborne = true;
        fall = up;
    }

    /** Je schneller, desto weiter die Kurve. */
    private void turn(double yaw, double grip, double loss) {
        double wanted = Math.IEEEremainder(yaw - heading, 360);
        double most = TURN * grip / (1 + 2.5 * speed);
        turned = Math.clamp(wanted, -most, most);
        heading = Math.IEEEremainder(heading + turned, 360);
        speed *= 1 - loss * Math.abs(turned);
    }
}
