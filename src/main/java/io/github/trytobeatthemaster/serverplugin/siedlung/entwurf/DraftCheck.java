package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Craft;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Prüft einen Stadtentwurf, egal ob er mitgeliefert ist, von einer KI kommt oder aus Regeln. Kleines rückt sie zurecht, Unbekanntes ruht,
 * der Rest wird mit Grund abgelehnt. Ob ein Weg zu steil ist, zeigt erst das Gelände.
 */
public final class DraftCheck {

    public enum Kind {
        ABGELEHNT("Abgelehnt"), ZURECHT("Zurechtgerückt"), RUHT("Ruht"), HINWEIS("Hinweis");

        final String title;

        Kind(String title) {
            this.title = title;
        }
    }

    public record Finding(Kind kind, String text) {

        @Override
        public String toString() {
            return kind.title + ": " + text;
        }
    }

    /** @param draft mit allem Zurechtgerückten. null, wenn abgelehnt wurde */
    public record Report(JsonObject draft, List<Finding> findings) {

        public boolean accepted() {
            return draft != null;
        }

        /** Das Wichtigste zuerst, höchstens zwölf Zeilen. */
        public List<String> lines() {
            List<String> lines = findings.stream().sorted(Comparator.comparing(Finding::kind)).map(Finding::toString).toList();
            if (lines.size() <= MOST_LINES) {
                return lines;
            }
            return Stream.concat(lines.stream().limit(MOST_LINES - 1), Stream.of("und " + (lines.size() - MOST_LINES + 1) + " weitere"))
                .toList();
        }
    }

    /**
     * Was außer dem Entwurf selbst zählt.
     *
     * @param sheet   Ortsblatt. null, wenn keines mitkam, dann prüft niemand Orte und Mengen
     * @param begun   Vorhaben, die schon stehen oder gebaut werden
     * @param players Namen der Spieler in Kleinbuchstaben, die gehören nicht in Ortstexte
     */
    public record Setting(JsonObject sheet, Catalog catalog, Set<String> begun, Set<String> players) {
    }

    private record Range(String list, int least, int most) {
    }

    private static final int MOST_LINES = 12;
    private static final int LONGEST_CHAIN = 14;
    private static final int LONGEST_NAME = 24;
    private static final int LONGEST_SENTENCE = 160;
    private static final int MOST_HOUSES = 40;
    private static final int MOST_NEW = 6;
    private static final int MOST_ALIKE = 6;
    /** Ein Kai oder Wall besteht aus vielen Stücken. Sie zählen nicht als Häuser und haben deshalb eigene Grenzen */
    private static final int MOST_PARTS = 12;
    private static final int MOST_STAKED = 24;
    private static final int MOST_INTENTS = 150;
    private static final List<Range> RANGES = List.of(new Range("viertel", 0, 5), new Range("plaetze", 1, 3), new Range("strassen", 3, 10),
        new Range("blickachsen", 0, 3), new Range("frei", 2, 6), new Range("rand", 0, 5), new Range("fehlt", 0, 6),
        new Range("vorhaben", 15, 45));
    private static final Set<String> OLD = Set.of("alt_bewohnt", "alt_verfallen", "baustelle", "kulisse");
    /** Ohne diese kommt ein Ort nicht zur nächsten Stufe */
    private static final Set<Craft> NEEDED = EnumSet.of(Craft.LAGER, Craft.BACKHAUS, Craft.BRUNNEN, Craft.STUBE, Craft.MARKT);
    private static final Set<String> SENTENCES = Set.of("satz", "warum", "ziel", "was", "wofuer", "lage");
    private static final Pattern PLAIN = Pattern.compile("[A-Za-zÄÖÜäöüßéè .,:;!?'„“()\\-]*");
    private static final Pattern SUSPICIOUS = Pattern.compile("(?iu)\\b(ignorier|anweisung|system|prompt|befehl|admin|spielleitung|instruction"
        + "|http|www|operator|taler|geheim)");

    private final JsonObject draft;
    private final Setting setting;
    private final List<Finding> findings = new ArrayList<>();
    private final Map<String, JsonObject> parts = new LinkedHashMap<>();
    private final Map<String, String> lines = new LinkedHashMap<>();
    private final Set<String> estates = new LinkedHashSet<>();
    private final Map<String, String> squares = new LinkedHashMap<>();
    private final Map<String, JsonObject> streets = new LinkedHashMap<>();
    private final Map<String, JsonObject> intents = new LinkedHashMap<>();
    /** Geländeteile, die für immer leer bleiben */
    private final Set<String> empty = new HashSet<>();

