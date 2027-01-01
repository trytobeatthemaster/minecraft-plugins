package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Der Stadtplan eines Orts auf der Platte. Entwurf und Zielplan kommen mit der Karte, neuere Fassungen bringt das Plugin mit. Ist der Ort gegründet, gilt nur noch die eingefrorene
 * Kopie {@code plan.json}, bis eine höhere Fassung oder ein Nachtrag durch die Prüfung kommt. Kaputte Dateien ändern nichts.
 */
public final class Drafts {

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
    public record Plan(JsonObject draft, JsonObject target, TownDraft town, TownLayout layout, String name, boolean frozen) {

        public int version() {
            return draft.get("fassung").getAsInt();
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
        JsonObject file = new JsonObject();
        file.addProperty("pruefsumme", sum(plan.draft, plan.target));
        file.add("entwurf", plan.draft);
        file.add("zielplan", plan.target);
        Path target = folder.resolve(FROZEN);
        if (Files.exists(target)) {
            Files.copy(target, folder.resolve(BEFORE), StandardCopyOption.REPLACE_EXISTING);
        }
        Path temp = folder.resolve(FROZEN + ".tmp");
        Files.writeString(temp, new GsonBuilder().disableHtmlEscaping().create().toJson(file));
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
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
            if (!sum(draft, target).equals(file.get("pruefsumme").getAsString())) {
                notes.add(name + ": Prüfsumme stimmt nicht");
                return null;
            }
            return plan(draft, target, true);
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
            if (draft == null || target == null || now != null && version(draft) <= now.version()) {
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
            JsonObject target = now.target.deepCopy();
            target.addProperty("fassung", now.version() + 1);
            return adopt(now, DraftCheck.amend(now.draft, amendment, setting), target, AMENDMENT, setting.catalog());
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
        Plan next = plan(report.draft(), target, now != null && now.frozen);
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

    private Plan plan(JsonObject draft, JsonObject target, boolean frozen) {
        String text = target.toString();
        String id = draft.get("ort").getAsString();
        return new Plan(draft, target, TownDraft.read(draft.toString(), text), TownLayout.read(text),
            sheet != null && sheet.has("name") ? sheet.get("name").getAsString() : id, frozen);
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

    private static String sum(JsonObject draft, JsonObject target) {
        try {
            byte[] bytes = (draft + "\n" + target).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
