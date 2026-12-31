package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Zeichnungen aufheben und den Unterschied zwischen zweien bauen. */
class DrawingTest {

    private static final Map<Pos, Drawing.Column> GROUND = Map.of(new Pos(0, 0, 0), new Drawing.Column(0, true),
        new Pos(1, 0, 0), new Drawing.Column(-2, true), new Pos(-1, 0, 0), new Drawing.Column(-1, false));

    private static Drawing drawing(Map<Pos, String> blocks) {
        Part part = new Part("Wand", 1, 2);
        part.blocks.putAll(blocks);
        return new Drawing(4, 8, List.of(part), List.of(Map.entry(new Pos(0, 0, 0), "gravel")), GROUND);
    }

    private static final Drawing SMALL = drawing(Map.of(new Pos(0, 1, 0), "oak_planks", new Pos(1, 1, 0), "oak_planks",
        new Pos(1, 2, 0), "torch"));
    private static final Drawing LARGE = drawing(Map.of(new Pos(0, 1, 0), "oak_planks", new Pos(1, 1, 0), "stone_bricks",
        new Pos(0, 2, 0), "glass"));

    @Test
    void aStoredDrawingIsTheSameAfterwards(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("tief/1-3.gz");
        LARGE.write(file);
        Drawing read = Drawing.read(file);
        assertEquals(LARGE.blocks(), read.blocks());
        assertEquals(LARGE.ground(), read.ground());
        assertEquals(LARGE.floorOrder(), read.floorOrder());
        assertEquals(LARGE.extent(), read.extent());
        assertEquals(LARGE.parts().getFirst().title, read.parts().getFirst().title);
        assertEquals(LARGE.parts().getFirst().turn, read.parts().getFirst().turn);
    }

    @Test
    void reworkingTouchesOnlyWhatDiffers() {
        Rework rework = Rework.between(column -> SMALL, LARGE, List.of(SMALL));
        assertEquals(Set.of(new Pos(1, 1, 0), new Pos(0, 2, 0), new Pos(1, 2, 0)), rework.touched());
        assertEquals(new Pos(1, 2, 0), rework.removed().getFirst().getKey(), "Abgetragen wird von oben");
        assertFalse(rework.usesColumn(0, 0), "Wo schon gebaut ist, wird nicht noch einmal geräumt");
    }

    @Test
    void nothingIsLeftToDoOnceItStands() {
        assertTrue(Rework.between(column -> LARGE, LARGE, List.of()).isNothing());
        assertTrue(Rework.between(column -> SMALL, drawing(Map.copyOf(Map.of(new Pos(0, 1, 0), "oak_planks", new Pos(1, 1, 0),
            "oak_planks", new Pos(1, 2, 0), "torch"))), List.of(SMALL)).isNothing());
    }

    /** Nach einem Absturz kann ein Chunk schon das Neue zeigen, der andere noch das Alte. */
    @Test
    void everyChunkContinuesFromWhereItIs() {
        Rework rework = Rework.between(column -> column.x() == 0 ? LARGE : SMALL, LARGE, List.of(SMALL));
        assertEquals(Set.of(new Pos(1, 1, 0), new Pos(1, 2, 0)), rework.touched());
    }

    @Test
    void afterReworkingExactlyTheNewOneStands() {
        for (Drawing old : List.of(SMALL, LARGE)) {
            for (Drawing next : List.of(SMALL, LARGE)) {
                Map<Pos, String> world = new HashMap<>(old.blocks());
                Rework rework = Rework.between(column -> old, next, List.of(old));
                rework.removed().forEach(entry -> world.remove(entry.getKey()));
                rework.floorOrder().forEach(entry -> world.put(entry.getKey(), entry.getValue()));
                rework.parts().forEach(part -> world.putAll(part.blocks));
                assertEquals(next.blocks(), world);
            }
        }
    }

    @Test
    void mendingClearsNothing() {
        Pos hole = new Pos(0, 2, 0);
        Rework rework = Rework.mending(LARGE, new HashSet<>(Set.of(hole)));
        assertEquals(Set.of(hole), rework.touched());
        assertTrue(rework.columns().isEmpty());
    }
}
