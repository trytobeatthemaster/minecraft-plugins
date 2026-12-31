package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Steckbrief einer Figur für Auftraggeber.
 *
 * @param id     lesbar, im Spiel eindeutig und bleibend, etwa "berta" oder "frostling-3"
 * @param entity nur zum Finden, geht nie nach außen
 * @param role   Beruf oder Art, etwa "Bäuerin"
 * @param mood   ein Wort
 * @param doing  was sie gerade tut oder vorhat
 * @param notes  Wesen, wichtigste Erinnerungen und Beziehungen, je ein kurzer Satz, das Wichtigste zuerst
 * @param busy   nimmt gerade keinen Auftrag vom Rang {@link Rank#EVENT} an
 */
public record Sheet(String id, UUID entity, String name, String role, String mood, String doing, Spot spot,
                    Set<Skill> skills, List<String> notes, boolean busy) {

    public Sheet {
        skills = Set.copyOf(skills);
        notes = List.copyOf(notes);
    }

    public Target.Being target() {
        return new Target.Being(name, entity);
    }
}
