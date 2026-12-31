package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

/** Klatsch: welche Neuigkeit jemand erzählt. */
public final class Gossip {

    private static final int EXAGGERATES_FROM = 2;

    private Gossip() {
    }

    /** Höchstens eine, die der andere noch nicht kennt. Misstrauische erzählen eher Schlechtes, gesellige Schönes. */
    public static Optional<Memory> pick(Mind teller, Mind listener, long now) {
        return teller.memories().all().stream()
            .filter(memory -> memory.isNews(now) && !listener.memories().knows(memory.incident()))
            // Sein eigenes Erlebnis braucht man niemandem zu erzählen
            .filter(memory -> !listener.id().equals(memory.whom()) && !listener.id().equals(memory.who()))
            .max(Comparator.comparingDouble(memory -> memory.strength(now) + taste(teller, memory)));
    }

    private static double taste(Mind teller, Memory memory) {
        UUID who = memory.who();
        boolean dislikes = who != null && teller.bonds().value(who) < 0;
        return memory.topic().bad() ? (dislikes ? 20 : 0) : 5 * teller.traits().get(Trait.GESELLIG);
    }

    /** Stille Post: Wer albern ist, übertreibt im Wortlaut. Die gemerkte Tatsache bleibt richtig. */
    public static boolean exaggerates(Mind teller, Memory memory) {
        return memory.hearsay() >= EXAGGERATES_FROM && teller.traits().get(Trait.ALBERN) > 0;
    }
}
