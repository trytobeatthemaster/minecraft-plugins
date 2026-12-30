package io.github.trytobeatthemaster.serverplugin.rennen;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class SceneryTest {

    static Stream<Track> all() {
        return TrackTest.all();
    }

    @ParameterizedTest
    @MethodSource("all")
    void roadIsSolidAndFree(Track track) {
        var blocks = new Scenery(track, Tracks.REINDEER.contains(track)).blocks();
        for (int i = 0; i < track.length; i++) {
            int here = i;
            boolean hurdle = track.hurdles.stream().anyMatch(at -> Math.abs(track.delta(at, here)) < 4);
            if (track.ramps.stream().anyMatch(at -> Math.abs(track.delta(at + 5, here)) < 9)) {
                continue;
            }
            for (int lateral = -track.halfWidth + 1; lateral < track.halfWidth; lateral++) {
                Track.Point point = track.point(i, lateral);
                int x = (int) Math.floor(point.x());
                int y = (int) Math.floor(point.y() + 1e-6);
                int z = (int) Math.floor(point.z());
                String where = track.id + " bei " + i + "/" + lateral;
                if (!track.isCanyon(i) && !track.isCanyon(i - 1) && !track.isCanyon(i + 1)) {
                    assertTrue(blocks.containsKey(new Scenery.Pos(x, y - 1, z))
                        || blocks.containsKey(new Scenery.Pos(x, y, z)), "Loch " + where);
                }
                for (int up = 1; up <= 3 && !hurdle; up++) {
                    assertNull(blocks.get(new Scenery.Pos(x, y + up, z)), "Hindernis " + where + " +" + up);
                }
            }
        }
        assertTrue(blocks.keySet().stream().allMatch(pos -> pos.y() >= Scenery.BOTTOM && pos.y() <= Scenery.TOP));
    }

    @Test
    void canyonIsAGap() {
        Track track = Tracks.REINDEER_TRAIL;
        var blocks = new Scenery(track, true).blocks();
        Track.Point middle = track.point(track.canyonStart + 7, 0);
        for (int y = Scenery.BOTTOM; y < Scenery.TOP; y++) {
            assertNull(blocks.get(new Scenery.Pos((int) Math.floor(middle.x()), y, (int) Math.floor(middle.z()))));
        }
    }
}
