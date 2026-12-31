package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import java.util.BitSet;

/** Ein Ja oder Nein je Spalte in einem Rechteck. */
final class Mask {

    private final Area area;
    private final int width;
    private final BitSet bits;

    Mask(Area area) {
        this(area, new BitSet(area.width() * area.depth()));
    }

    private Mask(Area area, BitSet bits) {
        this.area = area;
        width = area.width();
        this.bits = bits;
    }

    Area area() {
        return area;
    }

    boolean get(int x, int z) {
        return area.has(x, z) && bits.get(index(x, z));
    }

    void set(int x, int z) {
        if (area.has(x, z)) {
            bits.set(index(x, z));
        }
    }

    void set(Area part) {
        for (int z = Math.max(part.minZ(), area.minZ()); z <= Math.min(part.maxZ(), area.maxZ()); z++) {
            int from = Math.max(part.minX(), area.minX());
            int to = Math.min(part.maxX(), area.maxX());
            if (from <= to) {
                bits.set(index(from, z), index(to, z) + 1);
            }
        }
    }

    void set(Mask other) {
        bits.or(other.bits);
    }

    Mask copy() {
        return new Mask(area, (BitSet) bits.clone());
    }

    boolean any(Area part) {
        for (int z = Math.max(part.minZ(), area.minZ()); z <= Math.min(part.maxZ(), area.maxZ()); z++) {
            int next = part.minX() > area.maxX() ? -1 : bits.nextSetBit(index(Math.max(part.minX(), area.minX()), z));
            if (next >= 0 && part.maxX() >= area.minX() && next <= index(Math.min(part.maxX(), area.maxX()), z)) {
                return true;
            }
        }
        return false;
    }

    int index(int x, int z) {
        return (z - area.minZ()) * width + x - area.minX();
    }

    int x(int index) {
        return index % width + area.minX();
    }

    int z(int index) {
        return index / width + area.minZ();
    }

    BitSet bits() {
        return bits;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Mask mask && mask.area.equals(area) && mask.bits.equals(bits);
    }

    @Override
    public int hashCode() {
        return bits.hashCode();
    }
}
