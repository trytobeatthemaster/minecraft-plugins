package io.github.trytobeatthemaster.serverplugin.bewohner.leitung;

import io.github.trytobeatthemaster.serverplugin.auftrag.Sheet;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Masks;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Nur der Text geht hinaus. Die Ziele bleiben hier, bis die Antwort geprüft ist. */
public record Outlook(String text, Map<String, Target> names) {
    public static final int LIMIT = 8000;
    public static final List<String> DIRECTIONS = List.of("N", "NO", "O", "SO", "S", "SW", "W", "NW");
    private static final Pattern ID = Pattern.compile("(?i)[a-f0-9]{8}(?:-?[a-f0-9]{4}){3}-?[a-f0-9]{12}");
    private static final Pattern POSITION = Pattern.compile("(?i)(?:\\b[xyz]\\s*[:=]?\\s*)?[~^+-]?\\d+(?:\\.\\d+)?"
        + "(?:[, /;]+(?:[xyz]\\s*[:=]?\\s*)?[~^+-]?\\d+(?:\\.\\d+)?){1,2}"
        + "|\\b[xyz]\\s*[:=]?\\s*[-+]?\\d+(?:\\.\\d+)?");

    public Outlook {
        names = Map.copyOf(names);
    }

    public static Outlook capture(Spot here, String weather, boolean danger, List<Sheet> figures,
                                  Map<String, Spot> places, Masks masks) {
        Map<String, Target> names = new TreeMap<>();
        StringBuilder text = new StringBuilder(weather + ", Gefahr in der Nähe " + yes(danger)
            + "\nZiele: spieler, zuhause\n");
        places.entrySet().stream().filter(entry -> here.world().equals(entry.getValue().world()))
            .sorted(Comparator.comparingDouble(entry -> here.distance(entry.getValue()))).forEach(entry -> {
                String key = entry.getKey().toLowerCase(Locale.ROOT);
                if (text.length() < 950 && known(key, masks)) {
                    names.put(key, new Target.Place(key, entry.getValue()));
                    text.append(key).append(" ").append(way(here, entry.getValue())).append("\n");
                }
            });
        text.append("Figuren mit Können:\n");
        figures.stream().filter(sheet -> !sheet.role().equalsIgnoreCase("Kind") && sheet.spot().distance(here) <= 64)
            .sorted(Comparator.comparingDouble(sheet -> sheet.spot().distance(here))).filter(sheet -> known(sheet.id(), masks))
            .limit(16).forEach(sheet -> {
                String id = sheet.id().toLowerCase(Locale.ROOT);
                String skills = sheet.skills().stream().filter(Direction::allowed).sorted().map(Skill::word)
                    .collect(Collectors.joining(" "));
                String line = id + ", " + sheet.role() + ", " + sheet.mood() + ", " + sheet.doing() + ", "
                    + way(here, sheet.spot()) + ", beschäftigt " + yes(sheet.busy()) + ", " + skills;
                line = hide(line, masks);
                if (text.length() + line.length() <= 5100) {
                    names.put(id, new Target.Being(id, sheet.entity()));
                    text.append(line).append("\n");
                }
            });
        return new Outlook(text.toString(), names);
    }

    private static boolean known(String key, Masks masks) {
        return key.matches("[\\p{L}\\d_:-]{1,64}") && key.equals(hide(key, masks));
    }

    static String hide(String text, Masks masks) {
        return withoutNumbers(masks.hideTyped(text.replaceAll("[<>{}§\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}\\s]+", " ")).strip());
    }

    private static String withoutNumbers(String text) {
        return POSITION.matcher(ID.matcher(text).replaceAll("…")).replaceAll("…");
    }

    private static String yes(boolean value) {
        return value ? "ja" : "nein";
    }

    private static String way(Spot from, Spot to) {
        double angle = Math.atan2(to.x() - from.x(), from.z() - to.z());
        long distance = Math.round(from.distance(to));
        String direction = DIRECTIONS.get(Math.floorMod(Math.round(angle * 4 / Math.PI), DIRECTIONS.size()));
        return distance == 0 ? "hier" : distance + (distance == 1 ? " Block " : " Blöcke ") + direction;
    }

    String question(String goal, int round, String history, String error, Masks masks) {
        String start = "Ziel: " + goal.substring(0, Math.min(1000, goal.length())) + "\nRunde " + round + " von " + Leads.ROUNDS + "\n" + text;
        String fix = error.isEmpty() ? "" : "\nBitte berichtigen, weiterhin ohne " + Direction.FORBIDDEN + ": " + withoutNumbers(masks.hide(error));
        fix = fix.substring(0, Math.min(fix.length(), 1400));
        String before = withoutNumbers(masks.hide(history));
        int space = LIMIT - start.length() - fix.length();
        return start + before.substring(Math.max(0, before.length() - Math.max(0, space))) + fix;
    }

    /** Niemand da, der etwas übernehmen könnte. Dann lohnt keine Anfrage. */
    boolean deserted() {
        return names.values().stream().noneMatch(Target.Being.class::isInstance);
    }

    Target find(String name) {
        return names.get(name.toLowerCase(Locale.ROOT));
    }
}
