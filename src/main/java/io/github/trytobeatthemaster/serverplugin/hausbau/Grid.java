package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Die Blöcke eines Hauses in einem dichten Feld, dazu je Stelle Gewerk und Baukörper. */
final class Grid {

    static final int BOTTOM = -14;
    static final int TOP = 49;
    static final int NONE = 0;
    /** Muss frei sein, auch wenn dort Erde ist. */
    static final String AIR = "air";

    final int reach;
    final int size;
    private final int layers = TOP - BOTTOM + 1;
    private final short[] ids;
    private final byte[] phases;
    private final byte[] owners;
    private final List<String> palette = new ArrayList<>(List.of(""));
    private final Map<String, Short> index = new HashMap<>();
    private Phase phase = Phase.ROHBAU;
    private int owner;

    Grid(int reach) {
        this.reach = reach;
        size = 2 * reach + 1;
        ids = new short[size * size * layers];
        phases = new byte[ids.length];
        owners = new byte[ids.length];
    }

    /** Alles, was jetzt gesetzt wird, gehört zu diesem Gewerk und Baukörper. */
    void work(Phase newPhase, int newOwner) {
        phase = newPhase;
        owner = newOwner;
    }

    boolean contains(int x, int y, int z) {
        return Math.abs(x) <= reach && Math.abs(z) <= reach && y >= BOTTOM && y <= TOP;
    }

    int cell(int x, int y, int z) {
        return ((y - BOTTOM) * size + z + reach) * size + x + reach;
    }

    boolean isRim(int cell) {
        return Math.abs(x(cell)) == reach || Math.abs(z(cell)) == reach || y(cell) == BOTTOM || y(cell) == TOP;
    }

    int length() {
        return ids.length;
    }

    int x(int cell) {
        return cell % size - reach;
    }

    int y(int cell) {
        return cell / (size * size) + BOTTOM;
    }

    int z(int cell) {
        return cell / size % size - reach;
    }

    /** Der Block oder null, wo nichts geplant ist. */
    String at(int cell) {
        return ids[cell] == NONE ? null : palette.get(ids[cell]);
    }

    Phase phaseAt(int cell) {
        return Phase.values()[phases[cell]];
    }

    int ownerAt(int cell) {
        return owners[cell];
    }

    /** Der Block, Luft wo nichts geplant ist. */
    String get(int x, int y, int z) {
        String block = contains(x, y, z) ? at(cell(x, y, z)) : null;
        return block == null ? AIR : block;
    }

    boolean isFree(int x, int y, int z) {
        return get(x, y, z).equals(AIR);
    }

    void put(int x, int y, int z, String block) {
        if (!contains(x, y, z)) {
            throw new IllegalStateException("Zu groß: " + x + " " + y + " " + z);
        }
        int cell = cell(x, y, z);
        ids[cell] = id(block);
        phases[cell] = (byte) phase.ordinal();
        owners[cell] = (byte) owner;
    }

    private short id(String block) {
        return index.computeIfAbsent(block, key -> {
            palette.add(key);
            return (short) (palette.size() - 1);
        });
    }

    void putIfFree(int x, int y, int z, String block) {
        if (isFree(x, y, z)) {
            put(x, y, z, block);
        }
    }

    void clear(int x, int y, int z) {
        ids[cell(x, y, z)] = NONE;
    }

    /** Nur der Zustand ändert sich, Gewerk und Baukörper bleiben. */
    void replace(int cell, String block) {
        ids[cell] = id(block);
    }

    /** Höchster geplanter Block je Spalte oder BOTTOM - 1. */
    int[] tops() {
        int[] tops = new int[size * size];
        Arrays.fill(tops, BOTTOM - 1);
        for (int cell = 0; cell < ids.length; cell++) {
            if (ids[cell] != NONE && !AIR.equals(at(cell))) {
                tops[cell % (size * size)] = y(cell);
            }
        }
        return tops;
    }

    int column(int x, int z) {
        return (z + reach) * size + x + reach;
    }
}
