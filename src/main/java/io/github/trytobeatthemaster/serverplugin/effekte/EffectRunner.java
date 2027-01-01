package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Lässt alle Effekte laufen und begrenzt, wie viele es gleichzeitig sind. */
final class EffectRunner {

    static final int MAX_PER_OWNER = 20;
    private static final int MAX_TOTAL = 40;
    private static final int AUDIENCE_CHECK_TICKS = 40;
    private static final double AUDIENCE_RANGE = 160;

    private static final class Running {
        final Effect effect;
        final UUID owner;
        final boolean show;
        int age;

        Running(Effect effect, UUID owner, boolean show) {
            this.effect = effect;
            this.owner = owner;
            this.show = show;
        }
    }

    private final Plugin plugin;
    private final List<Running> running = new ArrayList<>();

    EffectRunner(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    /** Grund, warum gerade keine weitere Show geht, oder null. */
    String refusal(UUID owner) {
        List<Running> shows = running.stream().filter(entry -> entry.show).toList();
        if (shows.stream().filter(entry -> entry.owner.equals(owner)).count() >= MAX_PER_OWNER) {
            return "Du hast schon " + MAX_PER_OWNER + " Shows laufen. Mit /effekt stop beendest du sie.";
        }
        return shows.size() >= MAX_TOTAL ? "Gerade laufen schon zu viele Shows. Warte kurz." : null;
    }

    void show(Effect effect, UUID owner) {
        running.add(new Running(effect, owner, true));
    }

    /** Kleiner Effekt, der nicht als Show zählt. */
    void shot(Effect effect, UUID owner) {
        running.add(new Running(effect, owner, false));
    }

    /** owner null beendet alles. Liefert, wie viele Shows beendet wurden. */
    int stop(UUID owner) {
        List<Running> stopped = running.stream().filter(entry -> owner == null || entry.owner.equals(owner)).toList();
        running.removeAll(stopped);
        stopped.forEach(this::end);
        return (int) stopped.stream().filter(entry -> entry.show).count();
    }

    private void tick() {
        Iterator<Running> entries = running.iterator();
        while (entries.hasNext()) {
            Running entry = entries.next();
            boolean goesOn;
            try {
                goesOn = (entry.age++ % AUDIENCE_CHECK_TICKS != 0 || hasAudience(entry.effect)) && entry.effect.advance();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Effekt abgebrochen", e);
                goesOn = false;
            }
            if (!goesOn) {
                entries.remove();
                end(entry);
            }
        }
    }

    // Ein Fehler beim Aufräumen darf die anderen Effekte nicht stehen lassen
    private void end(Running entry) {
        try {
            entry.effect.end();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Effekt ließ sich nicht sauber beenden", e);
        }
    }

    private static boolean hasAudience(Effect effect) {
        return !effect.stage.at(0, 0, 0).getNearbyPlayers(AUDIENCE_RANGE).isEmpty();
    }
}