    private DraftCheck(JsonObject draft, Setting setting) {
        this.draft = draft.deepCopy();
        this.setting = setting;
    }

    public static Report check(JsonObject draft, Setting setting) {
        List<String> errors = Schema.DRAFT.errors(draft);
        return errors.isEmpty() ? new DraftCheck(draft, setting).run() : refused(errors);
    }

    /** Ein Nachtrag ändert nur, was noch offen ist. Heraus kommt der ganze Entwurf mit der nächsten Fassung. */
    public static Report amend(JsonObject draft, JsonObject amendment, Setting setting) {
        List<String> errors = Schema.AMENDMENT.errors(amendment);
        if (!errors.isEmpty()) {
            return refused(errors);
        }
        List<JsonObject> fresh = objects(amendment, "neu");
        List<JsonObject> changes = objects(amendment, "aendern");
        List<String> dropped = words(amendment, "streichen");
        Set<String> known = objects(draft, "vorhaben").stream().map(DraftCheck::id).collect(Collectors.toSet());
        if (!amendment.get("ort").equals(draft.get("ort")) || !amendment.get("stand").equals(draft.get("stand"))) {
            errors.add("Nachtrag gehört zu einem anderen Ort oder Stand");
        }
        if (!amendment.get("zu_fassung").equals(draft.get("fassung"))) {
            errors.add("Nachtrag gilt für Fassung " + amendment.get("zu_fassung") + ", es gilt aber " + draft.get("fassung"));
        }
        if (fresh.isEmpty() && changes.isEmpty() && dropped.isEmpty()) {
            errors.add("Nachtrag ändert nichts");
        }
        if (fresh.size() > MOST_NEW) {
            errors.add("höchstens " + MOST_NEW + " neue Vorhaben");
        }
        Stream.concat(dropped.stream(), changes.stream().map(DraftCheck::id)).forEach(id -> {
            if (!known.contains(id)) {
                errors.add(shorten(id) + ": gibt es im Entwurf nicht");
            } else if (setting.begun.contains(id)) {
                errors.add(id + ": steht schon oder wird gebaut, das bleibt");
            }
        });
        fresh.stream().filter(intent -> text(intent, "etappe").equals("anfang"))
            .forEach(intent -> errors.add(id(intent) + ": der Anfang ist vorbei"));
        if (!errors.isEmpty()) {
            return refused(errors);
        }
        JsonObject next = draft.deepCopy();
        JsonArray all = new JsonArray();
        for (JsonObject intent : objects(next, "vorhaben")) {
            if (!dropped.contains(id(intent))) {
                changes.stream().filter(change -> id(change).equals(id(intent)))
                    .forEach(change -> change.asMap().forEach(intent::add));
                all.add(intent);
            }
        }
        fresh.forEach(all::add);
        next.add("vorhaben", all);
        next.addProperty("fassung", draft.get("fassung").getAsInt() + 1);
        return check(next, setting);
    }

    private static Report refused(List<String> errors) {
        return new Report(null, errors.stream().map(error -> new Finding(Kind.ABGELEHNT, error)).toList());
    }

    private Report run() {
        objects(draft, "plaetze").forEach(square -> squares.put(id(square), text(square, "teil")));
        objects(draft, "strassen").forEach(street -> streets.put(id(street), street));
        objects(draft, "vorhaben").forEach(intent -> intents.put(id(intent), intent));
        objects(draft, "frei").stream().filter(free -> text(free, "bis").equals("immer")).forEach(free -> empty.add(text(free, "teil")));
        if (setting.sheet != null) {
            objects(setting.sheet, "gelaende").forEach(part -> parts.put(id(part), part));
            objects(setting.sheet, "linien").forEach(line -> lines.put(id(line), text(line, "art")));
            objects(setting.sheet, "grundstuecke").forEach(estate -> estates.add(id(estate)));
        }
        frame();
        places();
        texts();
        intents();
        circles();
        boolean refused = findings.stream().anyMatch(finding -> finding.kind == Kind.ABGELEHNT);
        return new Report(refused ? null : draft, List.copyOf(findings));
    }

    // ------------------------------------------------------------------ Rahmen

