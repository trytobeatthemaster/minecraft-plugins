package io.github.trytobeatthemaster.serverplugin.siedlung;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.Gson;
import io.github.trytobeatthemaster.serverplugin.hausbau.Garden;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import java.util.List;
import org.junit.jupiter.api.Test;

class ParcelTest {

    /** So stehen Bauplätze von früher in der Datei: ohne Garten und ohne Straßen. */
    @Test
    void readsParcelsFromBefore() {
        Parcel old = new Gson().fromJson("{\"building\":3,\"x\":10,\"z\":20,\"width\":9,\"depth\":11,\"street\":\"SOUTH\",\"floor\":64,\"neighbours\":[2]}",
            Parcel.class);
        assertEquals(new Parcel(3, 10, 20, 9, 11, Side.SOUTH, 64, List.of(2)), old);
    }

    @Test
    void keepsGardenAndWays() {
        Parcel parcel = new Parcel(3, 10, 20, 9, 16, Side.SOUTH, 64, List.of(), Garden.behind(6), List.of(new Parcel.Way(10, 20)), List.of(64, 65));
        assertEquals(parcel, new Gson().fromJson(new Gson().toJson(parcel), Parcel.class));
        assertEquals(10, parcel.garden().back(parcel.depth()));
    }

    /** Die Höhen zählen von Westen nach Osten oder von Norden nach Süden, egal auf welcher Seite die Straße liegt. */
    @Test
    void knowsTheStreetInFront() {
        for (Side side : Side.values()) {
            boolean alongX = side.dx == 0;
            List<Integer> curb = List.of(60, 61, 62);
            Parcel parcel = new Parcel(1, 100, 200, alongX ? 3 : 7, alongX ? 7 : 3, side, 64, List.of(), Garden.NONE, List.of(), curb);
            for (int i = 0; i < 3; i++) {
                int x = alongX ? parcel.minX() + i : 100 + 4 * side.dx;
                int z = alongX ? 200 + 4 * side.dz : parcel.minZ() + i;
                assertEquals(curb.get(i), parcel.curb(x, z), side + " " + i);
                assertNull(parcel.curb(x - side.dx, z - side.dz));
                assertNull(parcel.curb(x + side.dx, z + side.dz));
            }
        }
    }
}
