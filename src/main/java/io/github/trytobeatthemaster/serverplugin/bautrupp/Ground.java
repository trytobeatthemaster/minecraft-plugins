package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;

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

    /** Gehört schon zum Bauwerk und wird nicht vom Platz gebracht. */
    default boolean isAtHome(Entity entity) {
        return false;
    }

    /** Bleibt hier stehen, was gerade da ist, statt next zu setzen? Etwa weil es jemand anders gebaut hat. */
    default boolean spares(Pos pos, BlockData next) {
        return false;
    }

    /** Was beim Abtragen zurückbleibt: Luft, oder der Boden, der dort vorher war. */
    default BlockData beneath(Pos pos) {
        return Material.AIR.createBlockData();
    }

    /** Steht dort gerade jemand, den der Block einklemmen würde? Dann kommt er später. Gilt nicht für {@link Builder#rush}. */
    default boolean isOccupied(Pos pos, BlockData next) {
        return false;
    }

    /** Wird gerufen, kurz bevor next an die Stelle von block kommt, etwa um eine Truhe zu leeren. */
    default void replacing(Pos pos, Block block, BlockData next) {
    }

    /** Wird gerufen, sobald ein Abschnitt steht, nach einem Neustart auch für schon fertige noch einmal. */
    default void finished(Part part) {
    }

    /** Wird nach jedem gesetzten Block gerufen, etwa für Beschriftung und Inhalt. */
    default void placed(Pos pos, BlockData data) {
    }
}
