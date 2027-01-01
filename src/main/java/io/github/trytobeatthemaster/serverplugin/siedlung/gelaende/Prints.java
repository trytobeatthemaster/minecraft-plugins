package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import java.nio.ByteBuffer;
import java.util.BitSet;

/**
 * Was Spieler in einem Chunk gesetzt und abgegraben haben. Gemerkt wird jede gesetzte Stelle, sonst gäbe ein Schacht unter dem Haus das
 * Haus darüber frei.
 */
final class Prints {

    /** Tiefer als die Welt, in der Orte stehen */
    private static final int LOWEST = -512;
    /** So viele Wörter hat ein Chunk höchstens, 256 Stellen je Schicht */
    private static final int MOST = 4096 * 256 / Long.SIZE;

    private final BitSet placed;
    /** Betten, Türen und Behälter, eine Auswahl aus placed */
    private final BitSet furniture;
    /** Spalten */
    private final BitSet dug;

    private Prints(BitSet placed, BitSet furniture, BitSet dug) {
        this.placed = placed;
        this.furniture = furniture;
        this.dug = dug;
    }

    static Prints none() {
        return new Prints(new BitSet(), new BitSet(), new BitSet());
    }

    private static int pack(int x, int y, int z) {
        return y - LOWEST << 8 | column(x, z);
    }

    static int column(int x, int z) {
        return (z & 15) << 4 | x & 15;
    }

    void place(int x, int y, int z, boolean isFurniture) {
        placed.set(pack(x, y, z));
        furniture.set(pack(x, y, z), isFurniture);
    }

    /** Hat das ein Spieler gesetzt, ist die Stelle wieder frei. Sonst hat er im gewachsenen Boden gegraben. */
    void remove(int x, int y, int z, boolean soil) {
        int at = pack(x, y, z);
        if (placed.get(at)) {
            placed.clear(at);
            furniture.clear(at);
        } else if (soil) {
            dug.set(column(x, z));
        }
    }

    /** In dieser Spalte ist alles wieder wie vorher. */
    void clear(int x, int z) {
        for (int at = column(x, z); at < placed.length(); at += 256) {
            placed.clear(at);
            furniture.clear(at);
        }
        dug.clear(column(x, z));
    }

    interface Test {
        boolean holds(int x, int y, int z);
    }

    /** Behält nur die gesetzten Stellen, für die das stimmt. x und z im Chunk. */
    void keep(Test test) {
        for (int at = placed.nextSetBit(0); at >= 0; at = placed.nextSetBit(at + 1)) {
            if (!test.holds(at & 15, (at >> 8) + LOWEST, at >> 4 & 15)) {
                placed.clear(at);
                furniture.clear(at);
            }
        }
    }

    boolean same(Prints other) {
        return placed.equals(other.placed) && furniture.equals(other.furniture) && dug.equals(other.dug);
    }

    boolean isEmpty() {
        return placed.isEmpty() && dug.isEmpty();
    }

    BitSet placedColumns() {
        return columns(placed);
    }

    BitSet furnishedColumns() {
        return columns(furniture);
    }

    boolean dug(int x, int z) {
        return dug.get(column(x, z));
    }

    BitSet dugColumns() {
        return (BitSet) dug.clone();
    }

    private static BitSet columns(BitSet spots) {
        BitSet columns = new BitSet(256);
        for (int spot = spots.nextSetBit(0); spot >= 0; spot = spots.nextSetBit(spot + 1)) {
            columns.set(spot & 255);
        }
        return columns;
    }

    /** Von jeder Sorte nur das Stück, in dem etwas steht. Über einem Haus und unter ihm ist viel Leere. */
    byte[] write() {
        BitSet[] parts = {placed, furniture, dug};
        int size = 0;
        for (BitSet part : parts) {
            size += 2 * Integer.BYTES + words(part) * Long.BYTES;
        }
        ByteBuffer out = ByteBuffer.allocate(size);
        for (BitSet part : parts) {
            long[] all = part.toLongArray();
            out.putInt(all.length - words(part)).putInt(words(part));
            for (int i = all.length - words(part); i < all.length; i++) {
                out.putLong(all[i]);
            }
        }
        return out.array();
    }

    /** So viele Wörter vom ersten bis zum letzten Eintrag. */
    private static int words(BitSet part) {
        return part.isEmpty() ? 0 : (part.length() - 1) / Long.SIZE - part.nextSetBit(0) / Long.SIZE + 1;
    }

    /** Wirft IllegalArgumentException, wenn die Bytes nicht von {@link #write} stammen. */
    static Prints read(byte[] bytes) {
        ByteBuffer in = ByteBuffer.wrap(bytes);
        BitSet[] parts = new BitSet[3];
        for (int i = 0; i < parts.length; i++) {
            int from = in.remaining() < 2 * Integer.BYTES ? -1 : in.getInt();
            int count = from < 0 ? -1 : in.getInt();
            if (count < 0 || from > MOST || count > MOST || count > in.remaining() / Long.BYTES) {
                throw new IllegalArgumentException("Spuren nicht lesbar");
            }
            long[] bits = new long[from + count];
            for (int j = from; j < bits.length; j++) {
                bits[j] = in.getLong();
            }
            parts[i] = BitSet.valueOf(bits);
        }
        return new Prints(parts[0], parts[1], parts[2]);
    }
}