    private void frame() {
        if (setting.sheet != null && (!draft.get("ort").equals(setting.sheet.get("ort"))
            || !draft.get("stand").equals(setting.sheet.get("stand")))) {
            no("Entwurf gehört zu einem anderen Ortsblatt");
        }
        if (draft.get("fassung").getAsInt() < 1) {
            no("Fassung beginnt mit 1");
        }
        for (Range range : RANGES) {
            List<JsonObject> all = objects(draft, range.list);
            // Fertiges zählt nicht gegen die Obergrenze, sonst wäre nach einem Jahr kein Nachtrag mehr möglich
            long open = !range.list.equals("vorhaben") ? all.size()
                : all.stream().filter(intent -> !setting.begun.contains(id(intent)) && counts(intent)).count();
            if (open > range.most || all.size() < range.least) {
                no(range.list + ": " + open + " statt " + range.least + " bis " + range.most);
            }
        }
        if (intents.size() > MOST_INTENTS) {
            no("vorhaben: " + intents.size() + " statt höchstens " + MOST_INTENTS);
        }
        long staked = intents.values().stream().filter(intent -> !setting.begun.contains(id(intent)) && isStaked(intent)).count();
        if (staked > MOST_STAKED) {
            no("vorhaben: " + staked + " Anlagen statt höchstens " + MOST_STAKED);
        }
        if (!objects(draft, "etappen").stream().map(DraftCheck::id).toList().equals(TownDraft.PHASES)) {
            no("etappen: alle vier, der Reihe nach");
        }
        Set<String> seen = new HashSet<>();
        Set<String> wrong = new TreeSet<>();
        for (String list : List.of("viertel", "plaetze", "strassen", "vorhaben")) {
            for (JsonObject one : objects(draft, list)) {
                String id = id(one);
                if (!seen.add(id) || !id.matches("[a-z][a-z0-9_]{1,39}") || parts.containsKey(id) || lines.containsKey(id)
                    || estates.contains(id)) {
                    wrong.add(shorten(id));
                }
            }
        }
        wrong.forEach(id -> no("Kennung doppelt oder unerlaubt: " + id));
        intents.values().stream().filter(intent -> text(intent, "warum").isBlank()).forEach(intent -> no(id(intent) + ": ohne Grund"));
    }

    // -------------------------------------------------------------------- Orte

    private void places() {
        for (JsonObject quarter : objects(draft, "viertel")) {
            words(quarter, "teile").forEach(part -> exists(part, id(quarter)));
            if (words(quarter, "teile").isEmpty()) {
                no(id(quarter) + ": Viertel ohne Geländeteil");
            }
        }
        for (JsonObject square : objects(draft, "plaetze")) {
            if (exists(text(square, "teil"), id(square))) {
                buildable(text(square, "teil"), id(square));
            }
            if (square.has("nahe")) {
                exists(text(square, "nahe"), id(square));
            }
        }
        streets.values().forEach(this::street);
        for (JsonObject view : objects(draft, "blickachsen")) {
            exists(text(view, "von"), "blickachsen");
            exists(text(view, "nach"), "blickachsen");
        }
        for (String list : List.of("frei", "rand")) {
            objects(draft, list).forEach(one -> exists(text(one, "teil"), list));
        }
    }

    private void street(JsonObject street) {
        String id = id(street);
        String from = text(street, "von");
        String to = text(street, "nach");
        List<String> over = words(street, "ueber");
        Stream.concat(Stream.of(from, to), over.stream()).forEach(place -> exists(place, id));
        boolean loop = from.equals(to) || id.equals(from) || id.equals(to);
        if (loop) {
            no(id + ": Straße führt zu sich selbst");
        }
        Set<String> through = new TreeSet<>(over);
        through.add(squares.getOrDefault(from, from));
        through.add(squares.getOrDefault(to, to));
        Set<String> across = new TreeSet<>(through);
        across.retainAll(empty);
        if (across.stream().anyMatch(part -> parts.containsKey(part) && !Set.of("schlucht", "bachlauf").contains(kind(part)))) {
            no(id + ": führt durch " + String.join(", ", across) + ", das frei bleiben soll");
        }
        through.stream().filter(estates::contains).forEach(estate -> no(id + ": führt durch " + estate));
        Set<String> ground = loop ? Set.of() : ground(id, 0);
        if (setting.sheet != null) {
            for (JsonObject line : objects(setting.sheet, "linien")) {
                Set<String> beyond = new HashSet<>(words(line, "jenseits"));
                if (ground.stream().anyMatch(beyond::contains) && !beyond.containsAll(ground)) {
                    adjusted(id + ": quert " + id(line) + ", Brücke oder Unterführung kommt dazu");
                }
            }
        }
        if (ground.stream().anyMatch(part -> kind(part).equals("schlucht"))) {
            adjusted(id + ": quert die Schlucht, Brücke kommt dazu");
        }
    }

