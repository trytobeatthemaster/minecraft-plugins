package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Fasst viele Läufe zusammen und stellt sie den Zielwerten aus dem Plan gegenüber. */
final class Report {

    /** @param duty Pflicht vor dem Anschluss an die Welt */
    record Line(String name, boolean duty, String target, String value, boolean reached) {
    }

    private final Map<String, List<Double>> values = new LinkedHashMap<>();
    private final Map<Counters.What, Integer> counts = new EnumMap<>(Counters.What.class);
    private final Set<String> works = new HashSet<>();
    private final Set<String> strands = new HashSet<>();
    private final List<String> firsts = new ArrayList<>();
    private final List<String> orders = new ArrayList<>();
    private int worlds;
    private int withCity;
    private int manyCities;
    private int earlyCities;
    private int fewest = 99;
    private int motions;
    private int accepted;
    private int opposed;
    private int close;
    private int longestSoup;
    private int longestProject;
    private int gaveUp;
    private int tooMany;
    private int tooSoon;
    private int empty;
    private int begun;

    synchronized void add(Gauge gauge, State state) {
        worlds++;
        gauge.values.forEach((name, list) -> values.computeIfAbsent(name, unknown -> new ArrayList<>()).addAll(list));
        for (Counters.What what : Counters.What.values()) {
            counts.merge(what, state.counters().get(what), Integer::sum);
        }
        works.addAll(gauge.builtWorks);
        strands.addAll(gauge.strands);
        firsts.addAll(gauge.firsts);
        orders.addAll(gauge.orders);
        withCity += gauge.cities > 0 ? 1 : 0;
        manyCities += gauge.cities > 1 ? 1 : 0;
        earlyCities += gauge.earlyCities;
        fewest = Math.min(fewest, gauge.fewest);
        motions += gauge.motions;
        accepted += gauge.accepted;
        opposed += gauge.opposed;
        close += gauge.close;
        longestSoup = Math.max(longestSoup, gauge.longestSoup);
        longestProject = Math.max(longestProject, gauge.longestProject);
        gaveUp += gauge.gaveUp;
        tooMany += gauge.tooMany;
        tooSoon += gauge.tooSoon;
        empty += gauge.empty;
    }

