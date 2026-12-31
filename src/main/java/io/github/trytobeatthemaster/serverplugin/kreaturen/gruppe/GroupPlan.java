package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Beschreibung eines Gruppenereignisses. Fest und Angriffswelle unterscheiden sich nur hierdurch.
 * Das ganze Paket kommt bewusst ohne Bukkit aus, damit sich die Abläufe testen lassen.
 *
 * @param radius         so weit reicht das Ereignis um seine Mitte
 * @param memberLimit    so viele Mitglieder hat die Gruppe höchstens gleichzeitig
 * @param abandonSeconds nach so vielen Sekunden ohne Spieler in der Nähe wird abgebrochen
 * @param peaceful       keine natürlichen Monster, und taucht doch eins auf, macht das Ereignis Pause
 */
public record GroupPlan(String id, String title, boolean peaceful, int radius, int memberLimit, int abandonSeconds,
                        List<Phase> phases) {

    public GroupPlan {
        phases = List.copyOf(phases);
        if (phases.isEmpty()) {
            throw new IllegalArgumentException("Ein Ereignis braucht mindestens eine Phase");
        }
        Set<String> ids = new HashSet<>();
        for (Phase phase : phases) {
            if (!ids.add(phase.id())) {
                throw new IllegalArgumentException("Phase doppelt: " + phase.id());
            }
        }
        for (Phase phase : phases) {
            for (String target : phase.targets()) {
                if (!ids.contains(target)) {
                    throw new IllegalArgumentException("Phase " + phase.id() + " führt ins Leere: " + target);
                }
            }
        }
    }

    Phase phase(String id) {
        return phases.stream().filter(phase -> phase.id().equals(id)).findFirst().orElseThrow();
    }

    /** Phase nach dieser, null am Ende. */
    Phase after(Phase phase) {
        int next = phases.indexOf(phase) + 1;
        return next < phases.size() ? phases.get(next) : null;
    }
}
