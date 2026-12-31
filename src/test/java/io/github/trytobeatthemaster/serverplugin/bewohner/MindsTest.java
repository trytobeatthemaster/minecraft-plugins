package io.github.trytobeatthemaster.serverplugin.bewohner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.BondReason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Zu jeder Person gibt es im Speicher genau ein Gedächtnis, egal wer wann nach ihr fragt. */
class MindsTest {

    @TempDir
    private Path folder;
    /** Spielt den Haupt-Thread nach */
    private final LinkedBlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
    private MindStore store;
    private MindStore.World shared;
    private Chronicle chronicle;
    private Minds minds;

    @BeforeEach
    void start() {
        store = new MindStore(folder, Logger.getAnonymousLogger());
        shared = store.world();
        chronicle = new Chronicle(new VillageClock(shared.time), shared.nextIncident, shared.runs);
        minds = new Minds(shared, store, chronicle, main::add);
    }

    @AfterEach
    void stop() {
        store.close();
    }

    private void restart() {
        store.save(shared);
        store.close();
        start();
    }

    private <T> T arrived(CompletableFuture<T> future) throws InterruptedException {
        while (!future.isDone()) {
            Runnable task = main.poll(5, TimeUnit.SECONDS);
            assertTrue(task != null, "Es kommt nichts an");
            task.run();
        }
        return future.join();
    }

    @Test
    void everyoneGetsTheSameObject() throws InterruptedException {
        UUID id = minds.newcomer(true, "hafen").id();
        restart();
        // Der Villager lädt gerade, da fragt auch die Siedlung nach ihm
        CompletableFuture<Optional<Mind>> villager = minds.fetch(id);
        CompletableFuture<Optional<Mind>> town = minds.keep(id, "hafen");
        Mind mind = arrived(villager).orElseThrow();
        assertSame(mind, arrived(town).orElseThrow());
        assertSame(mind, minds.get(id));
        minds.wake(mind);
        assertSame(mind, arrived(minds.fetch(id)).orElseThrow());
    }

    @Test
    void aCitizenIsTheSamePersonAfterFiftyLoads() throws InterruptedException {
        Mind mind = minds.newcomer(true, "hafen");
        UUID friend = minds.newcomer(true, "hafen").id();
        for (int i = 0; i < 50; i++) {
            Mind loaded = arrived(minds.fetch(mind.id())).orElseThrow();
            assertSame(mind, loaded);
            minds.wake(loaded);
            minds.sleep(loaded);
            // Während niemand da ist, rechnet die Siedlung weiter
            chronicle.between(mind, minds.get(friend), 0.5, BondReason.RAT);
        }
        assertEquals(20, mind.bonds().value(friend), "Die Tagesgrenze gilt auch hier");
        minds.saveCitizens();
        restart();
        Mind again = arrived(minds.keep(mind.id(), "hafen")).orElseThrow();
        assertNotSame(mind, again);
        assertEquals(mind.title() + mind.key() + 20.0, again.title() + again.key() + again.bonds().value(friend));
    }

    @Test
    void othersLeaveMemoryWithTheirVillager() throws InterruptedException {
        Mind mind = minds.create(UUID.randomUUID(), null, null);
        minds.wake(mind);
        mind.employ("Bäckerin");
        minds.sleep(mind);
        assertNull(minds.get(mind.id()));
        assertEquals(mind.name() + ", Bäckerin", arrived(minds.fetch(mind.id())).orElseThrow().title());
        assertNull(minds.get(mind.id()), "Niemand hat ihn genommen");
    }

    @Test
    void leavingTownForgetsOnlySleepers() {
        Mind mind = minds.newcomer(true, "hafen");
        minds.wake(mind);
        minds.release(mind.id());
        assertSame(mind, minds.get(mind.id()));
        assertFalse(minds.isCitizen(mind.id()));
        minds.sleep(mind);
        assertNull(minds.get(mind.id()));
    }

    @Test
    void theDeadAndTheUnknownAreNoCitizens() throws InterruptedException {
        Mind mind = minds.newcomer(true, "hafen");
        minds.forget(mind.id());
        shared.dead.put(mind.id(), 1L);
        assertTrue(arrived(minds.keep(mind.id(), "hafen")).isEmpty());
        UUID nobody = UUID.randomUUID();
        assertTrue(arrived(minds.keep(nobody, "hafen")).isEmpty());
        assertFalse(minds.isCitizen(mind.id()) || minds.isCitizen(nobody));
    }

    @Test
    void aSecondMindIsRefused() {
        Mind mind = minds.newcomer(true, "hafen");
        assertThrows(IllegalStateException.class, () -> minds.wake(new Mind(mind.id(), "x", "X", true, mind.traits())));
    }

    @Test
    void lifeGoesOnWithoutAVillager() {
        Mind mind = minds.newcomer(true, "hafen");
        minds.live(0, 1, 0, 2000);
        double before = mind.needs().average();
        minds.live(0, 1, VillageClock.DAY / 4, 2000);
        assertTrue(mind.needs().average() != before);
        assertEquals(VillageClock.DAY / 4, mind.passedAt());
    }
}
