package io.github.trytobeatthemaster.serverplugin.rennen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class SledPhysicsTest {

    static List<Track> tracks() {
        return Tracks.SLED;
    }

    @ParameterizedTest
    @MethodSource("tracks")
    void autopilotDrivesCleanLapsAndJumps(Track track) {
        for (double lane : new double[] {-1, 0, 1}) {
            SledPhysics sled = new SledPhysics(track, -5, 0);
            double progress = -5;
            int ticks = 0;
            int bumps = 0;
            int offRoad = 0;
            int air = 0;
            int turbos = 0;
            while (progress < 2 * track.length && ticks < 4000) {
                double before = sled.spot.s();
                sled.step(Autopilot.drive(track, sled, lane));
                progress += track.delta(before, sled.spot.s());
                ticks++;
                bumps += sled.bumped ? 1 : 0;
                offRoad += sled.isOffRoad() ? 1 : 0;
                air += sled.airborne ? 1 : 0;
                turbos += sled.releasedLevel > 0 ? 1 : 0;
            }
            System.out.printf("%s lane %.0f: length %d, lap %.1fs, bumps %d, offRoad %d, air %d, turbos %d%n",
                track.id, lane, track.length, ticks / 40.0, bumps, offRoad, air, turbos);
            assertTrue(ticks < 2 * 45 * 20, "zu langsam: " + ticks);
            assertTrue(bumps <= 2, "Bande: " + bumps);
            assertTrue(offRoad < 40, "Tiefschnee: " + offRoad);
            assertTrue(air > 40, "Schanzen heben nicht ab: " + air);
        }
    }

    @Test
    void wallsKeepTheSledOnTheTrack() {
        Track track = Tracks.CANDY_RING;
        SledPhysics sled = new SledPhysics(track, 0, 0);
        for (int i = 0; i < 600; i++) {
            sled.step(new SledPhysics.Controls(90, 1, false));
            assertTrue(Math.abs(sled.spot.lateral()) <= track.limit(sled.spot.index()));
        }
    }

    @Test
    void driftingChargesATurbo() {
        SledPhysics sled = new SledPhysics(Tracks.CANDY_RING, 0, 0);
        for (int i = 0; i < 60; i++) {
            sled.step(new SledPhysics.Controls(sled.heading, 1, false));
        }
        for (int i = 0; i < 20; i++) {
            sled.step(new SledPhysics.Controls(sled.heading + (i < 10 ? 30 : -30), 1, true));
        }
        assertTrue(sled.drifting);
        sled.step(new SledPhysics.Controls(sled.heading, 1, false));
        assertEquals(1, sled.releasedLevel);
        assertFalse(sled.drifting);
        assertTrue(sled.boost > 0);
    }

    @Test
    void spinningOutCostsSpeed() {
        SledPhysics sled = new SledPhysics(Tracks.CANDY_RING, 0, 0);
        for (int i = 0; i < 60; i++) {
            sled.step(new SledPhysics.Controls(sled.heading, 1, false));
        }
        double before = sled.speed;
        sled.spinOut();
        sled.step(new SledPhysics.Controls(sled.heading, 1, false));
        assertTrue(sled.speed < before * 0.5);
    }
}
