package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.Locale;

/**
 * Der Katalog als Blatt für alle, die eine Stadt entwerfen oder einen Entwurf prüfen. Es entsteht immer aus dem Katalog des
 * Regelwerks, nichts davon wird von Hand gepflegt.
 */
public final class CatalogSheet {

    private CatalogSheet() {
    }

    public static String shortList(Catalog catalog) {
        return catalog.all().stream().map(work -> work.id() + " (" + work.spot().id() + ")")
            .collect(java.util.stream.Collectors.joining(", "));
    }

    public static String json(Catalog catalog) {
        JsonObject all = new JsonObject();
        for (Work work : catalog.all()) {
            JsonObject one = new JsonObject();
            one.addProperty("name", work.noun().the());
            one.addProperty("zweck", work.portrait().purpose());
            one.addProperty("lage", work.spot().id());
            one.addProperty("aussehen", work.portrait().look());
            one.addProperty("groesse", work.size());
            one.addProperty("je_ort", work.perPlace());
            one.addProperty("betten", work.stage(1).gives().beds());
            one.add("nur", list(work.natures().stream().sorted().toList()));
            one.add("ab_stufe", list(work.stages().stream().map(stage -> stage.rank().name().toLowerCase(Locale.ROOT)).toList()));
            all.add(work.id(), one);
        }
        return new GsonBuilder().disableHtmlEscaping().create().toJson(all).replace("},\"", "},\n\"") + "\n";
    }

    private static JsonArray list(Iterable<String> words) {
        JsonArray array = new JsonArray();
        words.forEach(word -> array.add(new JsonPrimitive(word)));
        return array;
    }
}
