package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Patch.Column;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Patch.Stuff;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PatchTest {

    /** Von oben nach unten, darunter Fels. */
    private static Column scan(Stuff... column) {
        return Patch.scan(column.length, -20, y -> y > 0 && y <= column.length ? column[column.length - y] : y > column.length ? Stuff.LUFT : Stuff.FELS);
    }

    @Test
    void snowAndGrassAreNotGround() {
        Column column = scan(Stuff.SCHNEE, Stuff.ERDE, Stuff.ERDE);
        assertEquals(2, column.ground());
        assertTrue(column.snowy());
        assertFalse(column.built());
    }

    @Test
    void groundUnderATreeIsForest() {
        Column column = scan(Stuff.BAUM, Stuff.BAUM, Stuff.LUFT, Stuff.ERDE);
        assertEquals(1, column.ground());
        assertEquals(Terrain.Ground.WALD, column.soil());
        assertFalse(column.built());
    }

    @Test
    void waterKeepsItsLevelAndItsBed() {
        Column column = scan(Stuff.WASSER, Stuff.WASSER, Stuff.WASSER, Stuff.SAND);
        assertEquals(1, column.ground());
        assertEquals(4, column.water());
        assertEquals(Terrain.Ground.WASSER, column.soil());
    }

    @Test
    void aWallOrABridgeWasThereBefore() {
        assertTrue(scan(Stuff.GEBAUT, Stuff.GEBAUT, Stuff.ERDE).built());
        Column bridge = scan(Stuff.EIS, Stuff.LUFT, Stuff.LUFT, Stuff.ERDE);
        assertTrue(bridge.built());
        assertEquals(1, bridge.ground());
        assertFalse(scan(Stuff.EIS, Stuff.FELS).built());
        Column cave = scan(Stuff.ERDE, Stuff.LUFT, Stuff.LUFT, Stuff.ERDE);
        assertFalse(cave.built(), "Unter Wiesen gibt es Höhlen");
        assertEquals(4, cave.ground());
    }

    @Test
    void anOldRoadStaysGround() {
        Column column = scan(Stuff.BELAG, Stuff.ERDE);
        assertEquals(2, column.ground());
        assertEquals(Patch.Surface.BELAG, column.surface());
        assertFalse(column.built());
    }

    @Test
    void gravelIsARoadOnlyAmongPavement() {
        Field field = Sample.field(Area.of(0, 0, 32, 16), (x, z) -> new Column(60, Patch.DRY, Terrain.Ground.FELS,
            x < 8 && x % 2 == 0 ? Patch.Surface.BELAG : Patch.Surface.KIES, false, false));
        assertTrue(field.paved(3, 5));
        assertFalse(field.paved(20, 5));
    }

    @Test
    void theFieldSurvivesTheDisk() throws IOException {
        Field field = Sample.field(Area.of(-20, 5, 40, 20), (x, z) -> new Column(60 + Math.floorMod(x, 7), z % 3 == 0 ? 70 : Patch.DRY,
            Terrain.Ground.ERZ, x % 2 == 0 ? Patch.Surface.BELAG : Patch.Surface.KIES, z % 5 == 0, x % 3 == 0));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        field.write(new DataOutputStream(out));
        Field read = Field.read(new DataInputStream(new ByteArrayInputStream(out.toByteArray())));
        assertEquals(field.area(), read.area());
        for (int x = -20; x < 20; x++) {
            for (int z = 5; z < 25; z++) {
                assertEquals(field.ground(x, z), read.ground(x, z));
                assertEquals(field.walk(x, z), read.walk(x, z));
                assertEquals(field.built(x, z), read.built(x, z));
                assertEquals(field.paved(x, z), read.paved(x, z));
                assertEquals(Terrain.Ground.ERZ, read.soil(x, z));
            }
        }
        assertThrows(IOException.class, () -> Field.read(new DataInputStream(new ByteArrayInputStream(new byte[40]))));
    }

    @Test
    void whatIsKnownNeverChanges() {
        Field field = Field.around(Area.of(0, 0, 32, 16));
        assertFalse(field.knows(3, 3));
        assertTrue(field.lacks(0, 0));
        assertFalse(field.lacks(5, 5));
        Patch low = new Patch();
        low.set(3, 3, Sample.meadow(60));
        Patch high = new Patch();
        high.set(3, 3, Sample.meadow(80));
        Field first = field.with(Map.of(Field.key(0, 0), low));
        assertEquals(60, first.with(Map.of(Field.key(0, 0), high)).ground(3, 3));
        assertFalse(first.knows(20, 3));
        assertFalse(field.knows(3, 3));
        assertEquals(60, first.resized(Area.of(-40, 0, 100, 40)).ground(3, 3));
    }
}
