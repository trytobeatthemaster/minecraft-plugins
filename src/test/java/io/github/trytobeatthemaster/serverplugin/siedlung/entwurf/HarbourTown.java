package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/** Der erfundene Ort in seiner zweiten Fassung: mit Kai, Mole, Kran, Tor, einem Stück Wall und Gärten hinter den Häusern. */
public final class HarbourTown {

    private final JsonObject draft = Example.object(Drafts.DRAFT);
    private final JsonObject target = Example.object(Drafts.TARGET);

    public HarbourTown() {
        draft.addProperty("fassung", 2);
        target.addProperty("fassung", 2);
        intent("kai", "dorf", "kaimauer", "ufer_mitte", 2);
        intent("kran", "dorf", "hafenkran", "ufer_mitte", 1);
        intent("mole", "staedtchen", "mole", "ufer_mitte", 2);
        intent("osttor", "dorf", "landtor", "landstrasse", 1);
        intent("ostwall", "staedtchen", "wallstueck", "landstrasse", 2);
        intent("osttuerme", "stadt", "wehrturm", "landstrasse", 2);
        lot(101, 374, 217, 26, 9, "nord", "kai");
        lot(102, 411, 217, 20, 12, "nord", "kai");
        lot(103, 401, 217, 6, 14, "nord", "kran");
        lot(104, 427, 229, 4, 20, "nord", "mole");
        lot(105, 416, 249, 15, 4, "nord", "mole");
        lot(110, 517, 75, 7, 15, "west", "osttor");
        lot(111, 517, 90, 5, 28, "west", "ostwall");
        lot(112, 517, 47, 5, 28, "west", "ostwall");
        lot(113, 516, 118, 7, 7, "west", "osttuerme");
        lot(114, 516, 40, 7, 7, "west", "osttuerme");
        for (int id : new int[] {40, 41, 42, 43}) {
            JsonObject lot = place(id);
            JsonArray area = lot.getAsJsonArray("rechteck");
            area.set(0, new JsonPrimitive(area.get(0).getAsInt() - 5));
            area.set(2, new JsonPrimitive(area.get(2).getAsInt() + 5));
            JsonObject garden = new JsonObject();
            garden.addProperty("lage", "hinten");
            garden.addProperty("tiefe", 5);
            lot.add("garten", garden);
        }
    }

    private void intent(String id, String phase, String work, String where, int count) {
        JsonObject intent = new JsonObject();
        intent.addProperty("id", id);
        intent.addProperty("etappe", phase);
        intent.addProperty("art", "neubau");
        intent.addProperty("bau", work);
        intent.add("wo", array(where));
        intent.addProperty("warum", "Nur für Tests.");
        intent.addProperty("anzahl", count);
        draft.getAsJsonArray("vorhaben").add(intent);
    }

    /** Die Tür liegt in der Mitte vor der genannten Seite. */
    void lot(int id, int x, int z, int width, int depth, String side, String intent) {
        JsonObject lot = new JsonObject();
        lot.addProperty("id", id);
        lot.add("rechteck", array(x, z, width, depth));
        lot.addProperty("seite", side);
        lot.add("tuer", side.equals("nord") ? array(x + width / 2, z - 1) : array(x - 1, z + depth / 2));
        lot.addProperty("lage", "anlage");
        lot.addProperty("etappe", "dorf");
        lot.addProperty("vorhaben", intent);
        target.getAsJsonArray("bauplaetze").add(lot);
    }

    private static JsonArray array(Object... values) {
        JsonArray all = new JsonArray();
        for (Object value : values) {
            if (value instanceof Integer number) {
                all.add(number);
            } else {
                all.add(value.toString());
            }
        }
        return all;
    }

    JsonObject place(int id) {
        return target.getAsJsonArray("bauplaetze").asList().stream().map(element -> element.getAsJsonObject())
            .filter(lot -> lot.get("id").getAsInt() == id).findFirst().orElseThrow();
    }

    JsonObject intent(String id) {
        return draft.getAsJsonArray("vorhaben").asList().stream().map(element -> element.getAsJsonObject())
            .filter(intent -> intent.get("id").getAsString().equals(id)).findFirst().orElseThrow();
    }

    JsonObject draft() {
        return draft;
    }

    JsonObject target() {
        return target;
    }

    public TownLayout layout() {
        return TownLayout.read(target.toString());
    }

    public TownDraft town() {
        return TownDraft.read(draft.toString(), target.toString());
    }
}
