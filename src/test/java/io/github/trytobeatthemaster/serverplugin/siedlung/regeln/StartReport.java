package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/** Viele Läufe des Startorts gegen die Zielwerte. */
final class StartReport {

    /** Vom zehnten bis zum fünfzehnten Abend soll ein Städtchen dastehen */
    static final int TOWN_FROM = 30;
    static final int TOWN_TO = Growth.MOST_HOUSES;

    /** @param duty Pflicht im Test */
    record Line(String name, boolean duty, String target, String value, boolean reached) {
    }

    private final List<StartGauge> runs = new ArrayList<>();

    synchronized void add(StartGauge run) {
        runs.add(run);
    }

    int size() {
        return runs.size();
    }

    double mean(ToDoubleFunction<StartGauge> value) {
        return runs.stream().mapToDouble(value).average().orElse(0);
    }

    private int part(ToIntFunction<StartGauge> value, double share) {
        List<Integer> sorted = runs.stream().map(value::applyAsInt).sorted().toList();
        return sorted.get((int) Math.min(sorted.size() - 1, share * sorted.size()));
    }

    int median(ToIntFunction<StartGauge> value) {
        return part(value, 0.5);
    }

    private double sum(ToDoubleFunction<StartGauge> value) {
        return runs.stream().mapToDouble(value).sum();
    }

    private double share(java.util.function.Predicate<StartGauge> test) {
        return 100.0 * runs.stream().filter(test).count() / runs.size();
    }

    /** Anteil der ersten 15 Abende, an denen etwas Neues zu sehen war. */
    private double evenings(boolean finished) {
        int seen = 0;
        for (StartGauge run : runs) {
            for (int evening = 1; evening <= StartGauge.FIRST; evening++) {
                seen += (finished ? run.finished : run.news)[evening] > 0 ? 1 : 0;
            }
        }
        return 100.0 * seen / (runs.size() * StartGauge.FIRST);
    }

    /** Anteil der ersten 15 Abende, an denen ein Bau dazukam, wo vorher keiner war. */
    private double fresh() {
        int seen = 0;
        for (StartGauge run : runs) {
            for (int evening = 1; evening <= StartGauge.FIRST; evening++) {
                seen += run.works[evening] > run.works[evening - 1] ? 1 : 0;
            }
        }
        return 100.0 * seen / (runs.size() * StartGauge.FIRST);
    }

    private int longestGap() {
        int longest = 0;
        for (StartGauge run : runs) {
            int gap = 0;
            for (int evening = 1; evening <= StartGauge.EVENINGS; evening++) {
                gap = run.finished[evening] > 0 ? 0 : gap + 1;
                longest = Math.max(longest, gap);
            }
        }
        return longest;
    }

