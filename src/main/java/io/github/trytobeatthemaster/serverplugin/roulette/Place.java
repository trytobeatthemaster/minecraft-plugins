package io.github.trytobeatthemaster.serverplugin.roulette;

import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3d;

/**
 * Wo ein Tisch steht. x, y, z ist der Block der Ecke am Kessel auf der Seite, an der die Zahlen richtig herum stehen.
 * facing: wohin man von dort schaut, in Vierteldrehungen ab Süden im Uhrzeigersinn.
 */
record Place(int x, int y, int z, int facing) {

    record Cell(int x, int y, int z) {
    }

    private static final int[][] AHEAD = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};

    /** Mit der Längsseite mittig vor jemandem, der den Block bei x, y, z anvisiert. */
    static Place before(int x, int y, int z, float yaw) {
        int facing = Math.floorMod(Math.round(yaw / 90), 4);
        Place at = new Place(x, y, z, facing);
        return new Place(x - at.rightX() * Felt.LENGTH / 2, y, z - at.rightZ() * Felt.LENGTH / 2, facing);
    }

    int aheadX() {
        return AHEAD[facing][0];
    }

    int aheadZ() {
        return AHEAD[facing][1];
    }

    int rightX() {
        return -aheadZ();
    }

    int rightZ() {
        return aheadX();
    }

    /** Auch außerhalb des Tisches, along zählt ab dem Kessel, across von vorne. */
    Cell cell(int along, int across) {
        return new Cell(x + rightX() * along + aheadX() * across, y, z + rightZ() * along + aheadZ() * across);
    }

    List<Cell> cells() {
        List<Cell> cells = new ArrayList<>();
        for (int along = 0; along < Felt.LENGTH; along++) {
            for (int across = 0; across < Felt.WIDTH; across++) {
                cells.add(cell(along, across));
            }
        }
        return cells;
    }

    /** Punkt in der Welt zu einer Stelle auf dem Tuch, height über der Platte. */
    Vector3d point(double u, double v, double height) {
        return new Vector3d(x + 0.5 + rightX() * (u - 0.5) + aheadX() * (v - 0.5), y + 1 + height,
            z + 0.5 + rightZ() * (u - 0.5) + aheadZ() * (v - 0.5));
    }

    double u(double worldX, double worldZ) {
        return (worldX - x - 0.5) * rightX() + (worldZ - z - 0.5) * rightZ() + 0.5;
    }

    double v(double worldX, double worldZ) {
        return (worldX - x - 0.5) * aheadX() + (worldZ - z - 0.5) * aheadZ() + 0.5;
    }

    /** Dreht x auf die Längsrichtung und -z nach vorne. */
    float turn() {
        return (float) Math.atan2(-rightZ(), rightX());
    }
}
