package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.FarLife;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Names;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Needs;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Hier steht jede Person im Speicher genau einmal. Gäbe es zwei {@link Mind} derselben Person, überschriebe der ältere Stand den
 * neueren. Wer zu einer Siedlung gehört, bleibt auch hier, wenn sein Villager nicht geladen ist. Nur im Haupt-Thread.
 */
public final class Minds {

    /** Woher Gedächtnisse kommen. Laden sieht immer, was vorher gespeichert wurde. */
    interface Shelf {
        CompletableFuture<Optional<Mind>> load(UUID id);

        void save(Mind mind);
    }

    private final MindStore.World shared;
    private final Shelf shelf;
    private final Chronicle chronicle;
    private final Executor main;
    private final Supplier<UUID> ids;
    private final Map<UUID, Mind> here = new LinkedHashMap<>();
    /** Ihr Villager ist geladen und lebt auf */
    private final Set<UUID> awake = new HashSet<>();
    /** Bürger und ihre Siedlung */
    private final Map<UUID, String> citizens = new LinkedHashMap<>();
    private final Map<UUID, CompletableFuture<Optional<Mind>>> coming = new HashMap<>();

    /** @param main führt im Haupt-Thread aus */
    Minds(MindStore.World shared, Shelf shelf, Chronicle chronicle, Executor main) {
        this(shared, shelf, chronicle, main, UUID::randomUUID);
    }

    /** @param ids Kennungen für neue Leute, im Test immer dieselben */
    Minds(MindStore.World shared, Shelf shelf, Chronicle chronicle, Executor main, Supplier<UUID> ids) {
        this.shared = shared;
        this.shelf = shelf;
        this.chronicle = chronicle;
        this.main = main;
        this.ids = ids;
    }

    /** null, wenn gerade niemand diese Person braucht. */
    public Mind get(UUID id) {
        return here.get(id);
    }

    // ------------------------------------------------------------ Bewohner

    /** Kommt im Haupt-Thread an. Leer, wenn es noch keine Datei gibt. Behalten wird nur, wer danach aufwacht oder Bürger ist. */
    CompletableFuture<Optional<Mind>> fetch(UUID id) {
        Mind known = here.get(id);
        if (known != null) {
            return CompletableFuture.completedFuture(Optional.of(known));
        }
        CompletableFuture<Optional<Mind>> waiting = coming.get(id);
        if (waiting != null) {
            return waiting;
        }
        CompletableFuture<Optional<Mind>> arrival = new CompletableFuture<>();
        coming.put(id, arrival);
        shelf.load(id).whenComplete((found, problem) -> main.execute(() -> {
            coming.remove(id);
            if (problem != null) {
                arrival.completeExceptionally(problem);
                return;
            }
            found.ifPresent(mind -> here.putIfAbsent(id, mind));
            arrival.complete(Optional.ofNullable(here.get(id)));
            tidy(id);
        }));
        return arrival;
    }

    void wake(Mind mind) {
        Mind known = here.putIfAbsent(mind.id(), mind);
        if (known != null && known != mind) {
            throw new IllegalStateException("Zwei Gedächtnisse für " + mind.title());
        }
        awake.add(mind.id());
    }

    /** Sein Villager ist nicht mehr da. */
    void sleep(Mind mind) {
        shelf.save(mind);
        awake.remove(mind.id());
        tidy(mind.id());
    }

    /** Er ist tot. */
    void forget(UUID id) {
        awake.remove(id);
        citizens.remove(id);
        here.remove(id);
    }

    private void tidy(UUID id) {
        if (!awake.contains(id) && !citizens.containsKey(id)) {
            here.remove(id);
        }
    }

    /** Ein neuer Mensch, mit Eltern erbt er von beiden. */
    Mind create(UUID id, Mind mother, Mind father) {
        boolean female = Dice.roll(id, "frau", 0) < 0.5;
        // Bei hundert und mehr Bewohnern wiederholen sich Namen, dann unterscheidet sie die Kennung
        String name = Names.pick(id, female, new HashSet<>(usedNames()));
        String key = name.toLowerCase(Locale.ROOT);
        for (int i = 2; shared.keys.containsKey(key); i++) {
            key = name.toLowerCase(Locale.ROOT) + "-" + i;
        }
        shared.keys.put(key, id);
        if (mother == null || father == null) {
            return new Mind(id, key, name, female, Traits.of(id));
        }
        Mind child = new Mind(id, key, name, female, Traits.child(mother.traits(), father.traits(), id));
        chronicle.born(child, mother, father);
        return child;
    }

