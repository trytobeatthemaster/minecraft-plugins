package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;

/**
 * Das Gelände rund um einen Ort in echten Koordinaten, aus {@link Patch Stücken}. Unveränderlich, darf also in jedem Thread gelesen werden.
 * Was noch nie geladen war, ist unbekannt.
 */
final class Field {

    private static final int FORMAT = 1;
    /** So viel Belag im Umkreis von zwei Blöcken macht aus Kies einen Weg */
    private static final int AMID = 5;

    /** Ab so viel Gefälle auf kurzem Weg ist es ein Loch */
    private static final int CRACK_DEPTH = 7;
    private static final int CRACK_WIDTH = 7;
    private static final int[][] ACROSS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private final int chunkX;
    private final int chunkZ;
    private final int chunksWide;
    private final int chunksDeep;
    private final Patch[] patches;

    private Field(int chunkX, int chunkZ, int chunksWide, int chunksDeep, Patch[] patches) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.chunksWide = chunksWide;
        this.chunksDeep = chunksDeep;
        this.patches = patches;
    }

    /** Leeres Gelände, auf ganze Chunks vergrößert. */
    static Field around(Area area) {
        int x = area.minX() >> 4;
        int z = area.minZ() >> 4;
        int wide = (area.maxX() >> 4) - x + 1;
        int deep = (area.maxZ() >> 4) - z + 1;
        return new Field(x, z, wide, deep, new Patch[wide * deep]);
    }

    /** Nimmt neue Stücke auf. Was schon bekannt ist, bleibt, sonst hielte der Ort seine eigenen Häuser für Hügel. */
    Field with(Map<Long, Patch> fresh) {
        Patch[] all = patches.clone();
        fresh.forEach((key, patch) -> {
            int index = index((int) (key >> 32), key.intValue());
            if (index >= 0 && all[index] == null) {
                all[index] = patch;
            }
        });
        return new Field(chunkX, chunkZ, chunksWide, chunksDeep, all);
    }

    /** Dieselben Stücke in einem Rahmen, der inzwischen größer oder kleiner sein kann. */
    Field resized(Area area) {
        Field field = around(area);
        for (int z = 0; z < chunksDeep; z++) {
            for (int x = 0; x < chunksWide; x++) {
                int index = field.index(chunkX + x, chunkZ + z);
                if (index >= 0) {
                    field.patches[index] = patches[z * chunksWide + x];
                }
            }
        }
        return field;
    }

    static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xffffffffL;
    }

    private int index(int chunkX, int chunkZ) {
        int x = chunkX - this.chunkX;
        int z = chunkZ - this.chunkZ;
        return x < 0 || z < 0 || x >= chunksWide || z >= chunksDeep ? -1 : z * chunksWide + x;
    }

    /** In Blöcken, immer ganze Chunks. */
    Area area() {
        return Area.of(chunkX * 16, chunkZ * 16, chunksWide * 16, chunksDeep * 16);
    }

    /** Gehört der Chunk zum Ort, ist aber noch unbekannt? */
    boolean lacks(int chunkX, int chunkZ) {
        int index = index(chunkX, chunkZ);
        return index >= 0 && patches[index] == null;
    }

    /** Anteil der bekannten Stücke, 0 bis 1. */
    double share() {
        int known = 0;
        for (Patch patch : patches) {
            known += patch == null ? 0 : 1;
        }
        return known / (double) patches.length;
    }

    private Patch patch(int x, int z) {
        int index = index(x >> 4, z >> 4);
        return index < 0 ? null : patches[index];
    }

    boolean knows(int x, int z) {
        return patch(x, z) != null;
    }

    private Patch known(int x, int z) {
        Patch patch = patch(x, z);
        if (patch == null) {
            throw new IllegalArgumentException("Gelände unbekannt bei " + x + " " + z);
        }
        return patch;
    }

    /** Fester Boden, im Wasser der Grund. */
    int ground(int x, int z) {
        return known(x, z).ground(x, z);
    }

    boolean wet(int x, int z) {
        return known(x, z).water(x, z) != Patch.DRY;
    }

    /** Auf dieser Höhe läge hier ein Weg: im Boden, über Wasser als Steg. */
    int walk(int x, int z) {
        Patch patch = known(x, z);
        int water = patch.water(x, z);
        return water == Patch.DRY ? patch.ground(x, z) : water + 1;
    }

    /** Ein schmales, tiefes Loch: In zwei gegenüberliegenden Richtungen steigt der Boden gleich wieder an. So etwas schüttet der Ort zu. */
    boolean cracked(int x, int z) {
        if (wet(x, z)) {
            return false;
        }
        int rim = ground(x, z) + CRACK_DEPTH;
        for (int[] way : ACROSS) {
            if (rises(x, z, way[0], way[1], rim) && rises(x, z, -way[0], -way[1], rim)) {
                return true;
            }
        }
        return false;
    }

    private boolean rises(int x, int z, int dx, int dz, int rim) {
        for (int step = 1; step <= CRACK_WIDTH; step++) {
            Patch patch = patch(x + step * dx, z + step * dz);
            if (patch != null && patch.ground(x + step * dx, z + step * dz) >= rim) {
                return true;
            }
        }
        return false;
    }

    Terrain.Ground soil(int x, int z) {
        return known(x, z).soil(x, z);
    }

    /** Hier stand schon etwas, bevor der Ort kam. */
    boolean built(int x, int z) {
        return known(x, z).built(x, z);
    }

    /** Hier lag schon ein Weg. Kies zählt nur mitten zwischen Belag, sonst ist er gewachsen. */
    boolean paved(int x, int z) {
        Patch patch = known(x, z);
        if (patch.paved(x, z) || !patch.gravel(x, z)) {
            return patch.paved(x, z);
        }
        int around = 0;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                Patch beside = patch(x + dx, z + dz);
                around += beside != null && beside.paved(x + dx, z + dz) ? 1 : 0;
            }
        }
        return around >= AMID;
    }

    /** Liegt um diese Stelle im Umkreis von 64 Blöcken auf einem Viertel der Fläche Schnee? */
    boolean snowy(int x, int z) {
        int snow = 0;
        int all = 0;
        for (int dx = -64; dx <= 64; dx += 4) {
            for (int dz = -64; dz <= 64; dz += 4) {
                Patch patch = patch(x + dx, z + dz);
                if (patch != null) {
                    all++;
                    snow += patch.snowy(x + dx, z + dz) ? 1 : 0;
                }
            }
        }
        return snow * 4 > all;
    }

    void write(DataOutputStream out) throws IOException {
        out.writeInt(FORMAT);
        for (int number : new int[] {chunkX, chunkZ, chunksWide, chunksDeep}) {
            out.writeInt(number);
        }
        for (Patch patch : patches) {
            out.writeBoolean(patch != null);
            if (patch != null) {
                patch.write(out);
            }
        }
    }

    static Field read(DataInputStream in) throws IOException {
        if (in.readInt() != FORMAT) {
            throw new IOException("Unbekanntes Format");
        }
        int x = in.readInt();
        int z = in.readInt();
        int wide = in.readInt();
        int deep = in.readInt();
        if (wide < 1 || deep < 1 || wide > 512 || deep > 512) {
            throw new IOException("Unsinnige Größe");
        }
        Field field = new Field(x, z, wide, deep, new Patch[wide * deep]);
        for (int i = 0; i < field.patches.length; i++) {
            field.patches[i] = in.readBoolean() ? Patch.read(in) : null;
        }
        return field;
    }
}
