package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Alles, was Bewohner von sich aus tun. Eine neue Handlung ist eine Zeile in einer der Listen, dazu nur bei Besonderem
 * eine kleine Klasse im Körper.
 */
public final class Deeds {

    public static final List<Deed> ALL = Stream.of(DangerDeeds.LIST, DailyDeeds.LIST, WorkDeeds.LIST, SocialDeeds.LIST,
            ChildDeeds.LIST, FestiveDeeds.LIST)
        .flatMap(List::stream).toList();
    private static final Map<String, Deed> BY_ID = new LinkedHashMap<>();

    static {
        for (Deed deed : ALL) {
            if (BY_ID.put(deed.id(), deed) != null) {
                throw new IllegalStateException("Handlung doppelt: " + deed.id());
            }
        }
    }

    private Deeds() {
    }

    /** Hätte er dort überhaupt etwas zu tun? Erspart die Suche nach Orten, die ihn nicht angehen. */
    public static boolean anyAt(Where where, Mind mind) {
        return ALL.stream().anyMatch(deed -> deed.where() == where && deed.suits(mind));
    }

    public static Optional<Deed> find(String id) {
        return Optional.ofNullable(BY_ID.get(id));
    }
}
