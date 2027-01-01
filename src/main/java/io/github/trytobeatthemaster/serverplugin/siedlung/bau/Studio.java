package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Street;
import io.github.trytobeatthemaster.serverplugin.hausbau.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman.Order;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Alle Zeichner zusammen. Rechnet im Hintergrund. */
final class Studio {

    private final HouseDraftsman houses;
    private final SmallDraftsman small = new SmallDraftsman();
    private final List<Draftsman> others;

    /** @param others etwa für Wege und Laternen. Sie haben Vorrang */
    Studio(Catalog catalog, List<Draftsman> others) {
        houses = new HouseDraftsman(catalog);
        this.others = List.copyOf(others);
    }

    boolean draws(String work) {
        return other(work).isPresent() || small.draws(work) || houses.draws(work);
    }

    private Optional<Draftsman> other(String work) {
        return others.stream().filter(draftsman -> draftsman.draws(work)).findFirst();
    }

    /** Wege laufen über Gebautes hinweg, alles andere braucht unberührten Boden. */
    boolean needsVirginSoil(String work) {
        return other(work).isEmpty();
    }

    long choose(Order order, Backup before, List<Street.Front> neighbours) {
        return other(order.work()).isEmpty() && !small.draws(order.work()) ? houses.choose(order, site(order, before), neighbours) : order.seed();
    }

    /** Fällt diesem neuen Haus ein Pokerraum zu? Nur einmal fragen, vor dem ersten Spatenstich und mit dem gewählten Seed. */
    boolean wantsDen(Order order, Backup before) {
        return other(order.work()).isEmpty() && !small.draws(order.work()) && houses.wantsDen(order, site(order, before));
    }

    Optional<Drawn> draw(Order order, Backup before) {
        Optional<Draftsman> other = other(order.work());
        if (other.isPresent()) {
            return other.get().draw(order, before).map(plan -> new Drawn(Drawing.of(plan), Furnishing.NONE, null));
        }
        Map<Pos, String> cover = Terrain.cover(before, new Tract(order.parcel()));
        return (small.draws(order.work()) ? small.draw(order, site(order, before)) : houses.draw(order, site(order, before)))
            .map(drawn -> drawn.drawing(drawn.drawing().covering(cover)));
    }

    /** Siehe {@link Draftsman#replaces}. */
    Map<Pos, String> replaces(Order order) {
        return other(order.work()).map(draftsman -> draftsman.replaces(order)).orElse(Map.of());
    }

    private static Site site(Order order, Backup before) {
        return Terrain.site(before, new Tract(order.parcel()));
    }
}
