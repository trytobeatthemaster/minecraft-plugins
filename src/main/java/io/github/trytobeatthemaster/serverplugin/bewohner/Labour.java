package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.bukkit.Location;

/**
 * Arbeit, die ein Bewohner nur mit Hilfe von außen kann: sammeln, bringen und bauen. Die Orte liefern sie, der Körper bleibt derselbe.
 */
public interface Labour {

    Labour NONE = new Labour() {
        @Override
        public Set<Skill> skills() {
            return Set.of();
        }

        @Override
        public Body.Act begin(Action action, Resident resident) {
            return null;
        }
    };

    Set<Skill> skills();

    default List<Location> sites() {
        return List.of();
    }

    /** null, wenn daraus nichts wird, etwa weil es die Baustelle nicht mehr gibt. */
    Body.Act begin(Action action, Resident resident);

    /** Was dieser nicht kann, macht der andere. */
    default Labour and(Labour other) {
        Labour first = this;
        Set<Skill> all = EnumSet.noneOf(Skill.class);
        all.addAll(skills());
        all.addAll(other.skills());
        return new Labour() {
            @Override
            public Set<Skill> skills() {
                return Set.copyOf(all);
            }

            @Override
            public List<Location> sites() {
                return Stream.concat(first.sites().stream(), other.sites().stream()).toList();
            }

            @Override
            public Body.Act begin(Action action, Resident resident) {
                return (first.skills().contains(action.skill()) ? first : other).begin(action, resident);
            }
        };
    }
}
