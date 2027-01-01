package io.github.trytobeatthemaster.serverplugin.siedlung;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        Parcel parcel = new Parcel(3, 10, 20, 9, 16, Side.SOUTH, 64, List.of(), Garden.behind(6), List.of(new Parcel.Way(10, 20)));
        assertEquals(parcel, new Gson().fromJson(new Gson().toJson(parcel), Parcel.class));
        assertEquals(10, parcel.garden().back(parcel.depth()));
    }
}
