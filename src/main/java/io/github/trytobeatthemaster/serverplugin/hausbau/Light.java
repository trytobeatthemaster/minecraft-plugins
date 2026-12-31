package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.ArrayDeque;
import java.util.List;

/** Licht aus Laternen und Feuern, wie es sich im Spiel ausbreitet. Tageslicht zählt nicht. */
final class Light {

    private final Grid grid;
    private final byte[] levels;
    private final int[] steps;

    Light(Grid grid) {
        this.grid = grid;
        levels = new byte[grid.length()];
        steps = new int[] {1, -1, grid.size, -grid.size, grid.size * grid.size, -grid.size * grid.size};
        ArrayDeque<Integer> open = new ArrayDeque<>();
        for (int cell = 0; cell < levels.length; cell++) {
            String block = grid.at(cell);
            if (block != null && Blocks.lightOf(block) > 0) {
                levels[cell] = (byte) Blocks.lightOf(block);
                open.add(cell);
            }
        }
        spread(open);
    }

    /** Eine Lampe mehr, ohne alles neu zu rechnen. */
    void add(int x, int y, int z, int level) {
        int cell = grid.cell(x, y, z);
        levels[cell] = (byte) level;
        spread(new ArrayDeque<>(List.of(cell)));
    }

    private void spread(ArrayDeque<Integer> open) {
        while (!open.isEmpty()) {
            int cell = open.poll();
            int level = levels[cell] - 1;
            // Am Rand des Felds endet das Licht, so gibt es immer sechs Nachbarn
            for (int step = 0; level > 0 && !grid.isRim(cell) && step < steps.length; step++) {
                int next = cell + steps[step];
                String block = levels[next] < level ? grid.at(next) : null;
                if (levels[next] < level && (block == null || !Blocks.blocksLight(block))) {
                    levels[next] = (byte) level;
                    open.add(next);
                }
            }
        }
    }

    int at(int x, int y, int z) {
        return grid.contains(x, y, z) ? levels[grid.cell(x, y, z)] : 0;
    }
}
