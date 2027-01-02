package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.DraftCheck.Finding;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.DraftCheck.Report;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Der Stadtplan eines Orts auf der Platte. Entwurf und Zielplan kommen mit der Karte, neuere Fassungen bringt das Plugin mit. Ist der Ort gegründet, gilt nur noch die eingefrorene
 * Kopie {@code plan.json}, bis eine höhere Fassung oder ein Nachtrag durch die Prüfung kommt. Kaputte Dateien ändern nichts.
 */
public final class Drafts {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    public record Note(int day, String what, String reason) {
        public String line() {
            return what + " " + reason;
        }
    }

    /** Streichtage reichen weiter zurück als die fünf letzten Meldungen. */
    public record History(int count, List<Note> latest, List<Integer> cuts) {
        static final History EMPTY = new History(0, List.of(), List.of());

        public History {
            latest = List.copyOf(latest);
            cuts = List.copyOf(cuts);
        }

        public History added(int day, List<Note> changes, int removed) {
            List<Note> notes = new ArrayList<>(latest);
            notes.addAll(changes);
            List<Integer> days = new ArrayList<>(cuts);
            days.removeIf(then -> then <= day - 7);
            for (int i = 0; i < removed; i++) {
                days.add(day);
            }
            return new History(count + 1, notes.subList(Math.max(0, notes.size() - 5), notes.size()), days);
        }
    }

    static final String FROZEN = "plan.json";
    static final String BEFORE = "plan-vorher.json";
    static final String DRAFT = "stadtentwurf.json";
    static final String TARGET = "zielplan.json";
    static final String SHEET = "ortsblatt.json";
    static final String AMENDMENT = "nachtrag.json";

    /**
     * @param name   Name des Orts aus dem Ortsblatt, sonst die Kennung
     * @param frozen liegt schon als eingefrorene Kopie da
     */
    public record Plan(JsonObject draft, JsonObject target, TownDraft town, TownLayout layout, String name, boolean frozen,
                       JsonObject sheet, History history) {

        public JsonObject draft() {
            return draft.deepCopy();
        }

        public JsonObject target() {
            return target.deepCopy();
        }

        public JsonObject sheet() {
            return sheet == null ? null : sheet.deepCopy();
        }

        public int base() {
            return town.plan().base();
        }

        /** DraftCheck zählt für alte Nachtragsdateien weiter. Auf der Platte bleibt die Grundfassung. */
        public Plan amended(JsonObject checked, History changes) {
            JsonObject updated = checked.deepCopy();
            updated.addProperty("fassung", base());
            // Ein verlegtes oder gestrichenes Vorhaben hält seinen alten Platz nicht weiter fest.
            JsonObject ground = target.deepCopy();
            var intents = updated.getAsJsonArray("vorhaben").asList().stream().map(item -> item.getAsJsonObject())
                .collect(Collectors.toMap(item -> item.get("id").getAsString(), item -> item));
            Set<String> released = new HashSet<>();
            for (var element : draft.getAsJsonArray("vorhaben")) {
                JsonObject old = element.getAsJsonObject();
                String id = old.get("id").getAsString();
                JsonObject next = intents.get(id);
                if (next == null || !old.get("wo").equals(next.get("wo")) || !old.get("bau").equals(next.get("bau"))) {
                    released.add(id);
                }
            }
            for (var element : ground.getAsJsonArray("bauplaetze")) {
                JsonObject lot = element.getAsJsonObject();
                if (lot.has("vorhaben") && released.contains(lot.get("vorhaben").getAsString())) {
                    lot.remove("vorhaben");
                }
            }
            String text = ground.toString();
            TownDraft design = TownDraft.read(updated.toString(), text).numbered(changes.count());
            return new Plan(updated, ground, design, TownLayout.read(text), name, frozen, sheet, changes);
        }

        public int version() {
            return town.plan().version();
        }

        public String style() {
            return draft.getAsJsonObject("charakter").get("stil").getAsString();
        }

        /** Der Ort dazu. Glocke und Baustil bestimmt der Plan. */
        public Town place(String id, String world, Path folder) {
            return new Town(id, name, world, layout.bellX(), layout.bellZ(), Style.byId(style()).orElse(Style.RAUREIFHAFEN), folder);
        }

        /** Zweck für den Hausgenerator, den der Entwurf für ein Vorhaben nennt. */
        public Optional<String> look(String intent) {
            return draft.getAsJsonArray("vorhaben").asList().stream().map(element -> element.getAsJsonObject())
                .filter(one -> one.get("id").getAsString().equals(intent) && one.has("aussehen")).findFirst()
                .map(one -> one.get("aussehen").getAsString());
        }
    }

