package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman.Order;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Ein kleines Bauwerk zum Ansehen, relativ zur Mitte des Bauplatzes. Nur für die Bilder.
 *
 * @param levels Höhe des Bodens je Spalte, wo gebaut wird. Darunter wird aufgefüllt
 */
public record Specimen(Map<Pos, String> blocks, Map<Pos, Integer> levels) {

    public static Optional<Specimen> of(Order order, Site site) {
        return new SmallDraftsman().draw(order, site).map(drawn -> {
            Map<Pos, Integer> levels = new HashMap<>();
            drawn.drawing().ground().forEach((pos, column) -> {
                if (column.fills()) {
                    levels.put(pos, column.level());
                }
            });
            return new Specimen(drawn.drawing().blocks(), levels);
        });
    }
}