    double mean(String name) {
        return values.getOrDefault(name, List.of()).stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    double part(String name, double share) {
        List<Double> sorted = values.getOrDefault(name, List.of()).stream().sorted().toList();
        return sorted.isEmpty() ? 0 : sorted.get((int) Math.min(sorted.size() - 1, share * sorted.size()));
    }

    double cityShare() {
        return withCity / (double) worlds;
    }

    List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        double settlements = Math.max(1, values.getOrDefault("bauten", List.of()).size());
        double setbacks = Math.max(1, count(Counters.What.ABGEWEHRT) + count(Counters.What.GLIMPFLICH) + count(Counters.What.TEUER));
        double projects = Math.max(1, values.getOrDefault("dauer", List.of()).size() + gaveUp);
        lines.add(new Line("Bewohner je Ort, kleinster Wert", true, "nie unter 5", "" + fewest, fewest >= 5));
        lines.add(new Line("Zuzug über die Obergrenze", true, "0", "" + tooMany, tooMany == 0));
        line(lines, "Suppentage", true, "unter 2 %", 100 * mean("suppe"), 0, 2, "%");
        lines.add(new Line("längste Suppenzeit", true, "höchstens 4", "" + longestSoup, longestSoup <= 4));
        line(lines, "aufgegebene Vorhaben", true, "unter 2 %", 100 * gaveUp / projects, 0, 2, "%");
        lines.add(new Line("längstes Vorhaben in Tagen", true, "keines über 24", "" + longestProject, longestProject <= 24));
        line(lines, "Beschluss bis fertig, Median", true, "2 bis 6", part("dauer", 0.5), 2, 6, "");
        line(lines, "fertige Bauten je Ort und Abend", true, "0,7 bis 1,5", mean("bauten"), 0.7, 1.5, "");
        line(lines, "Orte nie länger als 36 Tage ohne Richtfest", true, "ab 95 %", 100 * mean("pause"), 95, 100, "%");
        line(lines, "Anträge angenommen", true, "60 bis 85 %", 100.0 * accepted / motions, 60, 85, "%");
        line(lines, "mit mindestens einem Gegner", true, "50 bis 80 %", 100.0 * opposed / motions, 50, 80, "%");
        line(lines, "knapp", false, "25 bis 50 %", 100.0 * close / motions, 25, 50, "%");
        line(lines, "gleiches Vorhaben hintereinander", true, "höchstens 2", part("folge", 1), 0, 2, "");
        line(lines, "nach 140 Tagen einmal gewonnen", true, "ab 95 %", 100 * mean("gewonnen"), 95, 100, "%");
        line(lines, "Fehden je Ort", false, "8 bis 18", mean("fehden"), 8, 18, "");
        line(lines, "Dauer einer Fehde", false, "4 bis 8", count(Counters.What.FEHDE_TAGE)
            / Math.max(1.0, count(Counters.What.FEHDE_VORBEI)), 4, 8, "");
        line(lines, "Fortzug je Ort", false, "1 bis 5", mean("fort"), 1, 5, "");
        line(lines, "neue Fäden je Ort und Abend", true, "0,8 bis 1,3", mean("faeden"), 0.8, 1.3, "");
        line(lines, "verschiedene Fäden nach 288 Tagen, Median", true, "ab 13", part("arten", 0.5), 13, 18, "");
        line(lines, "Fäden mit Merkzeichen", false, "40 bis 75 %", 100 * count(Counters.What.FADEN_KETTE)
            / Math.max(1, mean("faeden") * settlements * Gauge.DAYS / 12), 40, 75, "%");
        lines.add(new Line("Rückschläge zu dicht hintereinander", true, "0", "" + tooSoon, tooSoon == 0));
        line(lines, "Rückschläge abgewehrt", false, "35 bis 55 %", 100 * count(Counters.What.ABGEWEHRT) / setbacks, 35, 55, "%");
        line(lines, "Rückschläge glimpflich", false, "30 bis 45 %", 100 * count(Counters.What.GLIMPFLICH) / setbacks, 30, 45, "%");
        line(lines, "Rückschläge teuer", false, "10 bis 25 %", 100 * count(Counters.What.TEUER) / setbacks, 10, 25, "%");
        line(lines, "verschiedene Reihenfolgen der ersten 6", true, "ab 60 %",
            100.0 * new HashSet<>(orders).size() / orders.size(), 60, 100, "%");
        Map.Entry<String, Long> first = firsts.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
            .entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow();
        line(lines, "häufigster erster Bau (" + first.getKey() + ")", false, "unter 50 %", 100.0 * first.getValue() / firsts.size(),
            0, 50, "%");
        line(lines, "Vorräte zwischen 10 und 90 %", false, "ab 60 %", 100 * mean("vorrat"), 60, 100, "%");
        lines.add(new Line("Städte nach 72 Tagen", true, "0", "" + earlyCities, earlyCities == 0));
        lines.add(new Line("Welten mit mehr als einer Stadt", true, "0", "" + manyCities, manyCities == 0));
        line(lines, "Welten mit Stadt nach 288 Tagen", true, "50 bis 85 %", 100.0 * withCity / worlds, 50, 85, "%");
        line(lines, "Tage ohne Rat und Fadenschritt", true, "ab 40 %", 100 * mean("ruhe"), 40, 100, "%");
        lines.add(new Line("leere oder kaputte Sätze", true, "0", "" + empty, empty == 0));
        return lines;
    }

    private double count(Counters.What what) {
        return counts.getOrDefault(what, 0);
    }

    private static void line(List<Line> lines, String name, boolean duty, String target, double value, double from, double to,
                             String unit) {
        lines.add(new Line(name, duty, target, String.format(Locale.GERMANY, "%.1f%s", value, unit.isEmpty() ? "" : " " + unit),
            value >= from && value <= to));
    }

    Set<String> works() {
        return Set.copyOf(works);
    }

    Set<String> strands() {
        return Set.copyOf(strands);
    }

    String table(String title) {
        StringBuilder text = new StringBuilder("## " + title + " (" + worlds + " Welten, "
            + values.getOrDefault("bauten", List.of()).size() + " Orte)\n\n| | Messung | Ziel | Wert | |\n|---|---|---|---|---|\n");
        for (Line line : lines()) {
            text.append("| ").append(line.duty() ? "**P**" : "").append(" | ").append(line.name()).append(" | ").append(line.target())
                .append(" | ").append(line.value()).append(" | ").append(line.reached() ? "" : "**verfehlt**").append(" |\n");
        }
        return text.append(String.format(Locale.GERMANY, "%nChronik je Ort und Abend %.1f, verbaute Lasten %.1f, "
            + "Leute am Ende %.1f (%.0f bis %.0f), Rückschläge je Ort und Abend %.2f, Reisen %.0f je Ort%n",
            mean("chronik"), mean("lasten"), mean("leute"), part("leute", 0),
            part("leute", 1), mean("rueck"), count(Counters.What.HANDEL) / Math.max(1, values.get("bauten").size()))).toString();
    }
}