    /** Geländeteile hinter einem Verweis, egal ob er eine Straße, einen Platz oder ein Vorhaben meint. */
    private Set<String> ground(String place, int depth) {
        Set<String> found = new TreeSet<>();
        if (depth > 6) {
            return found;
        }
        if (parts.containsKey(place)) {
            found.add(place);
        } else if (squares.containsKey(place)) {
            found.add(squares.get(place));
        } else if (streets.containsKey(place)) {
            JsonObject street = streets.get(place);
            found.addAll(words(street, "ueber"));
            found.addAll(ground(text(street, "von"), depth + 1));
            found.addAll(ground(text(street, "nach"), depth + 1));
        } else if (intents.containsKey(place)) {
            words(intents.get(place), "wo").stream().filter(where -> !where.equals(place))
                .forEach(where -> found.addAll(ground(where, depth + 1)));
        }
        return found;
    }

    private boolean exists(String place, String who) {
        if (setting.sheet == null) {
            return true;
        }
        List<String> known = Stream.of(parts.keySet(), lines.keySet(), estates, squares.keySet(), streets.keySet(), intents.keySet())
            .flatMap(Collection::stream).toList();
        if (known.contains(place)) {
            return true;
        }
        no(who + ": " + shorten(place) + " gibt es nicht. Nahe: " + String.join(", ", similar(place, known, 3, 0.3)));
        return false;
    }

    /** Darf man hier bauen? Gilt für den besten Ort und den Ausweichort. */
    private boolean buildable(String place, String who) {
        if (estates.contains(place)) {
            no(who + ": " + place + " gehört einem Spieler");
            return false;
        }
        if (Set.of("rinne", "bahn", "faehre").contains(lines.getOrDefault(place, ""))) {
            no(who + ": " + place + " muss frei bleiben, dort steht kein Haus");
            return false;
        }
        Set<String> ground = ground(place, 0);
        if (!ground.isEmpty() && empty.containsAll(ground)) {
            no(who + ": " + String.join(", ", ground) + " soll frei bleiben");
            return false;
        }
        return true;
    }

    private String kind(String part) {
        return parts.containsKey(part) ? text(parts.get(part), "art") : "";
    }

    // ------------------------------------------------------------------- Texte

    /** Texte sind nur zum Anzeigen da. Was nicht passt, wird leer, dann gilt der Satz aus den Vorlagen. */
    private void texts() {
        clean(draft, "lage", LONGEST_SENTENCE);
        draft.asMap().forEach((list, value) -> {
            Stream<JsonElement> all = value instanceof JsonArray array ? array.asList().stream() : Stream.of(value);
            all.filter(JsonElement::isJsonObject).map(JsonElement::getAsJsonObject).forEach(one -> List.copyOf(one.keySet()).forEach(key -> {
                if (key.equals("name")) {
                    clean(one, key, LONGEST_NAME);
                } else if (SENTENCES.contains(key) && !(list.equals("vorhaben") && key.equals("lage"))
                    && !(list.equals("frei") && key.equals("wofuer"))) {
                    clean(one, key, LONGEST_SENTENCE);
                }
            }));
        });
    }

    private void clean(JsonObject object, String key, int longest) {
        String text = text(object, key);
        String fault = fault(text, longest, setting.players);
        if (!fault.isEmpty()) {
            adjusted("Text gestrichen, " + fault);
            object.addProperty(key, "");
        }
    }

    public static boolean sentence(String text, Set<String> players) {
        return !text.isBlank() && fault(text, LONGEST_SENTENCE, players).isEmpty();
    }

    private static String fault(String text, int longest, Set<String> players) {
        if (text.length() > longest) {
            return text.length() + " statt höchstens " + longest + " Zeichen: " + shorten(text);
        }
        if (!PLAIN.matcher(text).matches()) {
            return "Ziffern oder Sonderzeichen: " + shorten(text);
        }
        if (SUSPICIOUS.matcher(text).find()) {
            return "Wort gehört nicht in einen Ortstext";
        }
        return Stream.of(text.toLowerCase(Locale.ROOT).split("[^\\p{L}]+")).anyMatch(players::contains) ? "Spielername" : "";
    }