    /** @param notes was dabei auffiel, fürs Log und für {@code /siedlung stand} */
    public record Loaded(Optional<Plan> plan, List<String> notes) {
    }

    /** Woher eine Datei des Plans kommt. null, wenn es sie dort nicht gibt. */
    interface Source {
        JsonObject read(String name) throws IOException;
    }

    private final Path folder;
    private final Source shipped;
    private final List<String> notes = new ArrayList<>();
    private final JsonObject sheet;

    private Drafts(Path folder, Source shipped) {
        this.folder = folder;
        this.shipped = shipped;
        sheet = sheet();
    }

    /**
     * Der Plan, der jetzt gilt. Neuere Fassungen werden dabei gleich übernommen.
     *
     * @param begun   Vorhaben, die schon stehen oder gebaut werden
     * @param players Namen der Spieler in Kleinbuchstaben
     */
    public static Loaded load(Path folder, Catalog catalog, Set<String> begun, Set<String> players) {
        return load(folder, name -> resource(folder.getFileName() + "/" + name), catalog, begun, players);
    }

    static Loaded load(Path folder, Source shipped, Catalog catalog, Set<String> begun, Set<String> players) {
        Drafts drafts = new Drafts(folder, shipped);
        Plan plan = drafts.current(catalog, begun, players);
        return new Loaded(Optional.ofNullable(plan), List.copyOf(drafts.notes));
    }

    /** Ab jetzt gilt genau dieser Plan. Gehört zur Gründung. */
    public static void freeze(Path folder, Plan plan) throws IOException {
        freeze(folder, encoded(plan));
    }

    public static String encoded(Plan plan) {
        JsonObject file = new JsonObject();
        file.add("nachtraege", GSON.toJsonTree(plan.history));
        file.addProperty("pruefsumme", sum(plan.draft, plan.target, file));
        file.add("entwurf", plan.draft);
        file.add("zielplan", plan.target);
        return GSON.toJson(file);
    }

    public static void freeze(Path folder, String encoded) throws IOException {
        prepare(folder, encoded).install();
    }

    public interface Prepared {
        void install() throws IOException;
    }

