package io.github.trytobeatthemaster.serverplugin.wald;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ForesterTest {

    private static final String MAP = """
        {"waelder": [
          {"name": "Schienenwald", "x": -295, "z": -1404, "foerster": "Raureifhafen", "umriss": {"rx": 190, "rz": 330, "dreh": 0}},
          {"name": "Quer", "x": 0, "z": 1000, "foerster": "Nachsend", "umriss": {"rx": 300, "rz": 100, "dreh": 90}, "stelle": [10, 1200]},
          {"name": "Ohne", "x": 0, "z": 0, "umriss": {"rx": 10, "rz": 10}}
        ]}""";

    @Test
    void readsTheForestsOfTheMap() {
        List<Forest> forests = Forest.read(MAP, 0, 0);
        assertEquals(List.of("Schienenwald", "Quer"), forests.stream().map(Forest::name).toList());
        Forest first = forests.getFirst();
        assertTrue(first.contains(-295 + 180, -1404));
        assertFalse(first.contains(-295 + 200, -1404));
        // Am Rand, der zum Start zeigt
        assertEquals(0.9, first.depth(first.postX(), first.postZ()), 0.01);
        assertTrue(first.postZ() > -1404);
        Forest turned = forests.getLast();
        assertTrue(turned.contains(0, 1290) && !turned.contains(150, 1000), "um 90 Grad gedreht");
        assertEquals(1200, turned.postZ());
    }

    @Test
    void brokenOutlineIsReported() {
        assertThrows(IllegalArgumentException.class, () -> Forest.read(MAP.replace("190", "0"), 0, 0));
    }

    @Test
    void catchesUpOnlyWhatHeCouldHaveDone() {
        assertEquals(0, Pace.owed(1000, 1000 + 2999));
        assertEquals(1, Pace.owed(1000, 1000 + 3000));
        assertEquals(24, Pace.owed(0, 1_000_000));
        long last = 0;
        int done = 0;
        while (Pace.owed(last, 1_000_000) > 0) {
            last = Pace.caughtUp(last, 1_000_000);
            done++;
        }
        assertEquals(24, done);
    }

    @Test
    void atMostTenTreesADay() {
        Post post = new Post("a", "A", Foresters.Origin.SPIELER, 0, 64, 0, false, 0);
        for (int i = 0; i < Pace.MAX_PER_DAY; i++) {
            assertTrue(post.hasQuota(5000));
            post.count(5000);
        }
        assertFalse(post.hasQuota(6000));
        assertTrue(post.hasQuota(Pace.DAY));
        assertEquals(10, post.planted);
    }

    @Test
    void rangeIsTheCircleOrTheWholeForest() {
        Post post = new Post("a", "A", Foresters.Origin.KARTE, 0, 64, 0, true, 0);
        Stump near = stump(70, 0);
        Stump far = stump(0, 1200);
        assertTrue(post.covers(near));
        assertFalse(post.covers(far));
        post.forest = Forest.read(MAP, 0, 0).getLast();
        assertTrue(post.covers(far));
    }

    @Test
    void fileKeepsEverything() {
        Post post = new Post("raureif-1", "Raureif", Foresters.Origin.SIEDLUNG, 3, 70, -9, true, 55);
        post.forester = UUID.randomUUID();
        post.served = true;
        post.lastWork = 1234;
        post.count(Pace.DAY * 2);
        Post empty = new Post("b", "B", Foresters.Origin.SPIELER, 1, 2, 3, false, 0);
        Stump stump = new Stump(new Pos(1, 64, -2), Wood.PALE_OAK, true, List.of(new Pos(1, 64, -2), new Pos(2, 64, -2)), 900, 1000, 2);
        UUID world = UUID.randomUUID();
        String text = ForesterFile.write(world, List.of(post, empty), List.of(stump), Set.of("Südholz"));
        ForesterFile.Content content = ForesterFile.read(text);
        assertEquals(world, content.world());
        assertEquals(List.of(stump), content.stumps());
        assertEquals(Set.of("Südholz"), content.closed());
        assertEquals(post.forester, content.posts().getFirst().forester);
        assertNull(content.posts().getLast().forester);
        assertEquals(text, ForesterFile.write(content.world(), content.posts(), content.stumps(), content.closed()));
    }

    @Test
    void linesFitIntoABubble() {
        Stream.of(ForesterLines.HIRED, ForesterLines.PLANTED, ForesterLines.LEFT, ForesterLines.TALK,
                List.of(ForesterLines.RULE, ForesterLines.WANTED, ForesterLines.CHEST, ForesterLines.status(0), ForesterLines.status(1),
                    ForesterLines.status(4000)))
            .flatMap(List::stream).forEach(line -> assertTrue(line.length() <= ForesterLines.MAX_LENGTH, line));
    }

    @Test
    void logsAndSaplingsBelongTogether() {
        for (Wood wood : Wood.values()) {
            assertEquals(wood, Wood.ofLog(wood.log()));
            assertEquals(wood, Wood.ofLog(wood.bark()));
        }
        assertNull(Wood.ofLog("stripped_oak_log"));
        assertNull(Wood.ofLog("oak_planks"));
    }

    private static Stump stump(int x, int z) {
        return new Stump(new Pos(x, 64, z), Wood.OAK, false, List.of(), 0, 0, 0);
    }
}
