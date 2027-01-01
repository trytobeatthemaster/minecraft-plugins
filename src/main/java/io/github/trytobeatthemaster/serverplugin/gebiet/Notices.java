package io.github.trytobeatthemaster.serverplugin.gebiet;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** Kurze Hinweise in der Aktionsleiste. Wer weiterklickt, liest sie nur alle paar Sekunden. */
final class Notices {

    static final String BUILD = "Hier ist noch Wildnis. Bauen könnt ihr, sobald der Weg offen ist.";
    static final String TOUCH = "Das bleibt noch, wie es ist, bis der Weg hierher offen ist.";
    static final String ANIMAL = "Die Tiere hier bleiben wild, bis der Weg offen ist.";
    static final String SITE = "Hier wird noch gebaut. Weiter geht es, sobald der Weg offen ist.";
    static final String VEHICLE = "Das lässt du lieber stehen, es gehört dir nicht.";
    static final String PORTAL = "Auf der anderen Seite liegt noch Wildnis, dort hält kein Tor.";
    static final String CHEST = "Die Kiste nebenan bleibt noch zu, bis der Weg offen ist. Stell deine einzeln.";

    private static final long PAUSE_MILLIS = 4000;

    private final Map<UUID, Long> last = new HashMap<>();

    void tell(Player player, String text) {
        long now = System.currentTimeMillis();
        Long before = last.get(player.getUniqueId());
        if (before == null || now - before >= PAUSE_MILLIS) {
            last.put(player.getUniqueId(), now);
            player.sendActionBar(Component.text(text, NamedTextColor.AQUA));
        }
    }

    void forget(Player player) {
        last.remove(player.getUniqueId());
    }
}
