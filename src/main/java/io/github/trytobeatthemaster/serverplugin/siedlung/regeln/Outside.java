package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import java.util.List;
import java.util.Set;

/** Was die Rechnung von der Welt wissen muss. */
public interface Outside {

    /** Alle, die online sind, spielen wirklich. Sonst beginnt nichts Neues. */
    boolean open();

    /** Heute war jemand in der Nähe. */
    boolean visited(String place);

    Terrain terrain(String place);

    Folk folk();

    /** Namen aller Spieler, die der Server kennt. Über sie darf kein Anstoß etwas behaupten. */
    default Set<String> players() {
        return Set.of();
    }

    /** Gegenden, in denen sich gerade Spieler aufhalten, etwa für Danksätze. Darf leer sein. */
    default List<Actor> present(String place) {
        return List.of();
    }
}
