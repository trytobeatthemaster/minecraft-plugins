package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Land;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.bukkit.block.Block;

/** Vermessung der Orte: alles, was der Takt der Siedlungen außer {@link Grounds} noch vom Gelände braucht. Nur im Haupt-Thread. */
public interface Survey extends Grounds {

    /** Diesen Ort gibt es. Nach jeder neuen Fassung des Plans noch einmal aufrufen. */
    void open(Town town, Drafts.Plan plan);

    Land land(Town town);

    /** Vermisst das ganze Gebiet und lädt dafür Chunks, etwa vor einer Gründung. */
    CompletableFuture<Void> prepare(Town town);

    /** Vorher wird für keinen Ort gerechnet oder gebaut. */
    boolean isReady(Town town);

    /** Was gerade nicht geht und warum. */
    List<String> problems(Town town);

    /** Liegt hier ein Weg oder Platz, den man freihält? */
    boolean isRoad(Block ground);

    /** Dieselben Ziele mit den Wegen und Laternen, die dazugehören. */
    List<Goal> withPaths(Town town, List<Goal> goals);
}
