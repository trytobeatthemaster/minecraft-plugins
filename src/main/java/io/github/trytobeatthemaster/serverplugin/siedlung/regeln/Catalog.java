package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/** Alles, was gebaut werden kann. Mitgelieferte Bauten und Bauanleitungen von außen stehen gleichberechtigt darin. */
public final class Catalog {

    private final Map<String, Work> works = new LinkedHashMap<>();

    private Catalog(Collection<Work> works) {
        works.forEach(work -> this.works.put(work.id(), work));
    }

    public static Catalog standard() {
        return new Catalog(StandardWorks.ALL);
    }

    /** Mit einer Bauanleitung mehr. Gleiche Kennung ersetzt die vorhandene. */
    public Catalog with(Work work) {
        List<Work> more = new ArrayList<>(works.values());
        more.removeIf(known -> known.id().equals(work.id()));
        more.add(work);
        return new Catalog(more);
    }

    /** Nur was die Baustellen auch bauen können. Vorhaben des Entwurfs mit etwas anderem ruhen. */
    public Catalog only(Predicate<Work> known) {
        return new Catalog(works.values().stream().filter(known).toList());
    }

    public Optional<Work> find(String id) {
        return Optional.ofNullable(works.get(id));
    }

    public Collection<Work> all() {
        return List.copyOf(works.values());
    }

    List<Work> of(Craft craft) {
        return works.values().stream().filter(work -> work.craft() == craft).toList();
    }
}