    List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        add(lines, "Städtchen (30 bis 44 Bauten) an Abend 15", true, "ab 90 %",
            share(run -> run.houses[15] >= TOWN_FROM && run.houses[15] <= TOWN_TO), 90, 100, "%");
        add(lines, "30 Bauten erreicht an Abend, Mitte", true, "8 bis 13",
            Math.ceil(median(run -> run.townDay < 0 ? 999 : run.townDay) / 12.0), 8, 13, "");
        add(lines, "ohne verfallene Häuser schon 30 Bauten an Abend 15", false, "nur zum Vergleich",
            share(run -> run.usable[15] >= TOWN_FROM), 0, 100, "%");
        add(lines, "ohne verfallene Häuser an Abend 15, Mitte", false, "nur zum Vergleich", median(run -> run.usable[15]), 0, 44, "");
        add(lines, "frühestens an Abend", false, "ab 7", Math.ceil(part(run -> run.townDay < 0 ? 999 : run.townDay,
            0) / 12.0), 7, 99, "");
        add(lines, "Bauten an Abend 30, Mitte", true, "36 bis 44", median(run -> run.houses[30]), 36, 44, "");
        add(lines, "Richtfeste je Abend, Abend 1 bis 15", false, "2,6 bis 4,2", mean(run -> many(run, 1, 15)) / 15, 2.6, 4.2, "");
        add(lines, "Richtfeste je Abend, Abend 19 bis 30", true, "0,7 bis 1,8", mean(run -> many(run, 19, 30)) / 12,
            0.7, 1.8, "");
        add(lines, "offene Baustellen, höchstens", true, "3",
            runs.stream().mapToInt(run -> run.mostSites).max().orElse(0), 0, 3, "");
        add(lines, "Abende 1 bis 15 mit Richtfest", true, "ab 95 %", evenings(true), 95, 100, "%");
        add(lines, "Abende 1 bis 15 mit einem Neubau", true, "ab 90 %", fresh(), 90, 100, "%");
        add(lines, "Abende 1 bis 15 mit etwas Neuem", true, "ab 99 %", evenings(false), 99, 100, "%");
        add(lines, "längste Folge von Abenden ohne Richtfest", false, "höchstens 3", longestGap(), 0, 3, "");
        add(lines, "wenigste Bewohner", true, "ab 5", runs.stream().mapToInt(run -> run.fewest).min().orElse(0), 5, 99, "");
        add(lines, "meiste Bewohner", true, "höchstens 36, Kinder dürfen darüber",
            runs.stream().mapToInt(run -> run.most).max().orElse(0), 0, 39, "");
        add(lines, "meiste Bewohner der Welt", true, "höchstens 120",
            runs.stream().mapToInt(run -> run.mostInWorld).max().orElse(0), 0, 120, "");
        add(lines, "Suppentage", true, "unter 2 %", 100 * mean(run -> run.soup / 360.0), 0, 2, "%");
        add(lines, "längste Suppenzeit in Tagen", true, "höchstens 4",
            runs.stream().mapToInt(run -> run.longestSoup).max().orElse(0), 0, 4, "");
        add(lines, "aufgegebene Vorhaben je Ort", true, "unter 0,5", mean(run -> run.gaveUp), 0, 0.5, "");
        add(lines, "Beschluss bis fertig in Tagen, Mitte", true, "2 bis 8", duration(), 2, 8, "");
        add(lines, "Anträge angenommen", true, "60 bis 85 %",
            100 * sum(run -> run.accepted) / sum(run -> run.motions), 60, 85, "%");
        add(lines, "mit mindestens einem Gegner", true, "50 bis 90 %",
            100 * sum(run -> run.opposed) / sum(run -> run.motions), 50, 90, "%");
        add(lines, "Fehden bis Abend 15", true, "3 bis 13", mean(run -> run.feuds), 3, 13, "");
        add(lines, "Stadt an Abend, Mitte", false, "höchstens 18", Math.ceil(median(run -> run.cityDay) / 12.0), 0, 18, "");
        add(lines, "Rückschläge bis Abend 15", true, "ab 2", mean(run -> run.setbacks), 2, 15, "");
        add(lines, "Markt offen an Abend, Mitte", true, "höchstens 10",
            Math.ceil(median(run -> run.firstDay.getOrDefault("markt", 999)) / 12.0), 0, 10, "");
        add(lines, "Stadt frühestens nach Tagen", true, "ab 72",
            runs.stream().mapToInt(run -> run.cityDay).min().orElse(0), 72, 999, "");
        add(lines, "Reihenfolge der ersten 6 Bauten verschieden", true, "ab 60 %",
            100.0 * runs.stream().map(run -> run.order).distinct().count() / runs.size(), 60, 100, "%");
        add(lines, "leere oder kaputte Sätze", true, "0", sum(run -> run.empty), 0, 0, "");
        return lines;
    }

    private static int many(StartGauge run, int from, int to) {
        int sum = 0;
        for (int evening = from; evening <= to; evening++) {
            sum += run.finished[evening];
        }
        return sum;
    }

    private int duration() {
        List<Integer> all = runs.stream().flatMap(run -> run.durations.stream()).sorted().toList();
        return all.isEmpty() ? 0 : all.get(all.size() / 2);
    }

    private static void add(List<Line> lines, String name, boolean duty, String target, double value, double from, double to, String unit) {
        String text = value == Math.rint(value) && unit.isEmpty() ? String.valueOf((long) value) : String.format(Locale.GERMANY, "%.1f", value);
        lines.add(new Line(name, duty, target, text + (unit.isEmpty() ? "" : " " + unit), value >= from && value <= to));
    }

    String table(String title) {
        StringBuilder text = new StringBuilder("## " + title + " (" + runs.size() + " Welten)\n\n| | Messung | Ziel | Wert | |\n|---|---|---|---|---|\n");
        for (Line line : lines()) {
            text.append("| ").append(line.duty() ? "**P**" : "").append(" | ").append(line.name()).append(" | ").append(line.target())
                .append(" | ").append(line.value()).append(" | ").append(line.reached() ? "" : "**verfehlt**").append(" |\n");
        }
        text.append("\n| Abend | Bauten Mitte | 8 von 10 Welten | Spanne | alles Gebaute | Leute | Richtfeste |\n|---|---|---|---|---|---|---|\n");
        for (int evening : new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 20, 25, 30}) {
            text.append(String.format(Locale.GERMANY, "| %d | %d | %d bis %d | %d bis %d | %d | %d | %.1f |%n", evening,
                median(run -> run.houses[evening]), part(run -> run.houses[evening], 0.1), part(run -> run.houses[evening], 0.9),
                part(run -> run.houses[evening], 0), part(run -> run.houses[evening], 1), median(run -> run.works[evening]),
                median(run -> run.people[evening]), mean(run -> run.finished[evening])));
        }
        Map<String, Integer> built = new TreeMap<>();
        runs.forEach(run -> run.built.forEach((work, count) -> built.merge(work, count, Integer::sum)));
        text.append("\nJe Ort in 30 Abenden gebaut: ").append(String.join(", ", built.entrySet().stream()
            .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
            .map(entry -> entry.getKey() + " " + String.format(Locale.GERMANY, "%.1f", entry.getValue() / (double) runs.size())).toList()));
        return text.append(String.format(Locale.GERMANY, "%nZugezogen bis Abend 15: %.1f, fortgezogen %.1f, aus dem Entwurf %.0f %% der Bauten, auf Bauplätzen des Plans %.0f %% der Häuser%n",
            mean(run -> run.arrivals), mean(run -> run.leavers), 100 * sum(run -> run.fromPlan) / Math.max(1, sum(run -> run.fresh)),
            100 * sum(run -> run.atItsPlace) / Math.max(1, sum(run -> run.freshHouses)))).toString();
    }
}
