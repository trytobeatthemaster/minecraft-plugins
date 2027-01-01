package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Bietet das freiwillige Ressourcenpaket zusätzlich zu anderen Paketen an.
 * Vorher lädt der Server die Datei selbst und vergleicht die Prüfsumme.
 */
final class VoicePack implements Listener {

    /** Bleibt immer gleich, damit ein neues Paket das alte ersetzt */
    static final UUID ID = UUID.nameUUIDFromBytes("serverplugin:rauchen".getBytes(StandardCharsets.UTF_8));

    private static final int JOIN_DELAY = 40;
    private static final int RETRY = 5 * 60 * 20;
    /** Danach könnte unter der Adresse schon etwas anderes liegen */
    private static final int GOOD_FOR = 10 * 60 * 20;
    private static final String UNAVAILABLE = "Das Ressourcenpaket ist gerade nicht verfügbar. "
        + "Du siehst den gewohnten Himmel und die normalen Gegenstände. Die Dorfbewohner brummeln.";

    private enum State { UNKNOWN, CHECKING, GOOD, BAD }

    private final JavaPlugin plugin;
    private final Voice voice;
    /** Wer früher das Stimmenpaket abgelehnt hat, behält hier den ausgeschalteten Ton */
    private final NamespacedKey wishKey;
    /** Fehlt, solange das Paket mit den Texturen noch nicht angeboten wurde */
    private final NamespacedKey allowedKey;
    /** Prüfsumme des Pakets, das der Client gerade geladen hat. Daran erkennt es auch das neu geladene Plugin */
    private final NamespacedKey loadedKey;
    private final String hash;
    private final URI address;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL).build();
    /** Bekommen das Paket, sobald es geprüft ist */
    private final Set<UUID> waiting = new HashSet<>();
    /** Haben selbst danach gefragt und wollen wissen, wie es ausgeht */
    private final Set<UUID> curious = new HashSet<>();
    private State state = State.UNKNOWN;
    /** Bis dahin gilt das Ergebnis der letzten Prüfung */
    private int validUntil;

    VoicePack(JavaPlugin plugin, Voice voice) {
        this.plugin = plugin;
        this.voice = voice;
        wishKey = new NamespacedKey(plugin, "rauchen_ton");
        allowedKey = new NamespacedKey(plugin, "rauchen_paket_erlaubt");
        loadedKey = new NamespacedKey(plugin, "rauchen_paket");
        hash = readHash();
        address = readAddress(plugin.getConfig().getString("rauchen.stimmenpaket"));
        // Beim Neuladen haben die Clients das Paket noch
        for (Player player : Bukkit.getOnlinePlayers()) {
            voice.pack(player, loaded(player) && wish(player));
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    /** Den Wert schreibt der Build aus der eingecheckten Zip. */
    private String readHash() {
        try (InputStream in = plugin.getResource("rauchen/paket.sha1")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("Prüfsumme des Ressourcenpakets nicht lesbar: " + e.getMessage());
            return "";
        }
    }

    private URI readAddress(String text) {
        if (text.isBlank() || hash.isEmpty()) {
            return null;
        }
        try {
            URI uri = URI.create(text.strip());
            if (uri.getHost() != null && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))) {
                return uri;
            }
        } catch (IllegalArgumentException e) {
            // Meldung steht unten
        }
        plugin.getLogger().warning("rauchen.stimmenpaket in der config.yml ist keine gültige Adresse");
        return null;
    }

    // ----------------------------------------------------------------- Spieler

    /** /rauchen ton: aus, wenn die Stimmen an sind, sonst an. */
    void toggle(Player player) {
        if (loaded(player)) {
            // Das Paket bleibt geladen, sonst lüde der Client jedes Mal alles neu
            boolean on = !wish(player);
            wish(player, on);
            voice.pack(player, on);
            say(player, on ? "Die Stimmen sind an." : "Die Stimmen sind aus. Winterhimmel und Gegenstände bleiben. "
                + "Mit /rauchen ton schaltest du die Stimmen wieder ein.");
            return;
        }
        if (!isOffered()) {
            say(player, UNAVAILABLE);
            return;
        }
        curious.add(player.getUniqueId());
        offer(player);
    }

    /** false, wenn in der config.yml keine Adresse steht. */
    boolean isOffered() {
        return address != null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Beim Verbinden hat der Client nie ein Paket von uns
        player.getPersistentDataContainer().remove(loadedKey);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !loaded(player) && !curious.contains(player.getUniqueId())
                    && player.getPersistentDataContainer().getOrDefault(allowedKey, PersistentDataType.BOOLEAN, true)) {
                offer(player);
            }
        }, JOIN_DELAY);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        voice.pack(event.getPlayer(), false);
        waiting.remove(id);
        curious.remove(id);
    }

    /** Kommt auch für fremde Pakete, die gehen uns nichts an. */
    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (!event.getID().equals(ID)) {
            return;
        }
        Player player = event.getPlayer();
        switch (event.getStatus()) {
            case ACCEPTED -> player.getPersistentDataContainer().set(allowedKey, PersistentDataType.BOOLEAN, true);
            case SUCCESSFULLY_LOADED -> {
                player.getPersistentDataContainer().set(loadedKey, PersistentDataType.STRING, hash);
                // Nur /rauchen ton schaltet die Stimmen wieder ein.
                if (curious.contains(player.getUniqueId())) {
                    wish(player, true);
                }
                voice.pack(player, wish(player));
                answer(player, "Das Ressourcenpaket ist geladen. Die Stimmen sind an.");
            }
            case DECLINED -> {
                player.getPersistentDataContainer().set(allowedKey, PersistentDataType.BOOLEAN, false);
                unloaded(player);
                answer(player, "Minecraft lehnt das Ressourcenpaket ab. Wähle den Server in der Serverliste aus, "
                    + "klicke auf Bearbeiten und stelle Ressourcenpakete auf Nachfragen. Danach noch einmal /rauchen ton.");
            }
            case DISCARDED -> unloaded(player);
            case FAILED_DOWNLOAD, FAILED_RELOAD, INVALID_URL -> {
                unloaded(player);
                plugin.getLogger().info("Ressourcenpaket kam bei " + player.getName() + " nicht an: " + event.getStatus());
                // Vielleicht liegt dort inzwischen etwas anderes, vor dem nächsten also neu prüfen
                state = State.UNKNOWN;
                answer(player, UNAVAILABLE);
            }
            default -> { }
        }
    }

    private void unloaded(Player player) {
        player.getPersistentDataContainer().remove(loadedKey);
        voice.pack(player, false);
    }

    private boolean loaded(Player player) {
        return !hash.isEmpty() && hash.equals(player.getPersistentDataContainer().get(loadedKey, PersistentDataType.STRING));
    }

    private boolean wish(Player player) {
        return player.getPersistentDataContainer().getOrDefault(wishKey, PersistentDataType.BOOLEAN, true);
    }

    private void wish(Player player, boolean on) {
        player.getPersistentDataContainer().set(wishKey, PersistentDataType.BOOLEAN, on);
    }

    /** Nur, wer selbst gefragt hat, bekommt eine Antwort. */
    private void answer(Player player, String text) {
        if (curious.remove(player.getUniqueId())) {
            say(player, text);
        }
    }

    private static void say(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.AQUA));
    }

    // ------------------------------------------------------------------- Paket

    private void offer(Player player) {
        boolean valid = Bukkit.getCurrentTick() < validUntil;
        if (state == State.GOOD && valid) {
            send(player);
        } else if (address == null || state == State.BAD && valid) {
            answer(player, UNAVAILABLE);
        } else {
            waiting.add(player.getUniqueId());
            if (state != State.CHECKING) {
                check();
            }
        }
    }

    private void send(Player player) {
        if (!player.getPersistentDataContainer().has(allowedKey)) {
            // Gilt als gefragt, auch wenn er ohne Antwort geht
            player.getPersistentDataContainer().set(allowedKey, PersistentDataType.BOOLEAN, false);
        }
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
            .packs(ResourcePackInfo.resourcePackInfo(ID, address, hash)).replace(false).required(false)
            .prompt(Component.text("Stimmen der rauchenden Dorfbewohner, Winterhimmel und eigene Gegenstände. "
                + "Das Paket ist freiwillig. Mit /rauchen ton schaltest du nur die Stimmen um.")));
    }

    private void check() {
        state = State.CHECKING;
        client.sendAsync(HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(30)).build(),
                HttpResponse.BodyHandlers.ofByteArray())
            .thenApply(this::problem).exceptionally(Throwable::toString)
            .thenAccept(problem -> {
                if (plugin.isEnabled()) {
                    Bukkit.getScheduler().runTask(plugin, () -> checked(problem));
                }
            });
    }

    /** Leer, wenn alles stimmt. */
    private String problem(HttpResponse<byte[]> response) {
        return response.statusCode() != 200 ? "Antwort " + response.statusCode()
            : sha1(response.body()).equals(hash) ? "" : "andere Prüfsumme als in dieser Jar";
    }

    private void checked(String problem) {
        state = problem.isEmpty() ? State.GOOD : State.BAD;
        validUntil = Bukkit.getCurrentTick() + (state == State.GOOD ? GOOD_FOR : RETRY);
        if (state == State.BAD) {
            plugin.getLogger().warning("Ressourcenpaket unter " + address + " nicht zu haben: " + problem);
        }
        List<UUID> players = List.copyOf(waiting);
        waiting.clear();
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                offer(player);
            }
        }
    }

    static String sha1(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    void disable() {
        client.shutdownNow();
    }
}
