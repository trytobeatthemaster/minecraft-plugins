package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Platzhalter, bis Gelände und Baustellen zusammengeführt sind: merkt sich nur, was stehen soll, und verändert keinen Block. Damit lassen
 * sich Takt, Leute und Lager schon ausprobieren.
 */
public final class Unbuilt implements Survey, Works {

    private static final int WIDTH = 9;
    private static final Terrain MEADOW = new Terrain() {
        @Override
        public int height(int x, int z) {
            return 0;
        }

        @Override
        public Ground ground(int x, int z) {
            return Ground.WIESE;
        }

        @Override
        public boolean closed(int x, int z) {
            return false;
        }

        @Override
        public boolean snowy() {
            return true;
        }

        @Override
        public boolean castle() {
            return false;
        }
    };

    private final Map<String, Map<Integer, Goal>> aimed = new HashMap<>();

    @Override
    public Terrain terrain(Town town) {
        return MEADOW;
    }

    @Override
    public Optional<Parcel> parcel(Town town, Goal goal) {
        return goal.x() == 0 && goal.z() == 0 ? Optional.empty()
            : Optional.of(new Parcel(goal.number(), town.worldX(goal.x()), town.worldZ(goal.z()), WIDTH, WIDTH, Side.SOUTH, 64, List.of()));
    }

    @Override
    public void open(Town town, Drafts.Plan plan) {
    }

    @Override
    public CompletableFuture<Void> prepare(Town town) {
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public boolean isReady(Town town) {
        return true;
    }

    @Override
    public List<String> problems(Town town) {
        return List.of("Gebaut wird noch nicht, der Ort besteht nur auf dem Papier");
    }

    @Override
    public List<Goal> withPaths(Town town, List<Goal> goals) {
        return goals;
    }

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
