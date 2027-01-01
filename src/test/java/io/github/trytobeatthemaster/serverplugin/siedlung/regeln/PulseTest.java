package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.LooseMinds;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import io.github.trytobeatthemaster.serverplugin.siedlung.Ledger;
import io.github.trytobeatthemaster.serverplugin.siedlung.Pulse;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Der erfundene Ort im Spiel, nur ohne Welt: echte Rechnung, echte Bewohner, echte Dateien. */
class PulseTest {

    private static final int DAY = 24_000;
    private static final int STEP = 1000;

    @TempDir
    private Path folder;
    private long seed;
    private LooseMinds loose;
    private Ledger ledger;
    private Ledger.Book book;
    private Pulse pulse;
    private Collection<Integer> gone = new ArrayList<>();

    @BeforeEach
    void start() {
        loose = new LooseMinds(folder.resolve("bewohner"), seed);
        ledger = new Ledger(folder.resolve("siedlung"), Logger.getAnonymousLogger());
        Ledger.Loaded loaded = ledger.load();
        boolean fresh = loaded.book() == null;
        book = fresh ? new Ledger.Book() : loaded.book();
        pulse = new Pulse(book, new Realm(book.state, Catalog.standard()), loose.people, new Outside() {
            @Override
            public boolean open() {
                return true;
            }

            @Override
            public boolean visited(String place) {
                return true;
            }

            @Override
            public Terrain terrain(String place) {
                return MapTerrain.PLANNED;
            }

            @Override
            public Folk folk() {
                return loose.people;
            }
        }, id -> pulse.goals(id).stream().map(Goal::number).filter(number -> !gone.contains(number)).toList());
        if (fresh) {
            Settlement place = Founding.start(book.state, "start", new UUID(5 + seed, 9), "Beispielhafen", Nature.HAFEN, Start.DRAFT.plan(), 0,
                adult -> loose.people.settler("start", adult), town -> Start.DRAFT.found(town, -Founding.SETTLED, 0),
                id -> loose.people.mind(id).name());
            loose.people.acquaint(place.citizens().stream().map(Citizen::id).toList());
            pulse.begin(loose.clock.time(), 0);
            pulse.settle("start");
        } else {
            place().citizens().forEach(citizen -> assertTrue(loose.minds.keep(citizen.id(), "start").isDone()
                || loose.minds.get(citizen.id()) == null));
        }
    }

    @AfterEach
    void stop() {
        ledger.close();
        loose.close();
    }

    private Settlement place() {
        return book.state.find("start");
    }

    private void play(int days) {
        for (long until = loose.clock.time() + (long) days * DAY; loose.clock.time() < until; ) {
            if (!pulse.tick(loose.clock.time(), (int) (loose.clock.time() % DAY)).isEmpty()) {
                loose.people.save();
                ledger.save(book, true);
            }
            loose.pass(STEP, STEP);
        }
    }

    private void restart() throws InterruptedException {
        ledger.save(book, false);
        ledger.close();
        loose.close();
        start();
        for (int i = 0; i < 2000 && place().citizens().stream().anyMatch(citizen -> loose.minds.get(citizen.id()) == null); i++) {
            Thread.sleep(10);
        }
    }

    private List<String> names() {
        return new ArrayList<>(new TreeSet<>(place().citizens().stream().map(citizen -> loose.people.mind(citizen.id()).name()).toList()));
    }

    /** Auch wenn nie jemand geladen ist, wird aus dem Hafen in zwölf Abenden ein Städtchen, und ein Neustart ändert daran nichts. */
    @ParameterizedTest
    @ValueSource(longs = {0, 1, 2, 3})
    void twelveEveningsMakeATown(long seed) throws InterruptedException {
        stop();
        this.seed = seed;
        folder = folder.resolve("ort" + seed);
        start();
        for (int evening = 0; evening < 12; evening++) {
            play(12);
            List<String> before = names();
            int buildings = place().buildings().size();
            restart();
            assertEquals(before, names());
            assertEquals(buildings, place().buildings().size());
        }
        long houses = place().buildings().stream().filter(building -> pulse.realm().work(building).land()).count();
        assertEquals(143, book.state.lastDay());
        // Im Mittel über 30, einzelne Orte lassen sich Zeit. Die reine Rechnung streut genauso
        assertTrue(houses >= 24 && houses <= Growth.MOST_HOUSES, houses + " Bauten");
    }

