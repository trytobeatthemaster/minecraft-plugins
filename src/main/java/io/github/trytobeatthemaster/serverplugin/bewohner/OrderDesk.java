package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment.Part;
import io.github.trytobeatthemaster.serverplugin.auftrag.GroupRun;
import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.auftrag.Refusal;
import io.github.trytobeatthemaster.serverplugin.auftrag.Report;
import io.github.trytobeatthemaster.serverplugin.auftrag.Sheet;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.auftrag.Troupes;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Aufträge per Befehl. Alles von hier ist eine Probe: Niemand merkt sich etwas, und es läuft auch im Kreativmodus.
 */
final class OrderDesk {

    private static final String CLIENT = "probe";
    private static final int MOST = 6;
    private static final int SECONDS = 15 * 60;
    private static final Pattern COORDINATES = Pattern.compile("(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)");

    private record Running(GroupRun run, String who) {
    }

    private final Troupes troupes;
    private final Map<String, Running> running = new LinkedHashMap<>();
    private Prompter places = Prompter.NONE;
    private int lastId;

    OrderDesk(Troupes troupes) {
        this.troupes = troupes;
    }

    /** Bekannte Orte, Spieler und Figuren nach Namen. */
    void setPlaces(Prompter places) {
        this.places = places;
    }

    /**
     * @param tell bekommt jede Rückmeldung als Satz
     * @return was jetzt läuft
     * @throws IllegalArgumentException mit einem fertigen Satz, warum es nicht geht
     */
    String assign(String text, Consumer<String> tell) {
        if (running.size() >= MOST) {
            throw new IllegalArgumentException("Es laufen schon " + MOST + " Aufträge. Beenden mit /bewohner beenden");
        }
        List<Part> parts = OrderLine.parse(text, this::target);
        String id = "t" + ++lastId;
        GroupRun run = new GroupRun(GroupAssignment.probe(id, CLIENT, SECONDS, parts),
            troupes::find, report -> {
                if (report.last() && report.figure().isEmpty()) {
                    running.remove(id);
                }
                tell.accept(id + ": " + sentence(report));
            });
        // Vor dem Start eintragen, denn ein kurzer Auftrag kann sofort fertig sein
        running.put(id, new Running(run, parts.stream().map(Part::role).collect(Collectors.joining(", "))));
        Refusal refusal = run.start();
        if (refusal != null) {
            running.remove(id);
            throw new IllegalArgumentException(refusal.text());
        }
        return id + " läuft als Probe: " + run.cast().entrySet().stream().sorted(Map.Entry.comparingByKey())
            .map(entry -> entry.getKey().equals(entry.getValue()) ? entry.getKey() : entry.getKey() + " ist " + entry.getValue())
            .collect(Collectors.joining(", "));
    }

    private static String sentence(Report report) {
        return report.sentence().replaceFirst("^Gruppe", "Alles zusammen") + ".";
    }

    /** Wer für ein Beispiel infrage kommt, die Nächsten zuerst. */
    List<String> nearby(Location around, int count) {
        return troupes.near(new Spot(around.getWorld().getName(), around.getX(), around.getY(), around.getZ()), 48).stream()
            .map(Performer::sheet).filter(sheet -> !sheet.busy() && !sheet.role().equals("Kind")).limit(count).map(Sheet::id).toList();
    }

    private Target target(String name) {
        Matcher point = COORDINATES.matcher(name);
        if (point.matches()) {
            return new Target.Place(name, new Spot(SurvivalWorld.world().getName(), Double.parseDouble(point.group(1)),
                Double.parseDouble(point.group(2)), Double.parseDouble(point.group(3))));
        }
        Player player = Bukkit.getPlayerExact(name);
        if (player != null) {
            return new Target.Being(player.getName(), player.getUniqueId());
        }
        Performer performer = troupes.find(name);
        return performer != null ? performer.sheet().target() : places.place(name);
    }

    Map<String, Spot> places() {
        Map<String, Spot> known = new LinkedHashMap<>();
        for (String name : places.places()) {
            if (places.place(name) instanceof Target.Place place) {
                known.put(name, place.spot());
            }
        }
        return known;
    }

    String list() {
        return running.isEmpty() ? "Gerade läuft nichts." : running.entrySet().stream()
            .map(entry -> entry.getKey() + " (" + entry.getValue().who() + ")").collect(Collectors.joining(", "));
    }

    /** @param id null: alle. false, wenn es ihn nicht gibt */
    boolean cancel(String id) {
        if (id != null && !running.containsKey(id)) {
            return false;
        }
        List.copyOf(running.entrySet()).stream().filter(entry -> id == null || entry.getKey().equals(id))
            .forEach(entry -> entry.getValue().run().cancel(Reason.CANCELLED));
        return true;
    }

    void signal(String mark) {
        running.values().forEach(entry -> entry.run().signal(mark));
    }

    List<String> ids() {
        return List.copyOf(running.keySet());
    }

    Performer find(String id) {
        return troupes.find(id);
    }

    void close() {
        cancel(null);
    }
}
