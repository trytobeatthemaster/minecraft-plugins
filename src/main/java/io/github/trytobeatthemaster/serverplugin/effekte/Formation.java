package io.github.trytobeatthemaster.serverplugin.effekte;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;

/** Ein Bild aus Drohnen: Punkte in Blöcken, x von der Mitte nach rechts, y vom unteren Rand nach oben. */
record Formation(List<Dot> dots, boolean spins) {

    record Dot(double x, double y, double z, Material color) {
    }

    static final int MAX_TEXT = 12;
    /** Mehr Drohnen braucht kein Bild und kein erlaubter Text. */
    static final int MAX_DOTS = 260;
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final int GLYPH_WIDTH = 5;
    private static final int GLYPH_HEIGHT = 7;
    private static final int ONE_LINE = 8;
    private static final Material[] TEXT_COLORS = {Material.SEA_LANTERN, Material.OCHRE_FROGLIGHT};

    /** Je Zeichen sieben Zeilen von oben nach unten, je Zeile fünf Bit als Hexzahl. */
    private static final Map<Character, int[]> FONT = new HashMap<>();

    static {
        String font = """
            A 0E1111 1F111111;B 1E11111E11111E;C 0E11101010110E;D 1E11111111111E;E 1F10101E10101F;F 1F10101E101010
            G 0E11101711110F;H 1111111F111111;I 0E04040404040E;J 0702020202120C;K 11121418141211;L 1010101010101F
            M 111B1515111111;N 11111915131111;O 0E11111111110E;P 1E11111E101010;Q 0E11111115120D;R 1E11111E141211
            S 0F10100E01011E;T 1F040404040404;U 1111111111110E;V 11111111110A04;W 1111111515150A;X 11110A040A1111
            Y 1111110A040404;Z 1F01020408101F;0 0E11131519110E;1 040C040404040E;2 0E11010204081F;3 1F02040201110E
            4 02060A121F0202;5 1F101E0101110E;6 0608101E11110E;7 1F010204080808;8 0E11110E11110E;9 0E11110F01020C
            ! 04040404040004;? 0E110102040004;. 00000000000C0C;- 0000001F000000;+ 0004041F040400;: 000C0C000C0C00
            Ä 0A000E111F1111;Ö 0A000E1111110E;Ü 0A00111111110E;♥ 0A1F1F1F0E0400
            """;
        for (String entry : font.strip().split("[;\n]")) {
            String hex = entry.substring(2).replace(" ", "");
            int[] rows = new int[GLYPH_HEIGHT];
            for (int row = 0; row < GLYPH_HEIGHT; row++) {
                rows[row] = Integer.parseInt(hex.substring(row * 2, row * 2 + 2), 16);
            }
            FONT.put(entry.charAt(0), rows);
        }
    }

    /** So, wie der Text am Himmel steht. Was die Schrift nicht kennt, fällt weg. */
    static String clean(String text) {
        StringBuilder clean = new StringBuilder();
        for (char c : text.replace("<3", "♥").toUpperCase(Locale.GERMAN).toCharArray()) {
            if (c == ' ' || FONT.containsKey(c)) {
                clean.append(c);
            }
        }
        return clean.toString().strip().replaceAll(" +", " ");
    }

    /** Erwartet bereinigten Text. Lange Texte mit mehreren Wörtern stehen untereinander. */
    static Formation text(String text, double spacing) {
        String[] lines = text.length() > ONE_LINE ? text.split(" ") : new String[] {text};
        List<Dot> dots = new ArrayList<>();
        for (int line = 0; line < lines.length; line++) {
            double left = -((lines[line].length() * (GLYPH_WIDTH + 1) - 1) - 1) / 2.0;
            int bottom = (lines.length - 1 - line) * (GLYPH_HEIGHT + 2);
            for (int i = 0; i < lines[line].length(); i++) {
                char c = lines[line].charAt(i);
                int[] rows = FONT.getOrDefault(c, new int[GLYPH_HEIGHT]);
                Material color = c == '♥' ? Material.RED_CONCRETE : TEXT_COLORS[line % TEXT_COLORS.length];
                for (int row = 0; row < GLYPH_HEIGHT; row++) {
                    for (int column = 0; column < GLYPH_WIDTH; column++) {
                        if ((rows[row] >> (GLYPH_WIDTH - 1 - column) & 1) == 1) {
                            dots.add(new Dot((left + i * (GLYPH_WIDTH + 1) + column) * spacing,
                                (bottom + GLYPH_HEIGHT - 1 - row) * spacing, 0, color));
                        }
                    }
                }
            }
        }
        return new Formation(dots, false);
    }

