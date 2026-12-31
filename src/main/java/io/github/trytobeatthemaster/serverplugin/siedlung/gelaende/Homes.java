package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import java.util.ArrayDeque;
import java.util.BitSet;

/**
 * Wo Spieler wohnen. Was dicht beieinander liegt, gehört zusammen. Ist es groß genug und eingerichtet, ist es ein Zuhause und bekommt
 * Abstand. Einzelnes, etwa eine Fackel, schließt nur die eigene Spalte.
 *
 * @param built  hier steht etwas von einem Spieler, oder es gehört zum Zuhause
 * @param around jedes Zuhause mit Abstand
 * @param closed beides zusammen, hier baut kein Ort
 */
record Homes(Mask built, Mask around, Mask closed) {

    /** So viel bleibt um ein Zuhause frei */
    static final int DISTANCE = 8;
    /** Ab so vielen Spalten ist es ein Haus und kein Lagerfeuer */
    static final int LEAST = 12;
    /** Eine Lücke von einem Block trennt noch nicht */
    private static final int REACH = 2;

    static Homes find(Mask placed, Mask dug, Mask furnished) {
        Mask built = placed.copy();
        Mask around = new Mask(placed.area());
        BitSet open = (BitSet) placed.bits().clone();
        open.or(dug.bits());
        for (int first = open.nextSetBit(0); first >= 0; first = open.nextSetBit(first)) {
            BitSet group = group(open, placed, first);
            if (group.cardinality() < LEAST || !group.intersects(furnished.bits())) {
                continue;
            }
            built.bits().or(group);
            for (int at = group.nextSetBit(0); at >= 0; at = group.nextSetBit(at + 1)) {
                int x = placed.x(at);
                int z = placed.z(at);
                around.set(new Area(x, z, x, z).grown(DISTANCE));
            }
        }
        Mask closed = placed.copy();
        closed.set(around);
        return new Homes(built, around, closed);
    }

    /** Alles, was mit first zusammenhängt. Nimmt es aus open heraus. */
    private static BitSet group(BitSet open, Mask frame, int first) {
        BitSet group = new BitSet();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(first);
        open.clear(first);
        while (!queue.isEmpty()) {
            int at = queue.poll();
            group.set(at);
            for (int dz = -REACH; dz <= REACH; dz++) {
                for (int dx = -REACH; dx <= REACH; dx++) {
                    int x = frame.x(at) + dx;
                    int z = frame.z(at) + dz;
                    if (frame.area().has(x, z) && open.get(frame.index(x, z))) {
                        open.clear(frame.index(x, z));
                        queue.add(frame.index(x, z));
                    }
                }
            }
        }
        return group;
    }
}
