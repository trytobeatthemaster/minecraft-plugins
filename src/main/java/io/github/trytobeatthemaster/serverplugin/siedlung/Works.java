package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import org.bukkit.Location;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Alles Gebaute der Orte. Zieht die Welt dem Soll nach: sichtbar mit Handwerkern, wenn jemand zusieht, sonst still, nie vor den Füßen
 * eines Spielers. Nur im Haupt-Thread.
 */
public interface Works {

    enum State {
        /** Pflöcke stehen, Material fehlt noch */
        SAMMELT,
        BAUT,
        /** So weit, wie die Rechnung heute schon ist */
        WARTET,
        /** Bauplatz vergeben, nicht geladen oder jemand steht im Weg */
        RUHT
    }

    /**
     * @param shown so viel steht in der Welt, 0 bis 1
     * @param hands so viele Bewohner packen gerade an
     */
    record Site(int building, State state, double shown, int hands) {
    }

    /** Wohin Bewohner in einem Bau gehören. */
    record Rooms(Location door, List<Location> beds, List<Location> workplaces, List<Location> stores) {
    }

    /** Neues Soll. Darf oft kommen, dasselbe noch einmal tut nichts. Was darin fehlt, bleibt stehen und wird nicht mehr angefasst. */
    void aim(Town town, List<Goal> goals);

    /** Für den Abgleich mit der Rechnung: alles, was nicht zurückgenommen wurde, auch in nicht geladenen Chunks. */
    Set<Integer> standing(Town town);

    /** Leer, solange dort niemand wohnen oder arbeiten kann. */
    Optional<Rooms> rooms(Town town, int building);

    /** Tatsächlicher Platz eines fertigen, intakten Baus des Orts. */
    Optional<Parcel> finished(Town town, int building);

    List<Site> sites(Town town);

    /**
     * Gründung: Dasselbe wie {@link #aim}, lädt die Bauplätze dafür aber nacheinander selbst. Wartet, solange ein Spieler in der Nähe ist.
     *
     * @return fertig, sobald alles steht, was stehen kann. Nach einem Neustart einfach noch einmal rufen
     */
    default CompletableFuture<Void> found(Town town, List<Goal> goals) {
        aim(town, goals);
        return CompletableFuture.completedFuture(null);
    }

    /** Stellt die Landschaft wieder her. false, wenn es den Bau nicht gibt. */
    boolean takeBack(Town town, int building);
}
