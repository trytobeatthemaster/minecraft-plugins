package io.github.trytobeatthemaster.serverplugin.ski;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.ski.SkiPhysics.Controls;
import io.github.trytobeatthemaster.serverplugin.ski.SkiPhysics.Ground;
import io.github.trytobeatthemaster.serverplugin.ski.SkiPhysics.Surface;
import java.util.function.DoubleUnaryOperator;
import org.junit.jupiter.api.Test;

class SkiPhysicsTest {

    private static final Controls NONE = new Controls(0, false, false, false, false);
    private static final Controls PUSH = new Controls(0, true, false, false, false);
    private static final Controls BRAKE = new Controls(0, false, true, false, false);
    private static final Controls TUCK = new Controls(0, false, false, true, false);
    private static final Controls JUMP = new Controls(0, false, false, false, true);

    private final SkiPhysics physics = new SkiPhysics();
    private Surface surface = Surface.SNOW;
    private double z;
    private double y;
    private double top;
    private int flights;

    /** Gelände aus ganzen Blöcken wie im Spiel, gefahren wird nach Süden. */
    private void ride(int ticks, Controls controls, DoubleUnaryOperator terrain) {
        DoubleUnaryOperator blocks = at -> Math.floor(terrain.applyAsDouble(Math.floor(at)));
        for (int i = 0; i < ticks; i++) {
            boolean flew = physics.airborne;
            double gap = Math.min(y - blocks.applyAsDouble(z), SkiPhysics.DEPTH);
            double base = gap > 2.5 ? y : blocks.applyAsDouble(z);
            physics.step(new Ground(Math.max(blocks.applyAsDouble(z + SkiPhysics.REACH) - base, -SkiPhysics.DEPTH),
                Math.max(blocks.applyAsDouble(z - SkiPhysics.REACH) - base, -SkiPhysics.DEPTH), gap, surface), controls, physics.speed);
            flights += !flew && physics.airborne ? 1 : 0;
            z += physics.motionZ;
            y = Math.max(y + physics.motionY, blocks.applyAsDouble(z));
            top = Math.max(top, y);
        }
    }

    private static double flat(double at) {
        return 0;
    }

    private static DoubleUnaryOperator hill(double slope) {
        return at -> -at * slope;
    }

    @Test
    void standsStillWithoutKeys() {
        ride(100, NONE, hill(1));
        assertEquals(0, z);
        assertFalse(physics.isMoving());
    }

    @Test
    void skatesFasterThanSprintingOnTheFlat() {
        ride(200, PUSH, SkiPhysicsTest::flat);
        assertTrue(physics.speed > 0.3 && physics.speed < 0.5, "" + physics.speed);
    }

    @Test
    void getsFasterTheSteeperAndInATuck() {
        double[] speeds = new double[3];
        Controls[] ways = {NONE, NONE, TUCK};
        double[] slopes = {0.3, 1, 1};
        for (int i = 0; i < 3; i++) {
            physics.stop();
            z = 0;
            y = 0;
            ride(5, PUSH, hill(slopes[i]));
            ride(600, ways[i], hill(slopes[i]));
            speeds[i] = physics.speed;
        }
        assertTrue(speeds[0] > 0.6, "" + speeds[0]);
        assertTrue(speeds[1] > speeds[0] + 0.3, speeds[1] + " nach " + speeds[0]);
        assertTrue(speeds[2] > speeds[1] + 0.2 && speeds[2] <= SkiPhysics.MAX_SPEED, "" + speeds[2]);
    }

    @Test
    void followsStepsDownhillWithoutHopping() {
        for (double slope : new double[] {0.5, 1}) {
            physics.stop();
            z = -5;
            y = 0;
            ride(40, PUSH, at -> Math.min(0, -at * slope));
            ride(400, NONE, at -> Math.min(0, -at * slope));
            assertEquals(0, flights, "" + slope);
        }
    }

    @Test
    void climbsSlowlyWithPushOnly() {
        ride(200, PUSH, hill(-1));
        assertTrue(physics.speed >= SkiPhysics.STRIDE && physics.speed < 0.3, "" + physics.speed);
        ride(20, NONE, hill(-1));
        assertFalse(physics.isMoving());
    }

    @Test
    void brakesToAStop() {
        physics.speed = 1.5;
        ride(60, BRAKE, SkiPhysicsTest::flat);
        assertFalse(physics.isMoving());
        assertTrue(z < 40, "" + z);
    }

    @Test
    void roughGroundSlowsButCanBeCrossed() {
        surface = Surface.ROUGH;
        physics.speed = 1;
        ride(100, PUSH, SkiPhysicsTest::flat);
        assertFalse(physics.isMoving());
        assertTrue(z > 5, "" + z);
    }

    @Test
    void jumpsAndLands() {
        physics.speed = 1;
        ride(1, JUMP, SkiPhysicsTest::flat);
        assertTrue(physics.airborne);
        ride(40, NONE, SkiPhysicsTest::flat);
        assertFalse(physics.airborne);
        assertEquals(1, flights);
        assertTrue(top > 1 && top < 3, "" + top);
    }

    @Test
    void fliesOffARamp() {
        physics.speed = 1.2;
        ride(60, NONE, at -> at < 10 ? 0 : at < 16 ? (at - 9) * 0.5 : -8);
        assertEquals(1, flights);
        assertTrue(top > 3.3, "" + top);
        assertFalse(physics.airborne);
    }

    @Test
    void stopsAtAWall() {
        physics.speed = 1.5;
        for (int i = 0; i < 3; i++) {
            physics.step(new Ground(0, 0, 0, Surface.SNOW), NONE, 0);
        }
        assertTrue(physics.speed <= 0.25);
    }

    @Test
    void turnsTheShortWayAndWiderWhenFast() {
        physics.heading = 170;
        physics.speed = 0.3;
        physics.step(new Ground(0, 0, 0, Surface.SNOW), new Controls(-170, false, false, false, false), 2);
        double slow = physics.turned;
        assertTrue(slow > 0);
        physics.heading = 170;
        physics.speed = 1.5;
        physics.step(new Ground(0, 0, 0, Surface.SNOW), new Controls(-170, false, false, false, false), 2);
        assertTrue(physics.turned > 0 && physics.turned < slow);
    }
}