    @Test
    void everyDayIsCountedOnceAndShownOverTheWorkday() {
        play(1);
        assertEquals(0, book.state.lastDay());
        assertTrue(pulse.tick(loose.clock.time() - 1, 23_999).isEmpty());
        assertFalse(pulse.tick(loose.clock.time(), 0).isEmpty());
        assertEquals(0, pulse.share());
        loose.pass(5500, 500);
        assertTrue(pulse.tick(loose.clock.time(), 5500).isEmpty());
        assertEquals(0.5, pulse.share(), 0.001);
        assertEquals(book.state.lastDay() - 1, pulse.shown());
        loose.pass(DAY - 5500, 500);
        // Nach /time set wird es in der Welt nicht Morgen
        assertTrue(pulse.tick(loose.clock.time(), 9000).isEmpty());
        assertEquals(1, pulse.share());
        assertEquals(book.state.lastDay(), pulse.shown());
        loose.pass(6000, 500);
        assertFalse(pulse.tick(loose.clock.time(), 15_000).isEmpty());
    }

    @Test
    void restingStopsTimeAndTempoSpeedsItUp() {
        play(1);
        pulse.rest(true);
        play(5);
        assertEquals(0, book.state.lastDay());
        pulse.rest(false);
        play(2);
        assertEquals(2, book.state.lastDay());
        pulse.setTempo(4);
        play(2);
        assertTrue(book.state.lastDay() >= 9 && book.state.lastDay() <= 10, "Tag " + book.state.lastDay());
    }

    @Test
    void paceChangesAreKeptWithTheirReason() throws InterruptedException {
        play(1);
        for (int i = 0; i < 60; i++) {
            pulse.setPace("start", new Ledger.PaceChange("2027-01-01T12:00:00Z", "Tom", place().pace(), i, "Grund " + i));
        }
        restart();
        assertEquals(59, place().pace());
        List<Ledger.PaceChange> known = book.page("start").paces;
        assertEquals(50, known.size());
        assertEquals(new Ledger.PaceChange("2027-01-01T12:00:00Z", "Tom", 58, 59, "Grund 59"), known.getLast());
    }

    @Test
    void advancingDoesNotCountTheSameTimeTwice() {
        play(1);
        for (int i = 0; i < 3; i++) {
            pulse.advance(loose.clock.time());
        }
        assertEquals(3, book.state.lastDay());
        // Morgen ist der dritte Tag vorbei
        play(2);
        assertEquals(4, book.state.lastDay());
    }

    @Test
    void theWorldWinsButNeverLosesEverythingAtOnce() {
        play(1);
        int lost = place().buildings().getFirst().number();
        UUID dead = place().citizens().iterator().next().id();
        gone = List.of(lost);
        loose.die(dead);
        play(1);
        assertTrue(place().building(lost).isEmpty());
        assertTrue(place().citizen(dead).isEmpty());
        int left = place().buildings().size();
        gone = place().buildings().stream().map(Building::number).toList();
        play(1);
        assertTrue(place().buildings().size() >= left);
    }

    @Test
    void helpingShowsTheSameEvening() {
        play(8);
        Project project = place().project();
        assertNotNull(project);
        if (project.phase() == Project.Phase.BAU) {
            double before = pulse.realm().goals("start").stream().filter(goal -> goal.number() == project.number()).findFirst().orElseThrow()
                .share();
            var player = TestActors.named("Tom");
            if (new Hands(pulse.realm(), book.state.lastDay()).build("start", player, 2) > 0) {
                pulse.helped("start");
                assertTrue(book.page("start").shift.evening().stream().filter(goal -> goal.number() == project.number()).findFirst()
                    .orElseThrow().share() > before);
            }
        }
    }

    @Test
    void aBrokenFileIsKeptAndNeverFoundedAnew() throws IOException {
        play(3);
        ledger.save(book, true);
        ledger.close();
        Path file = folder.resolve("siedlung/stand.json");
        Files.writeString(file, Files.readString(file).substring(0, 300));
        Ledger again = new Ledger(folder.resolve("siedlung"), Logger.getAnonymousLogger());
        Ledger.Loaded loaded = again.load();
        assertNotNull(loaded.problem());
        assertNotNull(loaded.book(), "Der Stand vom Vortag gilt");
        Files.writeString(folder.resolve("siedlung/stand-vorher.json"), "kaputt");
        assertNull(again.load().book());
        assertTrue(again.load().blocked(), "auch beim nächsten Start");
        again.close();
    }
}
