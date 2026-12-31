package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import java.util.Optional;

/**
 * Wie ein Bau dasteht.
 *
 * @param stage 0, solange dort noch nichts ist
 * @param ruin  verfallen
 */
record Look(int stage, boolean ruin) {

    static final Look NOTHING = new Look(0, false);

    /** Was als Nächstes entstehen soll und bis zu welchem Anteil. */
    record Wish(Look look, double share) {
    }

    private boolean beyond(Look other) {
        return stage > other.stage || stage == other.stage && other.ruin && !ruin;
    }

    /**
     * Vergleicht Soll und Ist. Zurückgebaut wird nie, auch wenn das Soll nach einem Absturz kleiner ist als das, was schon steht: Die
     * Rechnung holt das wieder ein.
     *
     * @return leer, wenn nichts zu tun ist
     */
    Optional<Wish> toward(Goal goal) {
        Look settled = goal.stage() == 0 ? NOTHING : new Look(goal.stage(), goal.ruin());
        if (settled.beyond(this)) {
            // Erst aufholen, was laut Rechnung längst steht
            return Optional.of(new Wish(settled, 1));
        }
        Look next = new Look(goal.next(), false);
        return goal.underway() && next.beyond(this) ? Optional.of(new Wish(next, goal.share())) : Optional.empty();
    }
}