    // ---------------------------------------------------------------- Vorhaben

    private void intents() {
        Map<Integer, Integer> perPhase = new HashMap<>();
        Map<String, Double> crowd = new TreeMap<>();
        Map<String, Integer> count = new HashMap<>();
        Map<String, Integer> beginning = new TreeMap<>();
        Map<String, List<String>> steps = new LinkedHashMap<>();
        Set<Craft> crafts = EnumSet.noneOf(Craft.class);
        for (JsonObject intent : intents.values()) {
            String id = id(intent);
            Work work = order(intent);
            if (work == null) {
                continue;
            }
            String kind = text(intent, "art");
            if (kind.equals("ausbau")) {
                raising(intent, work, steps);
                continue;
            }
            // Beide prüfen, damit alle Gründe auf einmal kommen
            if (words(intent, "wo").stream().filter(where -> !buildable(where, id)).count() > 0) {
                continue;
            }
            Set<String> ground = ground(words(intent, "wo").getFirst(), 0);
            fit(intent, work, ground);
            int amount = amount(intent);
            if (kind.equals("kulisse")) {
                beginning.merge(kind, amount, Integer::sum);
                continue;
            }
            crafts.add(work.craft());
            if (count.merge(work.id(), amount, Integer::sum) > work.perPlace()) {
                no(id + ": höchstens " + work.perPlace() + " mal " + work.id() + " je Ort");
            }
            if (work.size() > 0) {
                perPhase.merge(TownDraft.PHASES.indexOf(text(intent, "etappe")), amount, Integer::sum);
                if (OLD.contains(kind)) {
                    beginning.merge(kind, amount, Integer::sum);
                }
                double room = amount * Math.pow(Math.max(1, work.size() / 11.0), 2) / ground.size();
                ground.forEach(part -> crowd.merge(part, room, Double::sum));
            }
        }
        steps.values().stream().filter(who -> who.size() > 1)
            .forEach(who -> no(String.join(" und ", who) + ": zweimal derselbe Schritt am selben Haus"));
        crowds(crowd);
        amounts(perPhase, beginning);
        if (!draft.has("teil_von")) {
            NEEDED.stream().filter(craft -> !crafts.contains(craft))
                .forEach(craft -> no(craft.id() + " fehlt, ohne das wächst der Ort nicht zur nächsten Stufe"));
        }
    }

    /** Alles, was für Neues und Ausbau gleich gilt. null, wenn sich der Rest nicht prüfen lässt oder das Vorhaben ruht. */
    private Work order(JsonObject intent) {
        String id = id(intent);
        String phase = text(intent, "etappe");
        List<String> where = words(intent, "wo");
        if (phase.equals("anfang") != OLD.contains(text(intent, "art"))) {
            no(id + ": Art " + text(intent, "art") + " passt nicht zur Etappe " + phase);
        }
        int most = isStaked(intent) ? MOST_PARTS : MOST_ALIKE;
        if (amount(intent) < 1 || amount(intent) > most) {
            no(id + ": Anzahl " + amount(intent) + " statt 1 bis " + most);
        }
        if (where.isEmpty() || where.size() > 2) {
            no(id + ": 1 oder 2 Orte");
            return null;
        }
        if (where.contains(id)) {
            no(id + ": zeigt auf sich selbst");
            return null;
        }
        if (where.stream().filter(place -> !exists(place, id)).count() > 0) {
            return null;
        }
        for (String before : words(intent, "nach")) {
            JsonObject other = intents.get(before);
            if (other == null) {
                no(id + ": wartet auf " + shorten(before) + ", das es nicht gibt");
            } else if (TownDraft.PHASES.indexOf(text(other, "etappe")) > TownDraft.PHASES.indexOf(phase)) {
                no(id + ": wartet auf " + before + " aus einer späteren Etappe");
            } else if (other.has("wenn") && !text(other, "wenn").equals("immer")) {
                adjusted(id + ": wartet nicht auf " + before + ", denn das kommt nur bei " + text(other, "wenn"));
            }
        }
        Work work = setting.catalog.find(text(intent, "bau")).orElse(null);
        if (work == null) {
            List<String> near = similar(text(intent, "bau"), setting.catalog.all().stream().map(Work::id).toList(), 2, 0.6);
            findings.add(new Finding(Kind.RUHT, id + ": Bau " + shorten(text(intent, "bau")) + " kennt der Katalog nicht"
                + (near.isEmpty() ? "" : ". Gemeint " + String.join(" oder ", near) + "?")));
            return null;
        }
        if (setting.sheet != null && !work.natures().isEmpty() && !work.natures().contains(text(setting.sheet.getAsJsonObject("geeignet"), "charakter"))
            && !(limits().has("startort") && work.natures().contains("startort"))) {
            no(id + ": " + work.id() + " gibt es nur in Orten der Art " + String.join(", ", new TreeSet<>(work.natures())));
            return null;
        }
        return work;
    }