    private List<String> usedNames() {
        // Namen von Toten werden wieder frei, ihre lesbare Kennung bleibt für die Erinnerungen an sie
        return shared.keys.entrySet().stream().filter(entry -> !dead(entry.getValue())).map(entry -> spoken(entry.getKey())).toList();
    }

    /** Aus der Kennung "berta-2" wird wieder "Berta". */
    private static String spoken(String key) {
        String name = key.replaceFirst("-\\d+$", "");
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    }

    /** null, wenn es nie jemanden mit dieser Kennung gab. */
    String nameOf(UUID id) {
        Mind mind = here.get(id);
        return mind != null ? mind.name() : shared.keys.entrySet().stream().filter(entry -> entry.getValue().equals(id))
            .map(entry -> spoken(entry.getKey())).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- Bürger

    /**
     * Ab jetzt ist er Bürger und bleibt im Speicher.
     *
     * @return sein Gedächtnis, leer wenn er tot ist oder keine Datei mehr hat. Dann ist er auch kein Bürger
     */
    public CompletableFuture<Optional<Mind>> keep(UUID id, String town) {
        if (dead(id)) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        citizens.put(id, town);
        return fetch(id).thenApply(found -> {
            if (found.isEmpty()) {
                citizens.remove(id);
            }
            return found;
        });
    }

    /** Kein Bürger mehr. */
    public void release(UUID id) {
        Mind mind = here.get(id);
        if (citizens.remove(id) != null && mind != null) {
            shelf.save(mind);
            tidy(id);
        }
    }

    public boolean isCitizen(UUID id) {
        return id != null && citizens.containsKey(id);
    }

    public boolean dead(UUID id) {
        return shared.dead.containsKey(id);
    }

    /** Jemand von auswärts. Seinen Villager bringt die Siedlung mit, sobald ihn jemand sehen kann. */
    public Mind newcomer(boolean adult, String town) {
        return settle(create(ids.get(), null, null), adult, town);
    }

    /** Ein Kind zweier Bürger. */
    public Mind child(Mind mother, Mind father, String town) {
        return settle(create(ids.get(), mother, father), false, town);
    }

    private Mind settle(Mind mind, boolean adult, String town) {
        mind.observe("none", adult, null);
        here.put(mind.id(), mind);
        citizens.put(mind.id(), town);
        shelf.save(mind);
        return mind;
    }

    /** Nach jedem gerechneten Tag: Die Rechnung und die Erinnerungen daran sollen denselben Stand haben. */
    public void saveCitizens() {
        citizens.keySet().stream().map(here::get).filter(Objects::nonNull).forEach(shelf::save);
    }

    /**
     * Auch wer nicht geladen ist, isst, redet und schläft. Jeden Tick aufrufen, jeder kommt alle {@code every} Ticks dran.
     *
     * @param villageTime Dorfzeit
     * @param dayTime     Tageszeit
     */
    void live(long now, int every, long villageTime, int dayTime) {
        int index = 0;
        for (Map.Entry<UUID, String> citizen : citizens.entrySet()) {
            Mind mind = here.get(citizen.getKey());
            index++;
            if (mind != null && !awake.contains(mind.id()) && (now + index * 7L) % every == 0) {
                mind.pass(villageTime, Section.at(dayTime) == Section.NACHT ? Needs.Lodging.ASLEEP : Needs.Lodging.OUTDOORS);
                List<Mind> neighbors = citizens.entrySet().stream()
                    .filter(other -> !other.getKey().equals(mind.id()) && other.getValue().equals(citizen.getValue()))
                    .map(other -> here.get(other.getKey())).filter(Objects::nonNull).toList();
                FarLife.step(mind, neighbors, villageTime, dayTime, chronicle::told);
            }
        }
    }
}
