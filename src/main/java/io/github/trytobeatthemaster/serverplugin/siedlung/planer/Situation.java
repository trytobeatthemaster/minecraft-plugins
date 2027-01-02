package io.github.trytobeatthemaster.serverplugin.siedlung.planer;

import com.google.gson.JsonObject;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.CatalogSheet;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.DraftCheck;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownDraft;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Land;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Bulletin;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Craft;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Good;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Intent;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Lot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Realm;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Sites;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Ein Morgen. Keine Namen aus Gebäuden, Anträgen oder Chronik übernehmen. */
public record Situation(int day, String rank, int people, double food, Map<Good, Integer> stock, List<Bulletin.Need> needs,
                        List<Goal> goals, Set<String> begun, Set<String> dropped, Set<String> players,
                        Drafts.Plan plan, Catalog catalog, Land land, Sites sites) {
    private static final List<String> COMPASS = List.of("O", "SO", "S", "SW", "W", "NW", "N", "NO");
    private static final Pattern WORD = Pattern.compile("[\\p{L}0-9_]+");
    public static final int LIMIT = 12_000;

    public static Situation capture(Realm realm, Settlement place, Drafts.Plan plan, Land land, Set<String> players) {
        Map<Good, Integer> stock = new EnumMap<>(Good.class);
        for (Good good : Good.values()) {
            stock.put(good, place.store().get(good));
        }
        return new Situation(realm.state().lastDay(), place.rank().title(), place.heads(), place.foodDays(), Map.copyOf(stock),
            List.copyOf(Bulletin.needs(realm, place.id())), realm.goals(place.id()), Set.copyOf(place.begun()), place.dropped(),
            Set.copyOf(players), plan, realm.catalog(), land, Sites.snapshot(realm, place, land.terrain()));
    }

    /** Noch derselbe Stand, gegen den der Nachtrag geprüft wurde? */
    public boolean current(Realm realm, Settlement place, Drafts.Plan active, Set<String> names) {
        return plan == active && sites.current(place.plan()) && day == realm.state().lastDay() && players.equals(names)
            && begun.equals(place.begun()) && dropped.equals(place.dropped()) && goals.equals(realm.goals(place.id()));
    }

    List<Intent> open() {
        return plan.town().plan().intents().stream().filter(intent -> intent.phase() > 0 && !begun.contains(intent.id())
            && !dropped.contains(intent.id())).toList();
    }

    boolean allowed(Work work) {
        return sites.allows(work) && work.craft() != Craft.WEG && work.craft() != Craft.MARKT && work.craft() != Craft.LATERNEN;
    }

    List<Lot> free() {
        return plan.town().plan().lots().stream().filter(sites::free).filter(lot -> land.lot(lot.id()).isPresent()).toList();
    }

    Area area(Goal goal) {
        return land.building(goal.number()).or(() -> land.lot(goal.lot())).orElseGet(() -> {
            int size = Math.max(3, catalog.find(goal.work()).map(Work::size).orElse(7));
            return Area.of(goal.x() - size / 2, goal.z() - size / 2, size, size);
        });
    }

    private static String direction(Area area) {
        double x = (area.minX() + area.maxX()) / 2.0;
        double z = (area.minZ() + area.maxZ()) / 2.0;
        return COMPASS.get(Math.floorMod(Math.round(Math.atan2(z, x) * 4 / Math.PI), 8)) + " " + Math.round(Math.hypot(x, z));
    }

    private static String identifier(String id) {
        return id.matches("[a-z][a-z0-9_]{0,63}") ? id : "…";
    }

    private static String describe(Intent intent) {
        return identifier(intent.id()) + " " + identifier(intent.work()) + (intent.count() > 1 ? " ×" + intent.count() : "") + " "
            + (intent.raises().isEmpty() ? intent.where().stream().map(Situation::identifier).collect(Collectors.joining("/"))
                : "Ausbau " + identifier(intent.raises()))
            + " " + TownDraft.PHASES.get(intent.phase()) + " " + intent.weight().name().toLowerCase(Locale.ROOT)
            + (intent.when() == Intent.When.IMMER ? "" : " bei " + intent.when().id())
            + (intent.after().isEmpty() ? "" : " nach " + intent.after().stream().map(Situation::identifier).collect(Collectors.joining(",")));
    }

    public List<String> proposals() {
        return open().stream().map(Situation::describe).map(this::anonymous).toList();
    }

    private String anonymous(String text) {
        return WORD.matcher(text).replaceAll(match -> {
            String word = match.group().toLowerCase(Locale.ROOT);
            return players.contains(word) || word.matches("[0-9a-f]{32}")
                || word.contains("_") && Arrays.stream(word.split("_")).anyMatch(players::contains) ? "…" : match.group();
        });
    }

    public String list() {
        JsonObject draft = plan.draft();
        List<String> lines = new ArrayList<>();
        lines.add("Dorftag " + Math.max(0, day) + ", " + rank + ", " + people + " Leute, Nahrung für " + Math.round(food) + " Tage");
        lines.add("Vorräte " + Arrays.stream(Good.values()).map(good -> good.title() + " " + stock.get(good))
            .collect(Collectors.joining(", ")));
        lines.add("Zur nächsten Stufe fehlen an Bauten " + sites.missing().stream().sorted().toList());
        lines.add("Engpässe beim Bau " + needs.stream().filter(need -> need.missing() > 0)
            .map(need -> need.good().title() + " " + need.missing()).toList());
        draft.getAsJsonArray("etappen").forEach(item -> {
            JsonObject phase = item.getAsJsonObject();
            String goal = phase.get("ziel").getAsString();
            if (DraftCheck.sentence(goal, players)) {
                lines.add("Ziel " + phase.get("id").getAsString() + " " + goal);
            }
        });
        for (String key : List.of("plaetze", "strassen")) {
            lines.add((key.equals("plaetze") ? "Plätze " : "Straßen ") + draft.getAsJsonArray(key).asList().stream()
                .map(item -> item.getAsJsonObject().get("id").getAsString()).toList());
        }
        draft.getAsJsonArray("frei").forEach(item -> {
            JsonObject free = item.getAsJsonObject();
            if (free.get("bis").getAsString().equals("immer")) {
                lines.add("Nie bebauen " + identifier(free.get("teil").getAsString()) + " (" + free.get("wofuer").getAsString() + ")");
            }
        });
        lines.add("Bauten und Baustellen, Richtung und Blöcke ab Glocke");
        for (Goal goal : goals) {
            boolean located = goal.x() != 0 || goal.z() != 0 || land.building(goal.number()).isPresent();
            lines.add(goal.number() + " " + identifier(goal.work()) + " Stufe " + goal.stage() + (goal.ruin() ? " Ruine" : "")
                + (goal.underway() ? " Baustelle " + Math.round(goal.share() * 100) + "%" : "")
                + (located ? " " + direction(area(goal)) : " ohne festen Ort"));
        }
        lines.add("Offene Vorhaben");
        open().forEach(intent -> lines.add(describe(intent)));
        lines.add("Erlaubte Bauten " + CatalogSheet.shortList(catalog.only(this::allowed)));
        plan.history().latest().stream().filter(note -> DraftCheck.sentence(note.reason(), players)
            && DraftCheck.sentence(note.what(), players))
            .forEach(note -> lines.add("Tag " + note.day() + " " + note.line()));
        lines.add("Freie Bauplätze, Lage und Blöcke ab Glocke");
        free().stream().collect(Collectors.groupingBy(lot -> lot.spot().id() + " an "
                + lot.near().stream().map(Situation::identifier).collect(Collectors.joining("/")), LinkedHashMap::new, Collectors.toList()))
            .forEach((where, lots) -> lines.add(where + ": " + lots.stream().map(lot -> land.lot(lot.id()).orElseThrow())
                .map(area -> area.width() + "×" + area.depth() + " " + direction(area)).collect(Collectors.joining(", "))));
        int number = 0;
        for (Area home : land.homes()) {
            lines.add("Spielerfläche P" + ++number + " " + home.width() + "×" + home.depth() + " " + direction(home));
        }
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            if (text.length() + line.length() + 2 > LIMIT) {
                text.append("…");
                break;
            }
            text.append(line).append('\n');
        }
        return anonymous(text.toString());
    }
}
