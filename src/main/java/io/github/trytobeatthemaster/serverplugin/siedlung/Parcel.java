package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;

import java.util.List;

/**
 * Der Platz für einen Bau, in echten Koordinaten. Einmal vergeben bleibt er, wie er ist, sonst ginge ein angefangener Bau nach
 * einem Neustart woanders weiter.
 *
 * @param building   Nummer des Baus
 * @param x          Mitte
 * @param width      in x
 * @param depth      in z
 * @param street     dort liegen Straße und Haustür
 * @param floor      Höhe des Bodens, auf die sich die Straße davor bezieht
 * @param neighbours Nummern der Bauten daneben, damit nicht zwei gleich aussehen
 */
public record Parcel(int building, int x, int z, int width, int depth, Side street, int floor, List<Integer> neighbours) {

    public Parcel {
        neighbours = List.copyOf(neighbours);
        if (width < 1 || depth < 1) {
            throw new IllegalArgumentException("Bauplatz ohne Fläche für Bau " + building);
        }
    }

    public int minX() {
        return x - width / 2;
    }

    public int minZ() {
        return z - depth / 2;
    }

    public int maxX() {
        return minX() + width - 1;
    }

    public int maxZ() {
        return minZ() + depth - 1;
    }

    public boolean owns(int worldX, int worldZ) {
        return worldX >= minX() && worldX <= maxX() && worldZ >= minZ() && worldZ <= maxZ();
    }
}
