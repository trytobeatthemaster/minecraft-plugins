package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Ein Grundstück beliebiger Form. Koordinaten sind relativ zur Mitte wie im Bauplan, y = 0 ist die Straße vor der Tür.
 * Alles, was gebaut wird, bleibt auf den eigenen Spalten.
 */
public final class Site {

    /** Größer wird kein Grundstück. */
    public static final int MAX_EXTENT = 24;
    /** So weit darf das Gelände von der Straße abweichen. */
    public static final int MAX_SLOPE = 10;

    private enum Cell { OUTSIDE, FREE, WATER, NEIGHBOUR, STREET }

    /** Was an einer Stelle ist. Höhe des Bodens, im Wasser die Höhe des Grundes. */
    public interface Survey {
        boolean owns(int x, int z);

        default int height(int x, int z) {
            return 0;
        }

        /** Wasser bis y = -1. */
        default boolean water(int x, int z) {
            return false;
        }

        /** Hier steht schon ein fremdes Haus oder ein Fels, an den angebaut werden darf. */
        default boolean neighbour(int x, int z) {
            return false;
        }

        /** Straße neben dem Grundstück. Nur für Eckhäuser nötig, vor der Tür liegt immer eine. */
        default boolean street(int x, int z) {
            return false;
        }
    }

    private final int extent;
    private final int size;
    private final Side street;
    private final Cell[] cells;
    private final int[] heights;

    /** street ist die Seite, an der die Straße liegt. */
    public Site(int extent, Side street, Survey survey) {
        if (extent < 3 || extent > MAX_EXTENT) {
            throw new IllegalArgumentException("Grundstück zu klein oder zu groß: " + extent);
        }
        this.extent = extent;
        this.street = street;
        size = 2 * extent + 3;
        cells = new Cell[size * size];
        heights = new int[size * size];
        Arrays.fill(cells, Cell.OUTSIDE);
        // Ein Rand von einem Block, damit auch die Nachbarn gemerkt werden
        for (int z = -extent - 1; z <= extent + 1; z++) {
            for (int x = -extent - 1; x <= extent + 1; x++) {
                boolean own = Math.abs(x) <= extent && Math.abs(z) <= extent && survey.owns(x, z);
                int at = at(x, z);
                cells[at] = survey.neighbour(x, z) && !own ? Cell.NEIGHBOUR : !own ? survey.street(x, z) ? Cell.STREET : Cell.OUTSIDE
                    : survey.water(x, z) ? Cell.WATER : Cell.FREE;
                heights[at] = Math.clamp(survey.height(x, z), -MAX_SLOPE, MAX_SLOPE);
            }
        }
    }

    /** Ebenes Rechteck, die Straße liegt im Süden. */
    public static Site flat(int width, int depth) {
        return new Site(Math.max(width, depth) / 2 + 1, Side.SOUTH, (x, z) -> x >= -(width / 2) && x < width - width / 2
            && z >= -(depth / 2) && z < depth - depth / 2);
    }

    /** Dasselbe Grundstück, so gedreht, dass die Straße im Süden liegt. */
    public Site facingSouth() {
        return turns() == 0 ? this : view(Side.SOUTH, turns(), cell -> true);
    }

    /** Dasselbe Gelände, aber von den eigenen Spalten nur die, die bleiben sollen. Nur mit der Straße im Süden. */
    Site only(Predicate<Pos> keep) {
        return view(street, 0, keep);
    }

    private Site view(Side newStreet, int turns, Predicate<Pos> keep) {
        return new Site(extent, newStreet, new Survey() {
            private int from(int x, int z) {
                var pos = Blueprint.turn(x, 0, z, turns);
                return at(pos.x(), pos.z());
            }

            @Override
            public boolean owns(int x, int z) {
                Cell cell = cells[from(x, z)];
                return (cell == Cell.FREE || cell == Cell.WATER) && keep.test(new Pos(x, 0, z));
            }

            @Override
            public int height(int x, int z) {
                return heights[from(x, z)];
            }

            @Override
            public boolean water(int x, int z) {
                return cells[from(x, z)] == Cell.WATER;
            }

            @Override
            public boolean neighbour(int x, int z) {
                return cells[from(x, z)] == Cell.NEIGHBOUR;
            }

            @Override
            public boolean street(int x, int z) {
                return cells[from(x, z)] == Cell.STREET;
            }
        });
    }

    /** Vierteldrehungen von der Südansicht zur wirklichen Lage. */
    public int turns() {
        return Math.floorMod(street.ordinal() - Side.SOUTH.ordinal(), 4);
    }

    private int at(int x, int z) {
        return (z + extent + 1) * size + x + extent + 1;
    }

    private Cell cell(int x, int z) {
        return Math.abs(x) > extent + 1 || Math.abs(z) > extent + 1 ? Cell.OUTSIDE : cells[at(x, z)];
    }

    public int extent() {
        return extent;
    }

    public Side street() {
        return street;
    }

    public boolean owns(int x, int z) {
        Cell cell = cell(x, z);
        return cell == Cell.FREE || cell == Cell.WATER;
    }

    public boolean water(int x, int z) {
        return cell(x, z) == Cell.WATER;
    }

    public boolean neighbour(int x, int z) {
        return cell(x, z) == Cell.NEIGHBOUR;
    }

    /** An der Ecke die Seite mit der zweiten Straße, sonst null. Nur sinnvoll mit der Haustür im Süden. */
    Side corner() {
        for (Side side : new Side[] {Side.EAST, Side.WEST}) {
            int beside = 0;
            for (int z = -extent; z <= extent; z++) {
                for (int x = -extent; x <= extent; x++) {
                    beside += owns(x, z) && cell(x + side.dx, z) == Cell.STREET ? 1 : 0;
                }
            }
            if (beside >= 5) {
                return side;
            }
        }
        return null;
    }

    /** Seiten, von denen man das Haus sieht: die Straße im Süden, an der Ecke die zweite, dazu das Wasser. */
    Set<Side> shown() {
        Set<Side> result = EnumSet.of(Side.SOUTH);
        if (corner() != null) {
            result.add(corner());
        }
        for (Side side : Side.values()) {
            int own = 0;
            int wet = 0;
            for (int u = -extent; u <= extent; u++) {
                // Das äußerste eigene Stück dieser Reihe
                int out = extent;
                while (out > 0 && !owns(side.dx * out + side.dz * u, side.dz * out + side.dx * u)) {
                    out--;
                }
                own += out > 0 ? 1 : 0;
                wet += out > 0 && water(side.dx * out + side.dz * u, side.dz * out + side.dx * u) ? 1 : 0;
            }
            if (2 * wet > own) {
                result.add(side);
            }
        }
        return result;
    }

    /** Worauf man draußen geht: der Boden, über dem Wasser ein Steg auf Höhe der Straße. */
    int walkway(int x, int z) {
        return water(x, z) ? 0 : height(x, z);
    }

    /** Höhe des Bodens, außerhalb die der nächsten bekannten Stelle. */
    public int height(int x, int z) {
        return heights[at(Math.clamp(x, -extent - 1, extent + 1), Math.clamp(z, -extent - 1, extent + 1))];
    }

    boolean owns(Area area) {
        for (int z = area.z1(); z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                if (!owns(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }
}
