package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Von einem Spieler hat das Beißpaket nach ein paar Bissen für Minuten genug. So besiegt es niemanden, der nur dasteht. */
final class Appetite {

    static final int MAX_BITES = 4;
    static final int SATED_TICKS = 5 * 60 * 20;

    private final Map<UUID, Integer> bites = new HashMap<>();
    private final Cooldowns<UUID> sated = new Cooldowns<>();

    boolean wants(UUID player, int now) {
        return sated.ready(player, now);
    }

    void bite(UUID player, int now) {
        if (bites.merge(player, 1, Integer::sum) >= MAX_BITES) {
            bites.remove(player);
            sated.block(player, now, SATED_TICKS);
        }
    }

    /** Wer zuschlägt, macht wieder Appetit. */
    void provoke(UUID player, int now) {
        sated.block(player, now, 0);
    }
}
