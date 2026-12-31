package io.github.trytobeatthemaster.serverplugin.hausbau.bild;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Die Blöcke eines Bildes in einem dichten Feld, y ab 0. */
final class Scene {

    final int width;
    final int height;
    final int depth;
    final List<String> palette = new ArrayList<>(List.of("air"));
    private final Map<String, Integer> index = new HashMap<>(Map.of("air", 0));
    final short[] cells;

    Scene(int width, int height, int depth) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        cells = new short[width * height * depth];
    }

    void put(int x, int y, int z, String state) {
        if (contains(x, y, z)) {
            cells[cell(x, y, z)] = (short) (int) index.computeIfAbsent(state, key -> {
                palette.add(key);
                return palette.size() - 1;
            });
        }
    }

    int id(int x, int y, int z) {
        return contains(x, y, z) ? cells[cell(x, y, z)] : 0;
    }

    boolean contains(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < width && y < height && z < depth;
    }

    int cell(int x, int y, int z) {
        return (y * depth + z) * width + x;
    }

    /** Licht je Zelle, sky mit senkrecht einfallendem Himmelslicht, sonst von Lampen. */
    byte[] light(boolean sky, boolean[] opaque, int[] glow) {
        byte[] light = new byte[cells.length];
        ArrayDeque<int[]> open = new ArrayDeque<>();
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                boolean free = true;
                for (int y = height - 1; y >= 0; y--) {
                    int id = id(x, y, z);
                    free &= !opaque[id];
                    int level = sky ? free ? 15 : 0 : glow[id];
                    if (level > 0) {
                        light[cell(x, y, z)] = (byte) level;
                        open.add(new int[] {x, y, z});
                    }
                }
            }
        }
        int[][] steps = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!open.isEmpty()) {
            int[] at = open.poll();
            int level = light[cell(at[0], at[1], at[2])] - 1;
            for (int[] step : steps) {
                int x = at[0] + step[0];
                int y = at[1] + step[1];
                int z = at[2] + step[2];
                if (level > 0 && contains(x, y, z) && !opaque[id(x, y, z)] && light[cell(x, y, z)] < level) {
                    light[cell(x, y, z)] = (byte) level;
                    open.add(new int[] {x, y, z});
                }
            }
        }
        return light;
    }
}
