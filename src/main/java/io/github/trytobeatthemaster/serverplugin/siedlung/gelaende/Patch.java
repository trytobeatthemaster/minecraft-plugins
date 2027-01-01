package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.function.IntFunction;

/** Der gewachsene Boden eines Chunks, so wie er war, als der Ort ihn zum ersten Mal gesehen hat. Ändert sich danach nie. */
final class Patch {

    static final int DRY = Short.MIN_VALUE;
    private static final int CELLS = 256;
    /** Liegt Eis oder Belag so dicht über einem Hohlraum, ist es eine Brücke und kein Boden. Unter Erde und Fels ist es nur eine Höhle */
    private static final int THIN = 4;
    private static final Terrain.Ground[] SOILS = Terrain.Ground.values();
    private static final int PAVED = 16;
    private static final int BUILT = 32;
    private static final int SNOWY = 64;
    private static final int GRAVEL = 128;

    /** Woraus eine Stelle besteht, soweit es fürs Bauen zählt. */
    enum Stuff {
        LUFT, PFLANZE, SCHNEE, BAUM, WASSER, ERDE, SAND, FELS, ERZ,
        /** Am Berg gewachsen, anderswo die Eisrinne auf ihren Stützen */
        EIS,
        /** Kommt am Hang ebenso vor wie auf einer Straße, siehe {@link Field#paved} */
        KIES,
        /** Weg oder Pflaster */
        BELAG,
        GEBAUT;

        boolean open() {
            return ordinal() <= WASSER.ordinal();
        }

        boolean soil() {
            return this == ERDE || this == SAND || this == FELS || this == ERZ || this == EIS || this == KIES;
        }
    }

    /**
     * Eine Spalte.
     *
     * @param ground oberster fester Boden, auch unter Wasser
     * @param water  Wasserspiegel oder {@link #DRY}
     * @param built  darüber steht oder schwebt etwas, das nicht gewachsen ist
     */
    record Column(int ground, int water, Terrain.Ground soil, Surface surface, boolean built, boolean snowy) {
    }

    enum Surface { GEWACHSEN, KIES, BELAG }

    private final short[] ground = new short[CELLS];
    private final short[] water = new short[CELLS];
    private final byte[] flags = new byte[CELLS];

    /** Eine Spalte von oben nach unten. top ist der oberste Block, der nicht Luft ist, bottom die tiefste Höhe der Welt. */
    static Column scan(int top, int bottom, IntFunction<Stuff> blocks) {
        int water = DRY;
        boolean built = false;
        boolean tree = false;
        boolean snowy = false;
        for (int y = top; y > bottom; y--) {
            Stuff stuff = blocks.apply(y);
            tree |= stuff == Stuff.BAUM;
            snowy |= stuff == Stuff.SCHNEE;
            if (stuff == Stuff.WASSER) {
                water = Math.max(water, y);
            } else if (stuff == Stuff.GEBAUT || (stuff == Stuff.EIS || stuff == Stuff.BELAG) && isThin(y, bottom, blocks)) {
                built = true;
            } else if (!stuff.open()) {
                Surface surface = stuff == Stuff.BELAG ? Surface.BELAG : stuff == Stuff.KIES ? Surface.KIES : Surface.GEWACHSEN;
                Terrain.Ground soil = water != DRY ? Terrain.Ground.WASSER : tree ? Terrain.Ground.WALD : switch (stuff) {
                    case SAND -> Terrain.Ground.SAND;
                    case FELS, KIES, EIS -> Terrain.Ground.FELS;
                    case ERZ -> Terrain.Ground.ERZ;
                    default -> Terrain.Ground.WIESE;
                };
                return new Column(y, water, soil, surface, built, snowy);
            }
        }
        return new Column(bottom, water, Terrain.Ground.FELS, Surface.GEWACHSEN, true, snowy);
    }

    private static boolean isThin(int y, int bottom, IntFunction<Stuff> blocks) {
        for (int below = y - 1; below >= Math.max(bottom, y - THIN); below--) {
            if (blocks.apply(below).open()) {
                return true;
            }
        }
        return false;
    }

    private static int index(int x, int z) {
        return (z & 15) << 4 | x & 15;
    }

    void set(int x, int z, Column column) {
        int index = index(x, z);
        ground[index] = (short) column.ground;
        water[index] = (short) column.water;
        flags[index] = (byte) (column.soil.ordinal() | (column.surface == Surface.BELAG ? PAVED : 0)
            | (column.surface == Surface.KIES ? GRAVEL : 0) | (column.built ? BUILT : 0) | (column.snowy ? SNOWY : 0));
    }

    int ground(int x, int z) {
        return ground[index(x, z)];
    }

    int water(int x, int z) {
        return water[index(x, z)];
    }

    Terrain.Ground soil(int x, int z) {
        return SOILS[flags[index(x, z)] & 15];
    }

    boolean built(int x, int z) {
        return (flags[index(x, z)] & BUILT) != 0;
    }

    boolean paved(int x, int z) {
        return (flags[index(x, z)] & PAVED) != 0;
    }

    boolean gravel(int x, int z) {
        return (flags[index(x, z)] & GRAVEL) != 0;
    }

    boolean snowy(int x, int z) {
        return (flags[index(x, z)] & SNOWY) != 0;
    }

    void write(DataOutputStream out) throws IOException {
        for (int i = 0; i < CELLS; i++) {
            out.writeShort(ground[i]);
            out.writeShort(water[i]);
            out.writeByte(flags[i]);
        }
    }

    static Patch read(DataInputStream in) throws IOException {
        Patch patch = new Patch();
        for (int i = 0; i < CELLS; i++) {
            patch.ground[i] = in.readShort();
            patch.water[i] = in.readShort();
            patch.flags[i] = in.readByte();
            if ((patch.flags[i] & 15) >= SOILS.length) {
                throw new IOException("Unbekannter Boden");
            }
        }
        return patch;
    }
}
