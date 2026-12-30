package io.github.trytobeatthemaster.serverplugin.rennen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class TrackTest {

    static Stream<Track> all() {
        return Stream.concat(Tracks.SLED.stream(), Tracks.REINDEER.stream());
    }

    @ParameterizedTest
    @MethodSource("all")
    void crossingPartsHaveRoomBetweenThem(Track track) {
        for (int i = 0; i < track.length; i++) {
            for (int j = 0; j < track.length; j++) {
                double apart = Math.hypot(track.x(i) - track.x(j), track.z(i) - track.z(j));
                if (track.isFar(i, j) && apart <= 2 * (track.halfWidth + Track.SHOULDER + 1) + 1) {
                    assertTrue(Math.abs(track.y(i) - track.y(j)) >= Track.BRIDGE_CLEARANCE, track.id + " " + i + "/" + j);
                }
            }
        }
    }

    @ParameterizedTest
    @MethodSource("all")
    void curvesAreWideEnoughForTheTrack(Track track) {
        for (int i = 0; i < track.length; i++) {
            double radius = 10 / Math.toRadians(Math.max(0.01, Math.abs(track.bend(i, 10))));
            assertTrue(radius > track.halfWidth + Track.SHOULDER + 1, track.id + " bei " + i + ": " + radius);
        }
    }

    @ParameterizedTest
    @MethodSource("all")
    void pointAndLocateAgree(Track track) {
        for (int i = 0; i < track.length; i += 7) {
            Track.Point point = track.point(i, 3);
            Track.Spot spot = track.locate(point.x(), point.z(), i + 5);
            assertEquals(3, spot.lateral(), 0.3);
            assertEquals(0, track.delta(i, spot.s()), 0.6);
        }
    }

    @Test
    void onlyTheGlacierPassHasABridge() {
        assertTrue(Stream.iterate(0, i -> i + 1).limit(Tracks.GLACIER_PASS.length).anyMatch(Tracks.GLACIER_PASS::isBridge));
        assertTrue(Stream.iterate(0, i -> i + 1).limit(Tracks.CANDY_RING.length).noneMatch(Tracks.CANDY_RING::isBridge));
    }
}
