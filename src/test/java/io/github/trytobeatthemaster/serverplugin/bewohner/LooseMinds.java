package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import io.github.trytobeatthemaster.serverplugin.siedlung.leute.Townspeople;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

/** Echte Bewohner auf der Platte, nur ohne Villager. Für Tests anderer Pakete. */
public final class LooseMinds {

    private final MindStore store;
    private final MindStore.World shared;
    public final VillageClock clock;
    public final Minds minds;
    public final Townspeople people;
    private long tick;

    public LooseMinds(Path folder, long seed) {
        store = new MindStore(folder, Logger.getAnonymousLogger());
        shared = store.world();
        clock = new VillageClock(shared.time);
        Chronicle chronicle = new Chronicle(clock, shared.nextIncident, shared.runs);
        minds = new Minds(shared, store, chronicle, Runnable::run, () ->
            // Zählt über Neustarts weiter, die Liste der Namen steht in der Datei
            UUID.nameUUIDFromBytes((seed + "-" + shared.keys.size()).getBytes()));
        people = new Townspeople(minds, chronicle, clock, () -> new Point(0, 64, 0));
    }

    /** So viel Dorfzeit vergeht, niemand ist geladen. */
    public void pass(int ticks, int every) {
        for (int i = 0; i < ticks; i += every) {
            clock.slept(every);
            minds.live(tick++, 1, clock.time(), (int) (clock.time() % VillageClock.DAY));
        }
    }

    public void die(UUID who) {
        minds.forget(who);
        shared.dead.put(who, 1L);
    }

    public void close() {
        shared.time = clock.time();
        minds.saveCitizens();
        store.save(shared);
        store.close();
    }
}
