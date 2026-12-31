package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import java.nio.ByteBuffer;
import java.util.BitSet;

/**
 * Was Spieler in einem Chunk gesetzt und abgegraben haben. Gemerkt wird jede gesetzte Stelle, sonst gäbe ein Schacht unter dem Haus das
 * Haus darüber frei.
 */
final class Prints {

    /** Tiefer als jede Welt */
    private static final int LOWEST = -2048;
    private static final int HIGHEST = 4096;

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

    boolean isEmpty() {
        return placed.isEmpty() && dug.isEmpty();
    }

    BitSet placedColumns() {
        return columns(placed);
    }

    BitSet furnishedColumns() {
        return columns(furniture);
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

    byte[] write() {
        long[][] parts = {placed.toLongArray(), furniture.toLongArray(), dug.toLongArray()};
        int size = 0;
        for (long[] part : parts) {
            size += Integer.BYTES + part.length * Long.BYTES;
        }
        ByteBuffer out = ByteBuffer.allocate(size);
        for (long[] part : parts) {
            out.putInt(part.length);
            for (long bits : part) {
                out.putLong(bits);
            }
        }
        return out.array();
    }

    /** Wirft IllegalArgumentException, wenn die Bytes nicht von {@link #write} stammen. */
    static Prints read(byte[] bytes) {
        ByteBuffer in = ByteBuffer.wrap(bytes);
        BitSet[] parts = new BitSet[3];
        for (int i = 0; i < parts.length; i++) {
            int length = in.remaining() < Integer.BYTES ? -1 : in.getInt();
            if (length < 0 || length > HIGHEST * 256 / Long.SIZE || length > in.remaining() / Long.BYTES) {
                throw new IllegalArgumentException("Spuren nicht lesbar");
            }
            long[] bits = new long[length];
            for (int j = 0; j < length; j++) {
                bits[j] = in.getLong();
            }
            parts[i] = BitSet.valueOf(bits);
        }
        return new Prints(parts[0], parts[1], parts[2]);
    }
}
