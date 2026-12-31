package io.github.trytobeatthemaster.serverplugin.hausbau;

/** Rechteck auf dem Boden, beide Ränder gehören dazu. */
record Area(int x1, int z1, int x2, int z2) {

    int width() {
        return x2 - x1 + 1;
    }

    int depth() {
        return z2 - z1 + 1;
    }

    boolean contains(int x, int z) {
        return x >= x1 && x <= x2 && z >= z1 && z <= z2;
    }

    /** Liegt innerhalb der Wände. */
    boolean encloses(int x, int z) {
        return x > x1 && x < x2 && z > z1 && z < z2;
    }

    boolean onEdge(int x, int z) {
        return contains(x, z) && !encloses(x, z);
    }

    Area grow(int by) {
        return new Area(x1 - by, z1 - by, x2 + by, z2 + by);
    }

    Area grow(Side side, int by) {
        return switch (side) {
            case NORTH -> new Area(x1, z1 - by, x2, z2);
            case EAST -> new Area(x1, z1, x2 + by, z2);
            case SOUTH -> new Area(x1, z1, x2, z2 + by);
            case WEST -> new Area(x1 - by, z1, x2, z2);
        };
    }

    /** Teilen sich beide mehr als eine gemeinsame Wand? */
    boolean overlaps(Area other) {
        return Math.min(x2, other.x2) - Math.max(x1, other.x1) >= 1 && Math.min(z2, other.z2) - Math.max(z1, other.z1) >= 1;
    }

    boolean touches(Area other) {
        return x1 <= other.x2 && x2 >= other.x1 && z1 <= other.z2 && z2 >= other.z1;
    }

    /** Länge der Wand auf dieser Seite. */
    int length(Side side) {
        return side.wallAlongX() ? width() : depth();
    }

    /** Stelle u auf der Wand, von außen gesehen von links nach rechts gezählt. */
    int wallX(Side side, int u) {
        return switch (side) {
            case SOUTH -> x1 + u;
            case NORTH -> x2 - u;
            case EAST -> x2;
            case WEST -> x1;
        };
    }

    int wallZ(Side side, int u) {
        return switch (side) {
            case SOUTH -> z2;
            case NORTH -> z1;
            case EAST -> z2 - u;
            case WEST -> z1 + u;
        };
    }
}
