package io.github.trytobeatthemaster.serverplugin.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Merkt sich die letzten Ereignisse, damit die KI sie abfragen oder auf neue warten kann. */
public final class EventLog implements Listener {

    private static final int CAPACITY = 500;

    private record Entry(long id, Instant time, String type, String player, String text) {}

    private final Deque<Entry> entries = new ArrayDeque<>();
    // Startet bei der Uhrzeit, damit IDs auch nach einem Neustart weiter steigen
    private long lastId = System.currentTimeMillis();

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        add("chat", event.getPlayer(), event.message());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        add("join", event.getPlayer(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        add("quit", event.getPlayer(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        add("death", event.getPlayer(), event.deathMessage());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        // Rezepte und versteckte Fortschritte haben keine Meldung
        if (event.message() != null) {
            add("advancement", event.getPlayer(), event.message());
        }
    }

    private void add(String type, Player player, Component text) {
        add(type, player.getName(), text == null ? "" : PlainTextComponentSerializer.plainText().serialize(text));
    }

    synchronized void add(String type, String player, String text) {
        entries.addLast(new Entry(++lastId, Instant.now(), type, player, text));
        if (entries.size() > CAPACITY) {
            entries.removeFirst();
        }
        notifyAll();
    }

    /**
     * Ereignisse nach {@code sinceId}, älteste zuerst. Ohne {@code sinceId} (0) die neuesten.
     * Gibt es noch keine, wartet der Aufruf höchstens {@code waitSeconds}.
     */
    synchronized JsonObject since(long sinceId, int limit, long waitSeconds) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(waitSeconds);
        while (sinceId > 0 && lastId <= sinceId) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining <= 0) {
                break;
            }
            wait(remaining);
        }

        long available = entries.stream().filter(entry -> entry.id() > sinceId).count();
        long skip = sinceId > 0 ? 0 : Math.max(0, available - limit);
        JsonArray events = new JsonArray();
        long next = lastId;
        for (Entry entry : entries.stream().filter(e -> e.id() > sinceId).skip(skip).limit(limit).toList()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", entry.id());
            json.addProperty("time", entry.time().toString());
            json.addProperty("type", entry.type());
            json.addProperty("player", entry.player());
            if (!entry.text().isEmpty()) {
                json.addProperty("text", entry.text());
            }
            events.add(json);
            next = entry.id();
        }

        JsonObject result = new JsonObject();
        result.add("events", events);
        result.addProperty("next_since_id", next);
        result.addProperty("more", next < lastId);
        return result;
    }
}
