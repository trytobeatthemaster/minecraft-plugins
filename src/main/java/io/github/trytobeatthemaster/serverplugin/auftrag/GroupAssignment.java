package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Ein Auftrag für mehrere mit verteilten Rollen. Sie stimmen sich über Marken ab, siehe {@link Action.Mark}. */
public record GroupAssignment(String id, String by, String purpose, Rank rank, boolean probe, int seconds,
                              List<Part> parts) {

    public static final int MOST_PARTS = 12;

    /**
     * @param candidates Kennungen, wer die Rolle übernehmen kann, der Beste zuerst. Fällt er aus, rückt der Nächste nach
     * @param required   ohne diese Rolle endet das Ganze
     */
    public record Part(String role, List<String> candidates, boolean required, List<Step> steps) {
        public Part {
            candidates = List.copyOf(candidates);
            steps = List.copyOf(steps);
            role = role.strip().toLowerCase(Locale.ROOT);
            if (role.isBlank()) {
                throw new IllegalArgumentException("Jede Rolle braucht einen Namen.");
            }
        }
    }

    public static GroupAssignment probe(String id, String by, int seconds, List<Part> parts) {
        return new GroupAssignment(id, by, "etwas ausprobieren", Rank.EVENT, true, seconds, parts);
    }

    public GroupAssignment {
        parts = List.copyOf(parts);
        if (parts.isEmpty() || parts.size() > MOST_PARTS) {
            throw new IllegalArgumentException("Eine Gruppe hat 1 bis " + MOST_PARTS + " Rollen, nicht " + parts.size() + ".");
        }
        Set<String> roles = new HashSet<>();
        for (Part part : parts) {
            if (!roles.add(part.role())) {
                throw new IllegalArgumentException("Die Rolle " + part.role() + " gibt es doppelt.");
            }
            // Prüft Zahl der Schritte und Dauer sofort und nicht erst beim Verteilen
            new Assignment(id, by, purpose, rank, part.role(), probe, seconds, part.steps());
        }
    }
}
