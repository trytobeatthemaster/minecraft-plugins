package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Garden;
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
 * @param garden     dieser Streifen gehört zu width und depth dazu, aber das Haus steht auf dem Rest
 * @param ways       Felder darauf, über die eine Straße führt oder führen wird. Nur bei Anlagen: Tor und Wall lassen sie offen
 * @param curb       Höhe der Straße vor jedem Feld der Straßenseite, entlang x oder z aufsteigend. Leer, wenn sie niemand kennt
 */
public record Parcel(int building, int x, int z, int width, int depth, Side street, int floor, List<Integer> neighbours,
                     Garden garden, List<Way> ways, List<Integer> curb) {

    /** In echten Koordinaten. */
    public record Way(int x, int z) {
    }

    public Parcel {
        neighbours = List.copyOf(neighbours);
        // Fehlt alles drei in Dateien von früher
        garden = garden == null ? Garden.NONE : garden;
        ways = ways == null ? List.of() : List.copyOf(ways);
        curb = curb == null ? List.of() : List.copyOf(curb);
        if (width < 1 || depth < 1) {
            throw new IllegalArgumentException("Bauplatz ohne Fläche für Bau " + building);
        }
    }

    public Parcel(int building, int x, int z, int width, int depth, Side street, int floor, List<Integer> neighbours) {
        this(building, x, z, width, depth, street, floor, neighbours, Garden.NONE, List.of(), List.of());
    }

    /** Höhe der Straße auf diesem Feld direkt vor dem Bauplatz. null woanders und wenn sie niemand kennt. */
    public Integer curb(int worldX, int worldZ) {
        int inX = worldX - street.dx;
        int inZ = worldZ - street.dz;
        int at = street.dx == 0 ? inX - minX() : inZ - minZ();
        return owns(worldX, worldZ) || !owns(inX, inZ) || at >= curb.size() ? null : curb.get(at);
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
