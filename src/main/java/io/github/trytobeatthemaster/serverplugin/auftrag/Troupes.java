package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Verzeichnis aller Figuren. Pakete melden ihre Truppe beim Start an, Auftraggeber finden sie hier. */
public final class Troupes {

    private final List<Troupe> troupes = new ArrayList<>();

    public void register(Troupe troupe) {
        troupes.add(troupe);
    }

    /** null, wenn es sie nicht gibt oder sie nicht geladen ist. */
    public Performer find(String id) {
        return all().stream().filter(performer -> performer.sheet().id().equalsIgnoreCase(id)).findFirst().orElse(null);
    }

    /** Die Nächsten zuerst. */
    public List<Performer> near(Spot spot, double radius) {
        return all().stream().filter(performer -> performer.sheet().spot().distance(spot) <= radius)
            .sorted(Comparator.comparingDouble(performer -> performer.sheet().spot().distance(spot))).toList();
    }

    private List<Performer> all() {
        return troupes.stream().flatMap(troupe -> troupe.performers().stream()).toList();
    }
}