    static Formation flake() {
        List<Dot> dots = new ArrayList<>();
        for (Shapes.Point point : Shapes.FLAKE) {
            dots.add(new Dot(point.x() * 9, 9 + point.y() * 9, 0,
                Math.hypot(point.x(), point.y()) > 0.55 ? Material.LIGHT_BLUE_CONCRETE : Material.SEA_LANTERN));
        }
        return new Formation(dots, true);
    }

    static Formation heart() {
        List<Dot> dots = new ArrayList<>();
        for (double scale : new double[] {8, 5.5, 3}) {
            for (Shapes.Point point : Shapes.HEART) {
                dots.add(new Dot(point.x() * scale, 8 + point.y() * scale, 0,
                    scale == 5.5 ? Material.PINK_CONCRETE : Material.RED_CONCRETE));
            }
        }
        return new Formation(dots, true);
    }

    static Formation tree() {
        List<Dot> dots = new ArrayList<>();
        int needles = 150;
        for (int i = 0; i < needles; i++) {
            double height = Math.pow((double) i / needles, 1.3);
            double radius = (1 - height) * 6.5;
            double angle = i * Math.PI * (3 - Math.sqrt(5));
            Material color = i % 7 == 0 ? Material.RED_CONCRETE
                : i % 7 == 3 ? Material.OCHRE_FROGLIGHT : Material.LIME_CONCRETE;
            dots.add(new Dot(Math.cos(angle) * radius, 3 + height * 14, Math.sin(angle) * radius, color));
        }
        for (int i = 0; i < 12; i++) {
            dots.add(new Dot(i % 2 - 0.5, i / 4, i / 2 % 2 - 0.5, Material.HONEYCOMB_BLOCK));
        }
        for (Shapes.Point point : Shapes.STAR) {
            dots.add(new Dot(point.x() * 1.6, 18.2 + point.y() * 1.6, 0, Material.OCHRE_FROGLIGHT));
        }
        return new Formation(dots, true);
    }

    static Formation snowman() {
        return pixels(
            "...DDDDD...",
            "...DDDDD...",
            "..RRRRRRR..",
            "...WWWWW...",
            "..WW.W.WW..",
            "..WWWOOWW..",
            "...WWWWW...",
            "..RRRRRRR..",
            ".WWWWDWWWW.",
            "WWWWWWWWWWW",
            "WWWWWDWWWWW",
            "WWWWWWWWWWW",
            ".WWWWWWWWW.");
    }

    static Formation reindeer() {
        return pixels(
            "N..N...N..N",
            "N.NN...NN.N",
            "NNN.....NNN",
            "..NN...NN..",
            "...BBBBB...",
            "BB.BBBBB.BB",
            ".BBB.B.BBB.",
            "...BBBBB...",
            "...BBBBB...",
            "...BRRRB...",
            "...BRRRB...",
            "....BBB....");
    }

    private static Formation pixels(String... rows) {
        double spacing = 1.2;
        List<Dot> dots = new ArrayList<>();
        for (int row = 0; row < rows.length; row++) {
            for (int column = 0; column < rows[row].length(); column++) {
                Material color = switch (rows[row].charAt(column)) {
                    case 'W' -> Material.SEA_LANTERN;
                    case 'R' -> Material.RED_CONCRETE;
                    case 'O' -> Material.ORANGE_CONCRETE;
                    case 'D' -> Material.BLUE_CONCRETE;
                    case 'B' -> Material.HONEYCOMB_BLOCK;
                    case 'N' -> Material.OCHRE_FROGLIGHT;
                    default -> null;
                };
                if (color != null) {
                    dots.add(new Dot((column - (rows[row].length() - 1) / 2.0) * spacing,
                        (rows.length - 1 - row) * spacing, 0, color));
                }
            }
        }
        return new Formation(dots, false);
    }

    /** Passender Gruß, wenn niemand einen eigenen Text angibt. */
    static String greeting(LocalDate date) {
        int day = date.getDayOfMonth();
        if (date.getMonth() == Month.DECEMBER) {
            return day <= 26 ? "FROHES FEST" : "FROHES NEUES";
        }
        return date.getMonth() == Month.JANUARY && day <= 7 ? "FROHES NEUES" : "LET IT SNOW";
    }

    /** Das Jahr, das an Silvester begrüßt wird. */
    static int newYear(LocalDate date) {
        return date.getMonth() == Month.DECEMBER ? date.getYear() + 1 : date.getYear();
    }

    static LocalDate today() {
        return LocalDate.now(ZONE);
    }
}
