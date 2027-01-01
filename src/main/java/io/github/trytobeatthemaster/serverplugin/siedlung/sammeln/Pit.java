package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import java.util.ArrayList;
import java.util.List;

/** Jede Schicht beginnt eine Reihe weiter hinten. So bleibt die ganze Schmalseite eine Treppe. */
record Pit(Area area, int top, List<Stone> original, int dug, int exhausted, boolean abandoned) {

    record Stone(String block, String cover) {
        Stone {
            if (block == null || block.isBlank() || cover == null) {
                throw new IllegalArgumentException("Unvollständiger Boden");
            }
        }
    }

    record Cell(int x, int down, int z) {
    }

    static final List<Cell> ORDER = order();
    static final int SIZE = ORDER.size();
    private static final int DAYS = 5;

    Pit {
        original = List.copyOf(original);
        if (area.width() != 9 || area.depth() != 7 || original.size() != SIZE || dug < 0 || dug > SIZE
            || dug == SIZE && exhausted < 0) {
            throw new IllegalArgumentException("Unvollständige Grube");
        }
    }

    private static List<Cell> order() {
        List<Cell> cells = new ArrayList<>();
        for (int down = 0; down < 4; down++) {
            for (int x = down; x < 9; x++) {
                for (int z = 0; z < 7; z++) {
                    cells.add(new Cell(x, down, z));
                }
            }
        }
        return List.copyOf(cells);
    }

    /** Die Datei enthält schon den nächsten Schlag, der Chunk genau die sichtbare Schicht. */
    Pit resume(int[] mark) {
        if (mark == null) {
            return new Pit(area, top, original, 0, -1, abandoned);
        }
        if (mark.length != 2 || mark[0] < 0 || mark[0] > SIZE || mark[0] == SIZE && mark[1] < 0) {
            return leave(mark.length == 2 ? Math.max(0, mark[1]) : 0);
        }
        return new Pit(area, top, original, mark[0], mark[1], abandoned);
    }

    int[] mark() {
        return new int[] {abandoned ? -1 : dug, exhausted};
    }

    boolean open() {
        return !abandoned && exhausted < 0;
    }

    /** Von der Mitte der vorigen Reihe reicht die Hacke an alle sieben Blöcke. */
    Cell stand() {
        Cell next = ORDER.get(dug);
        if (crossesRow()) {
            return new Cell(next.x, next.down + 1, 3);
        }
        return new Cell(next.x - 1, next.down + (next.x > next.down ? 1 : 0), 3);
    }

    int end() {
        return dug + 7 - dug % 7 + (crossesRow() ? 3 : 0);
    }

    /** Nach einem Abbruch die kurze Restreihe mit den ersten drei Steinen der nächsten verbinden. */
    private boolean crossesRow() {
        return dug % 7 >= 4 && ORDER.get(dug).x < 8;
    }

    Pit cut(int day, Stone stone) {
        List<Stone> blocks = new ArrayList<>(original);
        blocks.set(dug, stone);
        return new Pit(area, top, blocks, dug + 1, dug + 1 == SIZE ? day : -1, false);
    }

    int due(int day) {
        return exhausted < 0 || abandoned ? 0 : Math.max(0, dug - SIZE * (DAYS - Math.clamp(day - exhausted, 0, DAYS)) / DAYS);
    }

    boolean forgotten(int day) {
        return abandoned && day - exhausted >= DAYS;
    }

    Pit filled() {
        return new Pit(area, top, original, dug - 1, dug == 1 ? -1 : exhausted, abandoned);
    }

    /** Ab jetzt gehört sie den Spielern. Der Ort wartet einige Tage und sucht dann woanders. */
    Pit leave(int day) {
        return new Pit(area, top, original, dug, day, true);
    }
}
