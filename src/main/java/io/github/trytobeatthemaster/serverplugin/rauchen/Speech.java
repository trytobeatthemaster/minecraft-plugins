package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Wann in der Aufnahme eines Spruchs geredet wird, in Ticks. Danach bewegt sich der Kopf, zwischen den Sätzen und nach
 * der Pointe hält er still. Die Zeiten schreibt ressourcenpaket/stimmen.py in rauchen/stimmen.csv.
 *
 * @param talks Abschnitte, in denen etwas zu hören ist
 * @param cough der davon, in dem gehustet wird, sonst null
 */
public record Speech(List<Span> talks, Span cough) {

    static final String FILE = "/rauchen/stimmen.csv";
    static final String HUST = "*hust*";
    private static final String HEADER = "Kennung;";
    private static final int COUGH = 14;
    private static final int NOD = 9;
    private static final int LONG = 26;

    /** Von Tick bis Tick, das Ende gehört nicht mehr dazu. */
    public record Span(int from, int to) {

        boolean covers(int tick) {
            return tick >= from && tick < to;
        }

        static Span parse(String text) {
            String[] ends = text.split("-");
            return new Span(Integer.parseInt(ends[0]), Integer.parseInt(ends[1]));
        }
    }

    static Map<String, Speech> parse(List<String> lines) {
        Map<String, Speech> speeches = new HashMap<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith(HEADER)) {
                continue;
            }
            String[] parts = line.split(";", 3);
            speeches.put(parts[0], new Speech(Arrays.stream(parts[1].split(" ")).map(Span::parse).toList(),
                parts[2].isBlank() ? null : Span.parse(parts[2])));
        }
        return speeches;
    }

    /** Ohne Aufnahme aus der Länge des Textes geschätzt. */
    static Speech guess(String text) {
        int end = Math.max(12, Math.round(text.length() * 1.1f));
        if (!text.contains(HUST)) {
            return new Speech(List.of(new Span(0, end)), null);
        }
        int from = Math.min(Math.round(text.indexOf(HUST) * 1.1f), end - 1);
        Span cough = new Span(from, from + COUGH);
        return new Speech(List.of(new Span(0, Math.max(end, cough.to))), cough);
    }

    /** Ab hier ist es still. */
    int end() {
        return talks.getLast().to;
    }

    /** Wie weit der Kopf beim Reden nickt, in Grad: am Anfang jedes Satzes einmal, in langen noch einmal schwächer. */
    float nod(int tick) {
        for (Span talk : talks) {
            if (talk.covers(tick)) {
                int length = talk.to - talk.from;
                int since = tick - talk.from;
                // Nicht jedes Mal gleich stark
                float nod = bump(since) * (4 + talk.from % 4);
                return length < LONG ? nod : nod + 3 * bump(since - length * 3 / 5);
            }
        }
        return 0;
    }

    private static float bump(int tick) {
        return tick < 0 || tick > NOD ? 0 : (float) Math.sin(Math.PI * tick / NOD);
    }
}
