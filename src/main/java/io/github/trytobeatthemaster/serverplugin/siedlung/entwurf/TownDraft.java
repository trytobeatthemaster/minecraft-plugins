package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Intent;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Lot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Plot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.TownPlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Liest den Stadtentwurf (Vorhaben) und den Zielplan (Bauplätze) in die Form, die das Regelwerk versteht. Ob der Bau im
 * Katalog steht, ist hier egal: Unbekanntes ruht dort von selbst.
 */
public final class TownDraft {

    /** So viele Tage braucht die erste Baustelle vom Anfang noch, jede weitere so viel länger */
    private static final int FIRST_SITE = 6;
    public static final List<String> PHASES = List.of("anfang", "dorf", "staedtchen", "stadt");

    /** Was am Anfang schon dasteht. */
    public enum Beginning { ALT_BEWOHNT, ALT_VERFALLEN, BAUSTELLE }

    /** @param name leer, wenn der Entwurf keinen nennt */
    public record Old(Beginning beginning, String intent, String work, int count, String name) {
    }

    private final TownPlan plan;
    private final List<Old> beginning;

    private TownDraft(TownPlan plan, List<Old> beginning) {
        this.plan = plan;
        this.beginning = beginning;
    }

    public TownPlan plan() {
        return plan;
    }

    TownDraft numbered(int amendments) {
        return new TownDraft(new TownPlan(plan.base() + amendments, plan.intents(), plan.lots(), amendments), beginning);
    }

    public List<Old> beginning() {
        return beginning;
    }

    /** Stellt hin, was am Anfang da ist: bewohnte und verfallene Häuser und die ersten Baustellen, eine nach der anderen fertig. */
    public void found(Settlement place, int day, int today) {
        int left = FIRST_SITE;
        for (Old old : beginning) {
            List<Lot> lots = plan.lots().stream().filter(lot -> lot.intent().equals(old.intent())).toList();
            for (int i = 0; i < old.count(); i++) {
                Lot lot = lots.get(i);
                Plot plot = new Plot(lot.x(), lot.z(), 1, lot.id());
                if (old.beginning() == Beginning.BAUSTELLE) {
                    place.begin(old.work(), plot, old.intent(), left, today);
                    left += FIRST_SITE;
                    continue;
                }
                Building building = place.found(old.work(), plot, old.intent(), day);
                if (old.beginning() == Beginning.ALT_VERFALLEN) {
                    place.ruin(building, old.name());
                }
            }
        }
    }

    /**
     * @param draft  Inhalt von {@code stadtentwurf.json}
     * @param target Inhalt von {@code zielplan.json}
     * @throws JsonParseException wenn die Dateien nicht zusammenpassen oder etwas fehlt
     */
    public static TownDraft read(String draft, String target) {
        try {
            JsonObject root = JsonParser.parseString(draft).getAsJsonObject();
            JsonObject ground = JsonParser.parseString(target).getAsJsonObject();
            for (String same : List.of("ort", "stand", "fassung")) {
                if (!root.get(same).equals(ground.get(same))) {
                    throw new JsonParseException("Entwurf und Zielplan passen nicht zusammen: " + same);
                }
            }
            List<Intent> intents = new ArrayList<>();
            List<Old> old = new ArrayList<>();
            for (JsonElement element : root.getAsJsonArray("vorhaben")) {
                intent(element.getAsJsonObject(), intents, old);
            }
            JsonArray bell = ground.getAsJsonArray("startpunkt");
            List<Lot> lots = new ArrayList<>();
            for (JsonElement element : ground.getAsJsonArray("bauplaetze")) {
                lots.add(lot(element.getAsJsonObject(), bell.get(0).getAsInt(), bell.get(1).getAsInt()));
            }
            return new TownDraft(new TownPlan(root.get("fassung").getAsInt(), intents, lots), List.copyOf(old));
        } catch (IllegalStateException | NullPointerException | IllegalArgumentException | UnsupportedOperationException e) {
            throw new JsonParseException("Stadtentwurf nicht lesbar: " + e.getMessage(), e);
        }
    }

    private static void intent(JsonObject object, List<Intent> intents, List<Old> old) {
        String id = object.get("id").getAsString();
        String kind = object.get("art").getAsString();
        String work = object.get("bau").getAsString();
        int count = object.has("anzahl") ? object.get("anzahl").getAsInt() : 1;
        List<String> where = words(object, "wo");
        boolean raising = kind.equals("ausbau");
        int phase = PHASES.indexOf(object.get("etappe").getAsString());
        if (phase < 0) {
            throw new JsonParseException(id + ": unbekannte Etappe");
        }
        if (phase == 0) {
            old.add(new Old(Beginning.valueOf(kind.toUpperCase(Locale.ROOT)), id, work, count, text(object, "name", "")));
        }
        intents.add(new Intent(id, phase, work, count, raising ? where.getFirst() : "", raising ? List.of() : where,
            words(object, "nach"), Intent.Weight.valueOf(text(object, "gewicht", "gut").toUpperCase(Locale.ROOT)),
            Intent.When.valueOf(text(object, "wenn", "immer").toUpperCase(Locale.ROOT)), text(object, "warum", "")));
    }

    private static Lot lot(JsonObject object, int bellX, int bellZ) {
        JsonArray area = object.getAsJsonArray("rechteck");
        int width = area.get(2).getAsInt();
        int depth = area.get(3).getAsInt();
        String intent = text(object, "vorhaben", "");
        return new Lot(object.get("id").getAsInt(), area.get(0).getAsInt() + width / 2 - bellX,
            area.get(1).getAsInt() + depth / 2 - bellZ, width, depth, Spot.find(text(object, "lage", "")).orElse(Spot.ZEILE),
            words(object, "nahe"), intent, object.has("spaeter") && object.get("spaeter").getAsBoolean());
    }

    static String text(JsonObject object, String key, String missing) {
        return object.has(key) ? object.get(key).getAsString() : missing;
    }

    static List<String> words(JsonObject object, String key) {
        return object.has(key) ? object.getAsJsonArray(key).asList().stream().map(JsonElement::getAsString).toList() : List.of();
    }
}