    /** Pro Ort nur eine offene Änderung. Bis zum Umbenennen gilt die alte Datei. */
    public static Prepared prepare(Path folder, String encoded) throws IOException {
        Path target = folder.resolve(FROZEN);
        if (Files.exists(target)) {
            Files.copy(target, folder.resolve(BEFORE), StandardCopyOption.REPLACE_EXISTING);
        }
        Path temp = folder.resolve(FROZEN + ".tmp");
        Files.writeString(temp, encoded, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.SYNC);
        return () -> Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private Plan current(Catalog catalog, Set<String> begun, Set<String> players) {
        Plan plan = frozen(FROZEN);
        if (plan == null && (Files.exists(folder.resolve(FROZEN)) || Files.exists(folder.resolve(BEFORE)))) {
            plan = frozen(BEFORE);
            if (plan == null) {
                // Mit der Datei von der Karte weiterzumachen würde Bauplätze verschieben, auf denen schon etwas steht
                notes.add("Eingefrorener Plan nicht lesbar, der Ort ruht");
                return null;
            }
            notes.add("Eingefrorener Plan nicht lesbar, es gilt wieder die Fassung davor");
        }
        DraftCheck.Setting setting = new DraftCheck.Setting(sheet, catalog, begun, players);
        plan = newer(plan, this::read, DRAFT, setting);
        if (sheet != null) {
            plan = newer(plan, name -> fitting(shipped.read(name)), DRAFT + " aus dem Plugin", setting);
        }
        return plan == null ? null : amended(plan, setting);
    }

    private Plan frozen(String name) {
        try {
            JsonObject file = read(name);
            if (file == null) {
                return null;
            }
            JsonObject draft = file.getAsJsonObject("entwurf");
            JsonObject target = file.getAsJsonObject("zielplan");
            if (!sum(draft, target, file).equals(file.get("pruefsumme").getAsString())) {
                notes.add(name + ": Prüfsumme stimmt nicht");
                return null;
            }
            History history = file.has("nachtraege") ? GSON.fromJson(file.get("nachtraege"), History.class) : History.EMPTY;
            return plan(draft, target, true, history);
        } catch (IOException | RuntimeException e) {
            notes.add(name + " nicht lesbar: " + e.getMessage());
            return null;
        }
    }

    /** Liegt eine höhere Fassung bereit, die durch die Prüfung kommt? Vor der Gründung gilt einfach, was da liegt. */
    private Plan newer(Plan now, Source files, String source, DraftCheck.Setting setting) {
        try {
            JsonObject draft = files.read(DRAFT);
            JsonObject target = files.read(TARGET);
            if (draft == null || target == null || now != null && version(draft) <= now.base()) {
                return now;
            }
            if (now != null && !now.draft.get("ort").equals(draft.get("ort"))) {
                notes.add(source + ": gehört zu einem anderen Ort");
                return now;
            }
            return adopt(now, DraftCheck.check(draft, setting), target, source, setting.catalog());
        } catch (IOException | RuntimeException e) {
            notes.add(source + " nicht übernommen: " + e.getMessage());
            return now;
        }
    }

    /** Auf einer anderen Karte liegt derselbe Ort woanders, dann gilt der mitgebrachte Plan nicht. */
    private JsonObject fitting(JsonObject file) {
        return file != null && sheet.has("stand") && sheet.get("stand").equals(file.get("stand")) ? file : null;
    }

    /** Ein Nachtrag, der nicht zur jetzigen Fassung gehört, ist entweder schon drin oder veraltet. */
    private Plan amended(Plan now, DraftCheck.Setting setting) {
        try {
            JsonObject amendment = read(AMENDMENT);
            if (amendment == null || amendment.get("zu_fassung").getAsInt() != now.version()) {
                return now;
            }
            amendment.addProperty("zu_fassung", now.base());
            return adopt(now, DraftCheck.amend(now.draft, amendment, setting), now.target, AMENDMENT, setting.catalog());
        } catch (IOException | RuntimeException e) {
            notes.add(AMENDMENT + " nicht übernommen: " + e.getMessage());
            return now;
        }
    }

    private Plan adopt(Plan now, Report report, JsonObject target, String source, Catalog catalog) throws IOException {
        report.lines().forEach(line -> notes.add(source + ": " + line));
        if (!report.accepted()) {
            return now;
        }
        Plan next = source.equals(AMENDMENT)
            ? now.amended(report.draft(), new History(now.history.count + 1, now.history.latest, now.history.cuts))
            : plan(report.draft(), target, now != null && now.frozen, now == null ? History.EMPTY
                : new History(0, now.history.latest(), now.history.cuts()));
        List<Finding> findings = LayoutCheck.check(next.layout, next.town.plan(), catalog);
        new Report(null, findings).lines().forEach(line -> notes.add(TARGET + ": " + line));
        if (!LayoutCheck.accepts(findings)) {
            return now;
        }
        if (next.frozen) {
            freeze(folder, next);
        }
        return next;
    }

    private Plan plan(JsonObject draft, JsonObject target, boolean frozen, History history) {
        String text = target.toString();
        String id = draft.get("ort").getAsString();
        return new Plan(draft, target, TownDraft.read(draft.toString(), text).numbered(history.count()), TownLayout.read(text),
            sheet != null && sheet.has("name") ? sheet.get("name").getAsString() : id, frozen, sheet, history);
    }

    private JsonObject sheet() {
        try {
            return read(SHEET);
        } catch (IOException | RuntimeException e) {
            notes.add(SHEET + " nicht lesbar, Orte werden nicht geprüft: " + e.getMessage());
            return null;
        }
    }

    /** null, wenn es die Datei nicht gibt. */
    private JsonObject read(String name) throws IOException {
        Path file = folder.resolve(name);
        return Files.exists(file) ? JsonParser.parseString(Files.readString(file)).getAsJsonObject() : null;
    }

    private static JsonObject resource(String name) throws IOException {
        try (InputStream in = Drafts.class.getResourceAsStream("/siedlung/orte/" + name)) {
            return in == null ? null : JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static int version(JsonObject draft) {
        if (!draft.has("fassung")) {
            throw new JsonParseException("fassung fehlt");
        }
        return draft.get("fassung").getAsInt();
    }

    private static String sum(JsonObject draft, JsonObject target, JsonObject file) {
        try {
            byte[] bytes = (draft + "\n" + target + (file.has("nachtraege") ? "\n" + file.get("nachtraege") : "")).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
