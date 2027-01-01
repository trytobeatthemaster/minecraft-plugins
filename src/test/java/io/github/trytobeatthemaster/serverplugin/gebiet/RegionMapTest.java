package io.github.trytobeatthemaster.serverplugin.gebiet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RegionMapTest {

    /** Links offen, rechts gesperrt, dazwischen die Grenze bei x = 0, dazu eine Insel aus zwei Teilen und ringsum Meer. */
    static final String CARD = """
        {"rest": "meer",
         "etappen": [{"nummer": 2, "name": "Osten", "oeffnung": "Das Eis bricht auf."}],
         "gebiete": [
          {"kennung": "start", "name": "Startland", "etappe": 1, "zustand": "offen", "vieleck": [[-160, -160], [0, -160], [0, 160], [-160, 160]]},
          {"kennung": "ost", "name": "Ostland", "etappe": 2, "vieleck": [[0, -160], [160, -160], [160, 160], [0, 160]]},
          {"kennung": "inseln", "name": "Die Inseln", "etappe": 2, "zustand": "baustelle",
           "vieleck": [[[320, 0], [352, 0], [352, 32], [320, 32]], [[-352, 0], [-320, 0], [-320, 32], [-352, 32]]]},
          {"kennung": "meer", "name": "Weites Meer", "etappe": 3}
        ]}""";

    static final RegionMap MAP = RegionMap.parse(CARD);

    private static String at(int x, int z) {
        return MAP.regions().get(MAP.indexAt(x >> 4, z >> 4)).id();
    }

    @Test
    void everyBlockOfAChunkBelongsToTheSameRegion() {
        assertEquals("start", at(-1, 0));
        assertEquals("start", at(-16, 0));
        assertEquals("ost", at(0, 0));
        assertEquals("ost", at(159, 159));
        assertEquals("meer", at(160, 0));
    }

    @Test
    void separatePartsFormOneRegion() {
        assertEquals("inseln", at(330, 10));
        assertEquals("inseln", at(-330, 10));
        assertEquals(8, MAP.size(MAP.find("inseln")));
    }

    @Test
    void farOutsideIsTheRest() {
        assertEquals("meer", at(1_000_000, -1_000_000));
        assertEquals("meer", at(-29_999_999, 0));
    }

    @Test
    void whatNoOutlineCoversStaysLocked() {
        RegionMap map = RegionMap.parse("""
            {"gebiete": [{"kennung": "start", "name": "Start", "etappe": 1, "zustand": "offen", "vieleck": [[0, 0], [64, 0], [64, 64], [0, 64]]}]}""");
        assertEquals(Access.LOCKED, map.regions().get(map.indexAt(50, 50)).initial());
        assertEquals(Access.OPEN, map.regions().get(map.indexAt(1, 1)).initial());
    }

    @Test
    void slantedBordersFollowTheMiddleOfTheChunk() {
        RegionMap map = RegionMap.parse("""
            {"gebiete": [{"kennung": "a", "etappe": 1, "vieleck": [[0, 0], [160, 0], [0, 160]]}]}""");
        assertEquals(0, map.indexAt(4, 4));
        assertEquals(1, map.indexAt(5, 5));
    }

    @Test
    void nearestFindsTheClosestChunkOfTheWantedKind() {
        RegionMap.ChunkSpot spot = MAP.nearest(5, 3, region -> region.id().equals("start"), chunk -> true);
        assertEquals(new RegionMap.ChunkSpot(-1, 3), spot);
        assertEquals(new RegionMap.ChunkSpot(-3, 3), MAP.nearest(5, 3, region -> region.id().equals("start"), chunk -> chunk.x() < -2));
        assertNull(MAP.nearest(5, 3, region -> false, chunk -> true));
    }

    @Test
    void brokenFilesSayWhatIsWrong() {
        assertTrue(problem("{}").contains("gebiete.json"));
        assertTrue(problem("[]").contains("gebiete.json"));
        assertTrue(problem("{\"gebiete\": []}").contains("Vieleck"));
        assertTrue(problem("{\"gebiete\": [{\"kennung\": \"a\", \"etappe\": 1, \"vieleck\": [[0, 0], [1, 1]]}]}").contains("drei Punkte"));
        assertTrue(problem("{\"gebiete\": [{\"kennung\": \"a\", \"etappe\": 1, \"zustand\": \"auf\"}]}").contains("auf"));
        assertTrue(problem("{\"gebiete\": [{\"kennung\": \"a\", \"etappe\": 1}, {\"kennung\": \"a\", \"etappe\": 1}]}").contains("doppelt"));
        assertTrue(problem("{\"rest\": \"b\", \"gebiete\": [{\"kennung\": \"a\", \"etappe\": 1}]}").contains("unbekannte"));
    }

    private static String problem(String json) {
        return assertThrows(IllegalArgumentException.class, () -> RegionMap.parse(json)).getMessage();
    }
}
