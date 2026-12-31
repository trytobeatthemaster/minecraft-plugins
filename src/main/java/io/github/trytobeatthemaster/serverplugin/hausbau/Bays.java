package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.ArrayList;
import java.util.List;

/** Achsen einer Wand: wo Ständer stehen und wie breit die Felder dazwischen sind. Immer spiegelgleich. */
record Bays(int length, List<Bay> fields) {

    /** Feld von from bis to, beide zwischen den Ständern. */
    record Bay(int from, int to) {

        int width() {
            return to - from + 1;
        }

        boolean holds(int u) {
            return u >= from && u <= to;
        }
    }

    boolean isPost(int u) {
        return fields.stream().noneMatch(field -> field.holds(u));
    }

    Bay at(int u) {
        return fields.stream().filter(field -> field.holds(u)).findFirst().orElse(null);
    }

    /** Das Feld gegenüber. */
    Bay mirror(Bay bay) {
        return at(length - 1 - bay.to());
    }

    static Bays of(int length, Dice dice) {
        List<int[]> choices = new ArrayList<>();
        for (int count = 1; count <= 5; count++) {
            collect(new int[count], 0, length - 2 - (count - 1), choices);
        }
        if (choices.isEmpty()) {
            return new Bays(length, List.of());
        }
        // Felder von zwei und drei Blöcken sehen am besten aus
        int[] best = null;
        double bestScore = -1;
        for (int[] choice : choices) {
            double score = 0;
            for (int width : choice) {
                score += width == 3 ? 1 : width == 2 ? 0.8 : width == 4 ? 0.4 : 0.25;
            }
            score = score / choice.length + dice.next() * 0.5;
            if (score > bestScore) {
                best = choice;
                bestScore = score;
            }
        }
        List<Bay> fields = new ArrayList<>();
        int at = 1;
        for (int width : best) {
            fields.add(new Bay(at, at + width - 1));
            at += width + 1;
        }
        return new Bays(length, List.copyOf(fields));
    }

    private static void collect(int[] widths, int index, int left, List<int[]> found) {
        int mirror = widths.length - 1 - index;
        if (index > mirror) {
            if (left == 0) {
                found.add(widths.clone());
            }
            return;
        }
        for (int width = 1; width <= 4; width++) {
            widths[index] = width;
            widths[mirror] = width;
            collect(widths, index + 1, left - (index == mirror ? width : 2 * width), found);
        }
    }
}
