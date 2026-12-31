package io.github.trytobeatthemaster.serverplugin.kreaturen;

import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/** Auskunft über Dorfbewohner aus dem Paket bewohner. */
public interface Dwellers {

    /** Anlass, zu dem ein Dorfbewohner etwas sagt. */
    enum Occasion { SCHNEEBALL, DANK, ALARM }

    /** Eigene Worte der Bewohner. */
    interface Manners {
        Manners NONE = (villager, occasion, player) -> null;

        /** @param player zu wem, null zu allen. Leer lassen mit null, dann gelten die Sprüche von hier */
        String reply(Villager villager, Occasion occasion, Player player);
    }

    /** Solange niemand Auskunft gibt, machen alle überall mit. */
    Dwellers UNKNOWN = new Dwellers() {
        @Override
        public boolean untouched(Villager villager) {
            return false;
        }

        @Override
        public boolean lively(Villager villager) {
            return false;
        }
    };

    /** Gehört zu einer Farm oder Handelshalle und bleibt ganz wie in Vanilla. */
    boolean untouched(Villager villager);

    /** Hat ein eigenes Leben und redet selbst. */
    boolean lively(Villager villager);

    /**
     * Darf ihn jetzt ein anderer führen, etwa für eine Raucherpause?
     *
     * @param owner  wer ihn haben möchte
     * @param holder wem er gerade gehört, null wenn niemandem
     */
    default boolean spares(Villager villager, Object owner, Object holder) {
        return holder == null;
    }

    /** Ein anderer übernimmt ihn: Was er von sich aus tut, hört jetzt auf. Nur nach {@link #spares}. */
    default void lend(Villager villager, Object owner) {
    }

    /** Er hat eine andere Aufgabe bekommen oder verloren, ob er ein eigenes Leben hat, muss neu entschieden werden. */
    default void recheck(Villager villager) {
    }

    /** Was er dazu selbst sagt, null wenn er keine eigenen Worte hat. */
    default String reply(Villager villager, Occasion occasion, Player player) {
        return null;
    }
}