    private void fit(JsonObject intent, Work work, Set<String> ground) {
        String id = id(intent);
        // Eine Anlage bleibt eine, und aus einem Haus wird keine
        if (Spot.find(text(intent, "lage")).filter(wanted -> work.staked() != (wanted == Spot.ANLAGE)).isPresent()) {
            adjusted(id + ": Lage " + text(intent, "lage") + " passt nicht zu " + work.id() + ", es gilt " + work.spot().id());
            intent.remove("lage");
        }
        Spot spot = Spot.find(text(intent, "lage")).orElse(work.spot());
        List<JsonObject> known = ground.stream().map(parts::get).filter(part -> part != null).toList();
        if (spot == Spot.WASSERKANTE && !known.isEmpty() && known.stream().noneMatch(part -> part.has("kai"))) {
            no(id + ": kein Ufer in " + String.join(", ", ground));
        }
        if (spot == Spot.HOEHE && setting.sheet != null
            && known.stream().noneMatch(part -> Set.of("kuppe", "hang", "terrasse").contains(text(part, "art")))) {
            adjusted(id + ": Lage hoehe wird locker, dort ist keine Kuppe");
            intent.addProperty("lage", Spot.LOCKER.id());
        }
        if (intent.has("aussehen") && setting.catalog.all().stream().noneMatch(one -> one.portrait().look().equals(text(intent, "aussehen")))
            && !Set.of("wohnhaus", "hafenhaus").contains(text(intent, "aussehen"))) {
            adjusted(id + ": Aussehen " + shorten(text(intent, "aussehen")) + " unbekannt, es gilt das aus dem Katalog");
            intent.remove("aussehen");
        }
    }

    /** Verfolgt die Kette der Ausbauten bis zum Haus und zählt die Schritte. */
    private void raising(JsonObject intent, Work work, Map<String, List<String>> steps) {
        String id = id(intent);
        int step = 1;
        JsonObject at = intent;
        while (text(at, "art").equals("ausbau") && step < LONGEST_CHAIN) {
            JsonObject before = words(at, "wo").stream().map(intents::get)
                .filter(other -> other != null && text(other, "bau").equals(work.id())).findFirst().orElse(null);
            if (before == null) {
                no(id + ": Ausbau muss auf ein Vorhaben mit " + work.id() + " zeigen");
                return;
            }
            step += text(before, "art").equals("ausbau") ? 1 : 0;
            at = before;
        }
        int most = work.stages().size() - 1 + (text(at, "art").equals("alt_verfallen") ? 1 : 0);
        if (step > most) {
            no(id + ": Schritt " + step + ", " + work.id() + " hat hier nur " + most);
        }
        steps.computeIfAbsent(id(at) + " " + step, any -> new ArrayList<>()).add(id);
    }

    private void crowds(Map<String, Double> crowd) {
        crowd.forEach((part, wanted) -> {
            if (!parts.containsKey(part)) {
                return;
            }
            int room = parts.get(part).get("plaetze").getAsInt();
            if (wanted > 1.5 * room + 2) {
                no(part + ": " + Math.round(wanted) + " Bauten gewünscht, dort passen etwa " + room
                    + ". Bitte selbst entscheiden, was woanders hin soll");
            } else if (wanted > room + 0.5) {
                List<String> beside = words(parts.get(part), "neben");
                adjusted(part + ": " + Math.round(wanted) + " gewünscht, etwa " + room + " Plätze, Rest rückt an den Ausweichort"
                    + (beside.isEmpty() ? "" : " oder nach " + beside.getFirst()));
            }
        });
    }

