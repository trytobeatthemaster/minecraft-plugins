package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Platzhalter, bis die Baustellen zusammengeführt sind: merkt sich nur, was stehen soll, und verändert keinen Block. Damit lassen sich
 * Takt, Leute und Lager schon ausprobieren.
 */
public final class Unbuilt implements Works {

    private final Map<String, Map<Integer, Goal>> aimed = new HashMap<>();

    @Override
    public void aim(Town town, List<Goal> goals) {
        Map<Integer, Goal> known = aimed.computeIfAbsent(town.id(), id -> new HashMap<>());
        goals.forEach(goal -> known.put(goal.number(), goal));
    }

    @Override
    public Set<Integer> standing(Town town) {
        return Set.copyOf(aimed.getOrDefault(town.id(), Map.of()).keySet());
    }

    @Override
    public Optional<Rooms> rooms(Town town, int building) {
        return Optional.empty();
    }

    @Override
    public List<Site> sites(Town town) {
        return aimed.getOrDefault(town.id(), Map.of()).values().stream().filter(Goal::underway)
            .map(goal -> new Site(goal.number(), goal.share() > 0 ? State.BAUT : State.SAMMELT, goal.share(), 0))
            .collect(Collectors.toList());
    }

    @Override
    public boolean takeBack(Town town, int building) {
        return aimed.getOrDefault(town.id(), Map.of()).remove(building) != null;
    }
}
