package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

/** Grobe Rechnung für Bewohner, denen gerade niemand zusehen kann: Sie werden satt, reden und schlafen trotzdem. */
public final class FarLife {

    private static final double CARES_BELOW = 45;
    private static final double GOSSIP_CHANCE = 0.2;

    private FarLife() {
    }

    /**
     * Alle halbe Minute.
     *
     * @param neighbors andere aus demselben Dorf
     * @param time      Tageszeit
     * @param tell      erzählt dem ersten, was der zweite weiß
     */
    public static void step(Mind mind, List<Mind> neighbors, long now, int time, BiConsumer<Mind, Mind> tell) {
        if (Section.at(time) == Section.NACHT) {
            return;
        }
        Need worst = mind.needs().worst();
        if (mind.needs().get(worst) < CARES_BELOW) {
            Optional<Deed> remedy = Deeds.ALL.stream().filter(deed -> deed.feeds().getOrDefault(worst, 0) > 0)
                .max(Comparator.comparingInt(deed -> deed.feeds().get(worst)));
            remedy.ifPresent(mind::enjoyed);
        }
        if (!neighbors.isEmpty() && Dice.roll(mind.id(), "klatsch", now) < GOSSIP_CHANCE) {
            Mind other = neighbors.get((int) (Dice.roll(mind.id(), "nachbar", now) * neighbors.size()));
            tell.accept(other, mind);
        }
    }
}