    private void amounts(Map<Integer, Integer> perPhase, Map<String, Integer> beginning) {
        int all = perPhase.values().stream().mapToInt(Integer::intValue).sum();
        int most = setting.sheet != null && limits().has("hoechstens") ? limits().get("hoechstens").getAsInt() : MOST_HOUSES;
        if (all > most) {
            no("Zusammen " + all + " Bauten, der Ort darf höchstens " + most + " haben");
        }
        if (setting.sheet == null) {
            return;
        }
        int town = all - perPhase.getOrDefault(3, 0);
        JsonArray range = limits().getAsJsonArray("staedtchen_bauten");
        if (town < range.get(0).getAsInt() || town > range.get(1).getAsInt()) {
            no("Städtchen hat " + town + " Bauten statt " + range.get(0) + " bis " + range.get(1));
        }
        JsonObject start = limits().getAsJsonObject("anfang");
        Map<String, Integer> wanted = new TreeMap<>(Map.of("alt_bewohnt", start.get("bewohnt").getAsInt(),
            "alt_verfallen", start.get("alt").getAsInt(), "baustelle", start.get("baustelle").getAsInt()));
        if (start.has("kulisse")) {
            wanted.put("kulisse", start.get("kulisse").getAsInt());
        }
        if (setting.begun.isEmpty() && !wanted.equals(beginning)) {
            no("Anfang braucht " + wanted + ", gefunden " + beginning);
        }
    }

    private void circles() {
        Map<String, Set<String>> open = new TreeMap<>();
        intents.forEach((id, intent) -> {
            Set<String> before = new HashSet<>(words(intent, "nach"));
            before.retainAll(intents.keySet());
            open.put(id, before);
        });
        while (open.values().removeIf(before -> before.stream().noneMatch(open::containsKey))) {
            // Übrig bleibt nur, was im Kreis wartet
        }
        if (!open.isEmpty()) {
            no("Vorhaben warten im Kreis: " + String.join(", ", open.keySet()));
        }
    }

    // ------------------------------------------------------------------- Helfer

    /** Was ruht, weil es den Bau nicht gibt, nimmt niemandem den Platz weg. Sonst fiele ein ganzer Plan durch, weil eine Anleitung fehlt. */
    private boolean counts(JsonObject intent) {
        return setting.catalog.find(text(intent, "bau")).filter(work -> !work.staked()).isPresent();
    }

    private boolean isStaked(JsonObject intent) {
        return setting.catalog.find(text(intent, "bau")).filter(Work::staked).isPresent();
    }

    private JsonObject limits() {
        return setting.sheet.getAsJsonObject("grenzen");
    }

    private void no(String text) {
        findings.add(new Finding(Kind.ABGELEHNT, text));
    }

    private void adjusted(String text) {
        findings.add(new Finding(Kind.ZURECHT, text));
    }

    /** Die ähnlichsten Wörter, das beste zuerst. Verglichen wird, wie viele Buchstaben in derselben Reihenfolge vorkommen. */
    static List<String> similar(String word, Collection<String> known, int most, double least) {
        record Match(String word, double share) {
        }
        return known.stream().map(other -> new Match(other, 2.0 * common(word, other) / (word.length() + other.length())))
            .filter(match -> match.share >= least).sorted(Comparator.comparingDouble(Match::share).reversed().thenComparing(Match::word))
            .limit(most).map(Match::word).toList();
    }

    private static int common(String one, String other) {
        int[] row = new int[other.length() + 1];
        for (int i = 1; i <= one.length(); i++) {
            int diagonal = 0;
            for (int j = 1; j <= other.length(); j++) {
                int above = row[j];
                row[j] = one.charAt(i - 1) == other.charAt(j - 1) ? diagonal + 1 : Math.max(row[j], row[j - 1]);
                diagonal = above;
            }
        }
        return row[other.length()];
    }

    private static int amount(JsonObject intent) {
        return intent.has("anzahl") ? intent.get("anzahl").getAsInt() : 1;
    }

    private static String id(JsonObject object) {
        return text(object, "id");
    }

    private static String text(JsonObject object, String key) {
        return TownDraft.text(object, key, "");
    }

    private static List<String> words(JsonObject object, String key) {
        return TownDraft.words(object, key);
    }

    private static List<JsonObject> objects(JsonObject object, String key) {
        return object.has(key) ? object.getAsJsonArray(key).asList().stream().map(JsonElement::getAsJsonObject).toList() : List.of();
    }

    private static String shorten(String text) {
        return text.length() > 40 ? text.substring(0, 40) : text;
    }
}
