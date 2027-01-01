package io.github.trytobeatthemaster.serverplugin.roulette.spiel;

import java.util.List;
import java.util.Set;

/** Der Kessel: europäisch, also eine Null, in der echten Reihenfolge der Fächer. */
public final class Wheel {

    public enum Color {
        ROT("Rot"), SCHWARZ("Schwarz"), NULL("Null");

        public final String title;

        Color(String title) {
            this.title = title;
        }
    }

    /** Im Uhrzeigersinn. */
    public static final List<Integer> ORDER = List.of(0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33,
        1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26);
    private static final Set<Integer> RED = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);

    private Wheel() {
    }

    public static Color color(int number) {
        return number == 0 ? Color.NULL : RED.contains(number) ? Color.ROT : Color.SCHWARZ;
    }

    /** Winkel der Fachmitte im Bogenmaß, im Uhrzeigersinn gezählt. */
    public static double angle(int number) {
        return 2 * Math.PI * ORDER.indexOf(number) / ORDER.size();
    }

    /** Etwa "17 Schwarz". */
    public static String describe(int number) {
        return number == 0 ? "0 Null" : number + " " + color(number).title;
    }
}
