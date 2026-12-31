package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

/** Der Platz einer Baustelle in der Welt. Koordinaten sind relativ zur Mitte, y = 0 ist der Boden. */
public interface Ground {

    World world();

    /** Höhe des Bodens in der Welt. */
    int floor();

    Block block(Pos pos);

    /** Punkt relativ zur Mitte des mittleren Blocks, y = 1 heißt: steht auf dem Boden. */
    Location at(double x, double y, double z, float yaw);

    /** Wo ein Villager steht, solange das Gelände noch uneben ist. */
    double standingHeight(double x, double z);

    default Location center() {
        return at(0, 1, 0, 0);
    }

    /** Wird nach jedem gesetzten Block gerufen, etwa für Beschriftung und Inhalt. */
    default void placed(Pos pos, BlockData data) {
    }
}
