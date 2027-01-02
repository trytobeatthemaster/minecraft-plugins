package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Was der Stadtentwurf einem Ort mitgibt: Vorhaben und Bauplätze. Er sagt, was und wo, nie wann. Das entscheidet der Rat.
 *
 * @param version Laufende Nummer für alte Nachtragsdateien. Grundfassung plus Nachträge. 0 ist ein Ort ohne Entwurf
 */
public record TownPlan(int version, List<Intent> intents, List<Lot> lots, int amendments) {

    public TownPlan(int version, List<Intent> intents, List<Lot> lots) {
        this(version, intents, lots, 0);
    }

    public int base() {
        return version - amendments;
    }

    public static final TownPlan NONE = new TownPlan(0, List.of(), List.of());

    public TownPlan {
        intents = List.copyOf(intents);
        lots = List.copyOf(lots);
    }

    /** Eine neue Fassung. Was schon steht oder gebaut wird, behält Vorhaben und Bauplatz, auch wenn sie es vergisst. */
    TownPlan replacedBy(TownPlan next, Set<String> begunIntents, Set<Integer> usedLots) {
        List<Intent> kept = intents.stream().filter(intent -> begunIntents.contains(intent.id())).toList();
        Set<String> known = kept.stream().map(Intent::id).collect(Collectors.toSet());
        List<Intent> all = new ArrayList<>(kept);
        for (Intent intent : next.intents) {
            if (!known.contains(intent.id())) {
                all.add(intent);
            } else if (kept.stream().anyMatch(old -> old.id().equals(intent.id()) && old.sameWork(intent))) {
                // Angefangenes darf mehr oder weniger werden, aber nichts anderes
                all.replaceAll(old -> old.id().equals(intent.id()) ? intent : old);
            }
        }
        List<Lot> used = lots.stream().filter(lot -> usedLots.contains(lot.id())).toList();
        List<Lot> ground = new ArrayList<>(used);
        next.lots.stream().filter(lot -> used.stream().noneMatch(old -> old.id() == lot.id() || old.meets(lot)))
            .forEach(ground::add);
        return new TownPlan(next.version, all, ground, next.amendments);
    }
}
