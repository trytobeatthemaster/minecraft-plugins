package io.github.trytobeatthemaster.serverplugin.ki;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Kurze Antworten des Sprachmodells mitten im Spiel: mit Zeitgrenze, Tagesgrenzen und einer Pause nach Fehlern. Wird es nichts,
 * muss immer ein eigener Text bereitstehen. Aufrufen nur im Haupt-Thread, gefragt wird in eigenen Threads.
 */
public final class AiTalks {

    /** So lange wartet jemand im Spiel höchstens. */
    private static final Duration LIMIT = Duration.ofSeconds(6);
    private static final int AT_ONCE = 2;
    private static final long PLAYER_PAUSE = 2000;
    private static final int CLOSE_MILLIS = 300;

    private final JavaPlugin plugin;
    private final AiKey key;
    private final Supplier<AiModel> model;
    private final Supplier<AiClient> client;
    private final AiBudget budget;
    private final BooleanSupplier on;
    private final AiHealth health = new AiHealth();
    private final ExecutorService threads = Executors.newFixedThreadPool(AT_ONCE,
        Thread.ofPlatform().daemon().name("Sprachmodell-", 0).factory());
    private final Set<UUID> busy = new HashSet<>();
    private final Map<UUID, Long> asked = new HashMap<>();
    private int running;

    /** @param client beim ersten Aufruf langsam, deshalb nie im Haupt-Thread holen */
    AiTalks(JavaPlugin plugin, AiKey key, Supplier<AiModel> model, Supplier<AiClient> client, AiBudget budget, BooleanSupplier on) {
        this.plugin = plugin;
        this.key = key;
        this.model = model;
        this.client = client;
        this.budget = budget;
        this.on = on;
    }

    /** Macht sich im Hintergrund bereit, damit schon die erste Antwort rechtzeitig kommt. */
    void prepare() {
        if (key.isUsable() && on.getAsBoolean()) {
            threads.execute(AiClient::warmUp);
        }
    }

    /** Für diesen Spieler geht heute noch etwas. */
    public boolean ready(UUID player) {
        return key.isUsable() && on.getAsBoolean() && !health.rests(System.currentTimeMillis()) && budget.allows(player);
    }

    /**
     * @param instructions immer dieselben
     * @param schema       JSON-Schema der Antwort, immer dasselbe
     * @param blocks       Textblöcke, der letzte mit dem, was der Spieler gesagt hat
     * @param then         die ungeprüfte Antwort als JSON, im Haupt-Thread, null wenn es nichts wurde. Kommt genau einmal, außer
     *                     das Plugin wird vorher abgeschaltet
     * @return false: gerade nicht möglich, then kommt nicht
     */
    public boolean ask(UUID player, String instructions, Map<String, Object> schema, List<String> blocks, Consumer<String> then) {
        long now = System.currentTimeMillis();
        if (!ready(player) || running >= AT_ONCE || busy.contains(player) || now - asked.getOrDefault(player, 0L) < PLAYER_PAUSE) {
            return false;
        }
        busy.add(player);
        asked.put(player, now);
        running++;
        AiModel chosen = model.get();
        AtomicReference<Consumer<String>> open = new AtomicReference<>(then);
        // Auch wenn schon der Aufbau der Verbindung dauert, wartet niemand länger
        Bukkit.getScheduler().runTaskLater(plugin, () -> finish(open, null), LIMIT.toSeconds() * 20);
        threads.execute(() -> {
            String json = null;
            try {
                json = request(player, chosen, instructions, schema, blocks, () -> open.get() != null);
            } finally {
                String answer = json;
                // Beim Umzug auf eine andere Karte bleibt das Plugin an, nur die Gesprächspartner sind weg
                if (plugin.isEnabled() && !threads.isShutdown()) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        running--;
                        busy.remove(player);
                        finish(open, answer);
                    });
                }
            }
        });
        return true;
    }

    /** Eine Antwort fiel bei der Prüfung durch. Admins sehen in /ki, wie oft und warum, nie den Text. */
    public void refused(String reason) {
        budget.refuse(reason);
    }

    private static void finish(AtomicReference<Consumer<String>> open, String json) {
        Consumer<String> then = open.getAndSet(null);
        if (then != null) {
            then.accept(json);
        }
    }

    /** null, wenn es nichts wurde. */
    private String request(UUID player, AiModel chosen, String instructions, Map<String, Object> schema, List<String> blocks,
                           BooleanSupplier wanted) {
        try {
            AiClient connection = client.get();
            if (!wanted.getAsBoolean()) {
                return null;
            }
            AiClient.Reply reply = connection.reply(chosen, instructions, schema, blocks, LIMIT);
            budget.spend(player, reply.cost());
            health.worked();
            return reply.complete() ? reply.json() : null;
        } catch (AiClient.Failure e) {
            if (e.trouble() == AiClient.Trouble.LOST) {
                // Was sie gekostet hat, erfährt niemand mehr
                budget.spend(player, AiClient.worstCost(chosen, instructions.length() + blocks.stream().mapToInt(String::length).sum()));
            }
            if (threads.isShutdown()) {
                return null;
            }
            if (health.failed(e.getMessage(), e.trouble() == AiClient.Trouble.KEY, System.currentTimeMillis())) {
                plugin.getLogger().warning("Gespräche mit Bewohnern laufen ohne Sprachmodell weiter. " + e.getMessage());
            }
            return null;
        }
    }

    AiBudget budget() {
        return budget;
    }

    AiHealth health() {
        return health;
    }

    void close() {
        threads.shutdownNow();
        try {
            // Ein abgebrochener Aufruf braucht noch Klassen aus der Jar
            threads.awaitTermination(CLOSE_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
