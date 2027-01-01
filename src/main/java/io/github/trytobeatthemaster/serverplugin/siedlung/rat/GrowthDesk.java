package io.github.trytobeatthemaster.serverplugin.siedlung.rat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.trytobeatthemaster.serverplugin.siedlung.Ledger;
import io.github.trytobeatthemaster.serverplugin.siedlung.Pulse;
import io.github.trytobeatthemaster.serverplugin.siedlung.SettlementModule;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Bulletin;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/** Wie schnell ein Ort wächst: ansehen und ändern, für Admins und für KIs über denselben Weg. */
public final class GrowthDesk {

    public static final int LONGEST_REASON = 200;
    /** Ab hier kommt das Auge nicht mehr mit */
    static final int BRISK = 200;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM. HH:mm", Locale.GERMANY);

    private GrowthDesk() {
    }

    /** Nach Kennung oder Name, Groß- und Kleinschreibung egal. Leer, wenn es ihn nicht gibt. */
    public static Optional<Township> find(Collection<Township> towns, String name) {
        return towns.stream().filter(town -> town.id().equalsIgnoreCase(name) || town.town().name().equalsIgnoreCase(name)).findFirst();
    }

    /** null, wenn es keine erlaubte Zahl ist. */
    static Integer percent(String text) {
        String digits = text.endsWith("%") ? text.substring(0, text.length() - 1) : text;
        Integer percent = digits.matches("[0-9]{1,4}") ? Integer.valueOf(digits) : null;
        return percent == null || percent > Settlement.FASTEST_PACE ? null : percent;
    }

    /** Was diese Zahl bedeutet. */
    public static String meaning(int percent) {
        if (percent == 0) {
            return "Es wird nichts Neues beschlossen und nichts weitergebaut, und niemand zieht zu. Der Alltag geht weiter.";
        }
        return percent < BRISK ? "" : "So schnell sieht man nicht mehr jeden Bau entstehen. Oft bremst dann das Material, mehr als "
            + BRISK + " bringt deshalb nur noch wenig.";
    }

    /** "Wachstum 150 Prozent, seit 01.01. 12:30 von Tom: Grund". */
    public static String line(Township town) {
        String text = "Wachstum " + town.settlement().pace() + " Prozent";
        List<Ledger.PaceChange> changes = town.page().paces;
        return changes.isEmpty() ? text : text + ", " + describe(changes.getLast(), ZoneId.systemDefault());
    }

    static String describe(Ledger.PaceChange change, ZoneId zone) {
        return "seit " + TIME.format(Instant.parse(change.when()).atZone(zone)) + " von " + change.who() + ", vorher " + change.from()
            + (change.why().isEmpty() ? "" : ": " + change.why());
    }

    /** Für das Protokoll: ohne Zeilenumbrüche, und nicht länger als erlaubt. */
    public static String reason(String why) {
        String plain = why.replaceAll("\\p{Cntrl}+", " ").strip();
        return plain.length() > LONGEST_REASON ? plain.substring(0, LONGEST_REASON) : plain;
    }

    public static Ledger.PaceChange change(Township town, int percent, String who, String why) {
        return new Ledger.PaceChange(Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(), who, town.settlement().pace(), percent, reason(why));
    }

    // ---------------------------------------------------------------- Für KIs

    /** Alle Orte mit Kennung, Rang, Bauten, Leuten, laufenden Bauten und Wachstum. */
    public static JsonObject overview(SettlementModule module) {
        JsonObject json = new JsonObject();
        if (module.problem() != null) {
            json.addProperty("problem", module.problem());
        }
        Pulse pulse = module.pulse();
        if (pulse != null) {
            json.addProperty("village_day", pulse.realm().state().lastDay());
            json.addProperty("paused", pulse.resting());
        }
        JsonArray places = new JsonArray();
        module.towns().forEach(town -> places.add(place(module, town, pulse)));
        json.add("settlements", places);
        if (!module.unfounded().isEmpty()) {
            JsonArray open = new JsonArray();
            module.unfounded().forEach(open::add);
            json.add("not_founded_yet", open);
        }
        return json;
    }

    private static JsonObject place(SettlementModule module, Township town, Pulse pulse) {
        Settlement settlement = town.settlement();
        JsonObject json = new JsonObject();
        json.addProperty("id", town.id());
        json.addProperty("name", town.town().name());
        json.addProperty("rank", settlement.rank().title());
        json.addProperty("people", settlement.heads());
        json.addProperty("buildings", settlement.buildings().size());
        json.addProperty("ruins", settlement.buildings().stream().filter(Building::ruin).count());
        json.addProperty("food_days", Math.round(settlement.foodDays() * 10) / 10.0);
        json.addProperty("growth_percent", settlement.pace());
        if (!town.page().paces.isEmpty()) {
            Ledger.PaceChange last = town.page().paces.getLast();
            JsonObject change = new JsonObject();
            change.addProperty("when", last.when());
            change.addProperty("who", last.who());
            change.addProperty("from", last.from());
            change.addProperty("to", last.to());
            change.addProperty("reason", last.why());
            json.add("last_growth_change", change);
        }
        if (pulse != null) {
            JsonArray sites = new JsonArray();
            for (Bulletin.Building site : Bulletin.underway(pulse.realm(), town.id())) {
                JsonObject entry = new JsonObject();
                entry.addProperty("what", site.what());
                entry.addProperty("state", site.collecting() ? "sammelt Material" : "im Bau");
                entry.addProperty("percent", Math.round(site.share() * 100));
                sites.add(entry);
            }
            json.add("construction", sites);
        }
        List<String> problems = module.problems(town);
        if (!problems.isEmpty()) {
            json.addProperty("problems", problems.stream().limit(5).collect(Collectors.joining(" | ")));
        }
        return json;
    }
}
