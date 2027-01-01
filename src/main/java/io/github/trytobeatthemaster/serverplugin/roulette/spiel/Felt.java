package io.github.trytobeatthemaster.serverplugin.roulette.spiel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Das Tischtuch: wo welches Feld liegt. u läuft längs über den Tisch, v von der Seite weg, an der die Zahlen richtig herum stehen.
 * Links liegt der Kessel. Alles in Blöcken.
 */
public final class Felt {

    public static final int LENGTH = 12;
    public static final int WIDTH = 4;
    /** Mitte und Radius des Kessels. */
    public static final double HUB_U = 2;
    public static final double HUB_V = 2;
    public static final double HUB_RADIUS = 1.75;

    private static final double ZERO = 4.2;
    private static final double GRID = 4.75;
    private static final double CELL_U = 0.55;
    private static final double CELL_V = 0.75;
    private static final double GRID_END = GRID + 12 * CELL_U;
    private static final double COLUMN_END = GRID_END + 0.5;
    private static final double EVEN_V = 0.2;
    private static final double DOZEN_V = 0.85;
    private static final double GRID_V = 1.5;
    private static final double GRID_TOP = GRID_V + 3 * CELL_V;
    /** So nah an einer Linie gilt sie, dann liegt der Einsatz auf beiden Feldern. */
    private static final double LINE_U = 0.13;
    private static final double LINE_V = 0.17;

    /** Ein Feld oder eine Linie: was es gilt, wo die Chips liegen und welche Fläche dazugehört. */
    public record Spot(Bet bet, double u, double v, double fromU, double fromV, double toU, double toV) {
    }

    /** Die aufgemalten Felder, also ohne die Linien dazwischen. */
    public static final List<Spot> FIELDS = fields();

    private Felt() {
    }

    private static List<Spot> fields() {
        List<Spot> fields = new ArrayList<>();
        fields.add(field("0", List.of(0), ZERO, GRID_V, GRID, GRID_TOP));
        for (int number = 1; number <= 36; number++) {
            double u = GRID + (number - 1) / 3 * CELL_U;
            double v = GRID_V + (number - 1) % 3 * CELL_V;
            fields.add(field("" + number, List.of(number), u, v, u + CELL_U, v + CELL_V));
        }
        for (int row = 0; row < 3; row++) {
            int first = row + 1;
            fields.add(field(first + ". Kolonne", range(0, 11).map(column -> first + 3 * column).boxed().toList(),
                GRID_END, GRID_V + row * CELL_V, COLUMN_END, GRID_V + (row + 1) * CELL_V));
        }
        for (int dozen = 0; dozen < 3; dozen++) {
            fields.add(field(dozen + 1 + ". Dutzend", range(12 * dozen + 1, 12 * dozen + 12).boxed().toList(),
                GRID + 4 * dozen * CELL_U, DOZEN_V, GRID + 4 * (dozen + 1) * CELL_U, GRID_V));
        }
        List<Bet> even = List.of(new Bet("1–18", range(1, 18).boxed().toList()),
            new Bet("Gerade", range(1, 36).filter(number -> number % 2 == 0).boxed().toList()),
            new Bet("Rot", range(1, 36).filter(number -> Wheel.color(number) == Wheel.Color.ROT).boxed().toList()),
            new Bet("Schwarz", range(1, 36).filter(number -> Wheel.color(number) == Wheel.Color.SCHWARZ).boxed().toList()),
            new Bet("Ungerade", range(1, 36).filter(number -> number % 2 == 1).boxed().toList()),
            new Bet("19–36", range(19, 36).boxed().toList()));
        for (int i = 0; i < even.size(); i++) {
            fields.add(field(even.get(i).title(), even.get(i).numbers(), GRID + 2 * i * CELL_U, EVEN_V, GRID + 2 * (i + 1) * CELL_U, DOZEN_V));
        }
        return List.copyOf(fields);
    }

    private static IntStream range(int from, int to) {
        return IntStream.rangeClosed(from, to);
    }

    private static Spot field(String title, List<Integer> numbers, double fromU, double fromV, double toU, double toV) {
        return new Spot(new Bet(title, numbers), (fromU + toU) / 2, (fromV + toV) / 2, fromU, fromV, toU, toV);
    }

    public static boolean isWheel(double u, double v) {
        return Math.hypot(u - HUB_U, v - HUB_V) <= HUB_RADIUS;
    }

    /** Worauf man dort setzt, leer neben den Feldern. */
    public static Optional<Spot> at(double u, double v) {
        boolean inRows = v >= GRID_V && v < GRID_TOP;
        if (inRows && u >= GRID - LINE_U && u < GRID_END) {
            return Optional.of(onNumbers(u, v));
        }
        return FIELDS.stream().filter(field -> u >= field.fromU && u < field.toU && v >= field.fromV && v < field.toV).findFirst();
    }

    private static Spot onNumbers(double u, double v) {
        int column = Math.clamp((int) Math.floor((u - GRID) / CELL_U), 0, 11);
        double inU = u - GRID - column * CELL_U;
        int row = Math.clamp((int) Math.floor((v - GRID_V) / CELL_V), 0, 2);
        double inV = v - GRID_V - row * CELL_V;
        int firstColumn = column;
        int lastColumn = column;
        if (inU < LINE_U) {
            // Links von der ersten Reihe liegt die Null, hier als Reihe -1
            firstColumn--;
        } else if (inU > CELL_U - LINE_U && column < 11) {
            lastColumn++;
        }
        boolean border = inV < LINE_V && row == 0 || inV > CELL_V - LINE_V && row == 2;
        int firstRow = row;
        int lastRow = row;
        if (border) {
            firstRow = 0;
            lastRow = 2;
        } else if (inV < LINE_V) {
            firstRow--;
        } else if (inV > CELL_V - LINE_V) {
            lastRow++;
        }
        List<Integer> numbers = new ArrayList<>();
        if (firstColumn < 0) {
            numbers.add(0);
        }
        for (int c = Math.max(0, firstColumn); c <= lastColumn; c++) {
            for (int r = firstRow; r <= lastRow; r++) {
                numbers.add(3 * c + r + 1);
            }
        }
        double fromU = firstColumn < 0 ? ZERO : GRID + firstColumn * CELL_U;
        double toU = GRID + (lastColumn + 1) * CELL_U;
        double fromV = GRID_V + firstRow * CELL_V;
        double toV = GRID_V + (lastRow + 1) * CELL_V;
        double spotU = firstColumn == lastColumn ? (fromU + toU) / 2 : GRID + lastColumn * CELL_U;
        double spotV = border ? row == 0 ? GRID_V : GRID_TOP : (fromV + toV) / 2;
        return new Spot(new Bet(title(numbers), numbers), spotU, spotV, fromU, fromV, toU, toV);
    }

    private static String title(List<Integer> numbers) {
        String all = numbers.stream().map(String::valueOf).collect(Collectors.joining("/"));
        return switch (numbers.size()) {
            case 1 -> all;
            case 2 -> "Paar " + all;
            case 3 -> "Reihe " + all;
            case 4 -> "Ecke " + all;
            default -> "Doppelreihe " + numbers.getFirst() + "–" + numbers.getLast();
        };
    }
}
