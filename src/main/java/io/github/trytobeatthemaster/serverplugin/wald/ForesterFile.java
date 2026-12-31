package io.github.trytobeatthemaster.serverplugin.wald;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Försterstellen und Stümpfe als Text, so stehen sie in {@code wald/foerster.json}. Ohne Bukkit. */
final class ForesterFile {

    /**
     * @param world  Welt, in der die Orte und Zeiten gelten
     * @param closed Hochwälder, deren Försterstelle jemand abgebaut hat. Sie kommt nicht wieder.
     */
    record Content(UUID world, List<Post> posts, List<Stump> stumps, Set<String> closed) {
    }

    private ForesterFile() {
    }

    static String write(UUID world, Collection<Post> posts, Collection<Stump> stumps, Collection<String> closed) {
        JsonObject root = new JsonObject();
        root.addProperty("welt", world.toString());
        JsonArray all = new JsonArray();
        for (Post post : posts) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", post.id);
            entry.addProperty("name", post.name);
            entry.addProperty("herkunft", post.origin.name());
            entry.addProperty("x", post.x);
            entry.addProperty("y", post.y);
            entry.addProperty("z", post.z);
            entry.addProperty("laedt_ein", post.invites);
            if (post.forester != null) {
                entry.addProperty("foerster", post.forester.toString());
            }
            entry.addProperty("frei_seit", post.vacantSince);
            entry.addProperty("war_besetzt", post.served);
            entry.addProperty("zuletzt", post.lastWork);
            entry.addProperty("fehlt", post.missing);
            entry.addProperty("tag", post.day);
            entry.addProperty("heute", post.today);
            entry.addProperty("gepflanzt", post.planted);
            all.add(entry);
        }
        root.add("stellen", all);
        JsonArray left = new JsonArray();
        for (Stump stump : stumps) {
            JsonObject entry = new JsonObject();
            entry.addProperty("holz", stump.wood().name());
            entry.addProperty("vier", stump.square());
            entry.addProperty("gefaellt", stump.felled());
            entry.addProperty("wieder", stump.retry());
            entry.addProperty("versuche", stump.tries());
            // Erst der Fuß, dann das Holz daran, immer x y z
            JsonArray places = new JsonArray();
            add(places, stump.at());
            stump.remains().forEach(pos -> add(places, pos));
            entry.add("orte", places);
            left.add(entry);
        }
        root.add("stuempfe", left);
        JsonArray gone = new JsonArray();
        closed.forEach(gone::add);
        root.add("abgebaut", gone);
        return new Gson().toJson(root);
    }

    private static void add(JsonArray places, Pos pos) {
        places.add(pos.x());
        places.add(pos.y());
        places.add(pos.z());
    }

    static Content read(String text) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        List<Post> posts = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("stellen")) {
            JsonObject entry = element.getAsJsonObject();
            Post post = new Post(entry.get("id").getAsString(), entry.get("name").getAsString(),
                Foresters.Origin.valueOf(entry.get("herkunft").getAsString()), entry.get("x").getAsInt(), entry.get("y").getAsInt(),
                entry.get("z").getAsInt(), entry.get("laedt_ein").getAsBoolean(), entry.get("frei_seit").getAsLong());
            post.forester = entry.has("foerster") ? UUID.fromString(entry.get("foerster").getAsString()) : null;
            post.served = entry.get("war_besetzt").getAsBoolean();
            post.lastWork = entry.get("zuletzt").getAsLong();
            post.missing = entry.get("fehlt").getAsLong();
            post.day = entry.get("tag").getAsLong();
            post.today = entry.get("heute").getAsInt();
            post.planted = entry.get("gepflanzt").getAsInt();
            posts.add(post);
        }
        List<Stump> stumps = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("stuempfe")) {
            JsonObject entry = element.getAsJsonObject();
            JsonArray numbers = entry.getAsJsonArray("orte");
            List<Pos> places = new ArrayList<>();
            for (int i = 0; i + 2 < numbers.size(); i += 3) {
                places.add(new Pos(numbers.get(i).getAsInt(), numbers.get(i + 1).getAsInt(), numbers.get(i + 2).getAsInt()));
            }
            stumps.add(new Stump(places.getFirst(), Wood.valueOf(entry.get("holz").getAsString()), entry.get("vier").getAsBoolean(),
                List.copyOf(places.subList(1, places.size())), entry.get("gefaellt").getAsLong(), entry.get("wieder").getAsLong(),
                entry.get("versuche").getAsInt()));
        }
        Set<String> closed = new LinkedHashSet<>();
        root.getAsJsonArray("abgebaut").forEach(name -> closed.add(name.getAsString()));
        return new Content(UUID.fromString(root.get("welt").getAsString()), posts, stumps, closed);
    }
}
