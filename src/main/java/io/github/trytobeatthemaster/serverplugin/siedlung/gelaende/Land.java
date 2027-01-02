package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Die fertige Karte bleibt unverändert. Nur die Platzvergabe braucht eine eigene Kopie. */
public final class Land {
    private final Terrain terrain;
    private final Plots plots;
    private final Chart chart;
    private final int x;
    private final int z;

    Land(Terrain terrain, Plots plots) {
        this.terrain = terrain;
        this.plots = plots.copy();
        chart = plots.chart().orElseThrow();
        x = chart.survey().layout().bellX();
        z = chart.survey().layout().bellZ();
    }

    public Terrain terrain() {
        return terrain;
    }

    public boolean known(int east, int south) {
        return chart.field().knows(x + east, z + south);
    }

    public boolean road(int east, int south) {
        return chart.isWay(x + east, z + south);
    }

    public Optional<Area> lot(int id) {
        return chart.fit(id).filter(Fit::works).map(fit -> fit.area().moved(-x, -z));
    }

    public Optional<Area> building(int number) {
        return Optional.ofNullable(plots.allotment().parcels.get(number)).map(parcel -> Plots.area(parcel).moved(-x, -z));
    }

    /** Beide neuen Vorhaben müssen nebeneinander passen. Die Probe vergibt keinen echten Platz. */
    public Predicate<Goal> trial() {
        return new Predicate<>() {
            private Plots trial = plots;

            @Override
            public boolean test(Goal goal) {
                Plots attempt = trial.copy();
                Area area = attempt.parcel(goal).map(Plots::area).orElse(null);
                if (area == null || trial.isGiven(area) || chart.survey().layout().reserved().stream().anyMatch(area::meets)) {
                    return false;
                }
                trial = attempt;
                return true;
            }
        };
    }

    public List<Area> homes() {
        Mask built = chart.survey().homes().built();
        BitSet open = (BitSet) built.bits().clone();
        List<Area> homes = new ArrayList<>();
        for (int first = open.nextSetBit(0); first >= 0; first = open.nextSetBit(first)) {
            BitSet group = Homes.group(open, built, first);
            int left = built.x(first), right = left, top = built.z(first), bottom = top;
            for (int at = group.nextSetBit(first); at >= 0; at = group.nextSetBit(at + 1)) {
                left = Math.min(left, built.x(at));
                right = Math.max(right, built.x(at));
                top = Math.min(top, built.z(at));
                bottom = Math.max(bottom, built.z(at));
            }
            homes.add(new Area(left - x, top - z, right - x, bottom - z));
        }
        return List.copyOf(homes);
    }
}
