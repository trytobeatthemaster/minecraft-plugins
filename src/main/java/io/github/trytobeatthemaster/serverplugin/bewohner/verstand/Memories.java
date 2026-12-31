package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Gedächtnis. Voll ist es bei 40, dann fällt die schwächste Erinnerung heraus. */
public final class Memories {

    static final int LIMIT = 40;
    private static final double FORGOTTEN = 5;
    private static final int KNOWN_LIMIT = 150;

    private List<Memory> list = new ArrayList<>();
    /** Schon einmal gehörte Vorfälle, auch wenn die Erinnerung zusammengelegt oder verblasst ist */
    private Set<Long> known = new LinkedHashSet<>();

    /** false, wenn er von diesem Vorfall schon wusste. */
    boolean add(Memory memory, long now) {
        if (!known.add(memory.incident())) {
            return false;
        }
        if (known.size() > KNOWN_LIMIT) {
            known.remove(known.iterator().next());
        }
        for (int i = 0; i < list.size(); i++) {
            Memory old = list.get(i);
            if (old.topic() == memory.topic() && Objects.equals(old.who(), memory.who()) && old.hearsay() == 0
                && memory.hearsay() == 0 && old.time() / VillageClock.DAY == memory.time() / VillageClock.DAY) {
                list.set(i, old.again(memory));
                return true;
            }
        }
        list.add(memory);
        prune(now);
        if (list.size() > LIMIT) {
            list.remove(list.stream().min(Comparator.comparingDouble(entry -> entry.strength(now))).orElseThrow());
        }
        return true;
    }

    /** Nimmt Bösem mit dieser Person die Hälfte der Kraft. Liefert, wie viel vorher höchstens da war. */
    double soften(UUID who, long now, String note) {
        double strongest = 0;
        for (int i = 0; i < list.size(); i++) {
            Memory memory = list.get(i);
            if (memory.topic().reason() == BondReason.SCHADEN && who.equals(memory.who()) && !memory.note().equals(note)) {
                strongest = Math.max(strongest, memory.strength(now));
                list.set(i, memory.softened(note));
            }
        }
        return strongest;
    }

    /** Vergisst Todesfälle, die keine sind. */
    void unmourn(Predicate<UUID> alive) {
        list.removeIf(memory -> (memory.topic() == Topic.TOD || memory.topic() == Topic.TOETUNG) && memory.whom() != null
            && alive.test(memory.whom()));
    }

    public boolean knows(long incident) {
        return known.contains(incident);
    }

    void prune(long now) {
        list.removeIf(memory -> memory.strength(now) < FORGOTTEN);
    }

    public List<Memory> all() {
        return List.copyOf(list);
    }

    public Optional<Memory> strongest(long now, Predicate<Memory> filter) {
        return list.stream().filter(filter).max(Comparator.comparingDouble(memory -> memory.strength(now)));
    }

    /** Stärkste Erinnerung an dieses Thema mit dieser Person, 0 ohne. about null: egal mit wem. */
    public double strength(Topic topic, UUID about, long now) {
        return strongest(now, memory -> memory.topic() == topic
            && (about == null || about.equals(memory.who()) || about.equals(memory.whom())))
            .map(memory -> memory.strength(now)).orElse(0.0);
    }

    /** Nach dem Laden: Themen, die es nicht mehr gibt, kommen als null an. */
    void repair() {
        list = list == null ? new ArrayList<>() : new ArrayList<>(list);
        list.removeIf(memory -> memory == null || memory.topic() == null);
        known = known == null ? new LinkedHashSet<>() : new LinkedHashSet<>(known);
        known.remove(null);
    }
}
