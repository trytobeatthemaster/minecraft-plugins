package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Entscheidung samt Begründung.
 *
 * @param place     wohin
 * @param partner   mit wem, bei einem Treffen die Person, die eingeladen wird, sonst null
 * @param gathering das Treffen, sobald es eins gibt, sonst null
 */
public record Choice(Deed deed, Point place, UUID partner, Gathering gathering, double score, List<Reason> reasons) {

    private static final int SHOWN = 4;

    /** Ein Beitrag zur Punktzahl. */
    public record Reason(String name, double points) {
    }

    Choice in(Gathering joined) {
        return new Choice(deed, joined.place(), partner, joined, score, reasons);
    }

    /** Zum Beispiel "Hunger 41, Plan 30, Weg -6". */
    public String why() {
        return reasons.stream().filter(reason -> Math.round(reason.points()) != 0)
            .sorted(Comparator.comparingDouble(reason -> -Math.abs(reason.points()))).limit(SHOWN)
            .map(reason -> reason.name() + " " + Math.round(reason.points())).collect(Collectors.joining(", "));
    }
}
