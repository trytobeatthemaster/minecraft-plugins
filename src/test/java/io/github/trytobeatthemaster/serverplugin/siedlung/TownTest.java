package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TownTest {

    private static Town town(String id) {
        return new Town(id, "Beispielhafen", "world", -400, 200, Style.values()[0], Path.of("."));
    }

    @Test
    void sitesAreNamedAfterTheirTown() {
        Town town = town("beispiel");
        assertEquals(17, town.building(town.site(17)));
        assertEquals(0, town.building(town("beispiel2").site(17)));
        assertEquals(0, town.building("beispiel:eins"));
        assertEquals("-400,200", town.bell());
        assertThrows(IllegalArgumentException.class, () -> town("../x"));
    }

    @Test
    void parcelsCoverTheirWholeArea() {
        Parcel parcel = new Parcel(1, 10, -10, 4, 5, Side.SOUTH, 64, List.of());
        int fields = 0;
        for (int x = 0; x < 20; x++) {
            for (int z = -20; z < 0; z++) {
                fields += parcel.owns(x, z) ? 1 : 0;
            }
        }
        assertEquals(20, fields);
    }
}
