package io.github.trytobeatthemaster.serverplugin.gebiet;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Öffnet die Insel in Etappen: Welche Gebiete offen, gesperrt oder Baustelle sind, steht zuerst in gebiete.json im
 * Kartenpaket, danach entscheiden Admins mit /gebiet. Ohne gebiete.json und auf der alten Karte ist alles offen.
 */
public final class RegionModule implements Listener {

    private static final int SAVE_TICKS = 20 * 60;
    private static final int BELL_TICKS = 14;
    private static final int BELLS = 3;

    private final JavaPlugin plugin;
    private final Predicate<Player> playing;
    /** Null, wenn es auf dieser Karte keine Gebiete gibt. */
    private final Territory land;
    /** Null ohne Gebiete. */
    private final Travel travel;
    private boolean broken;
    private String problem = "Auf dieser Karte gibt es keine Gebiete, alles ist offen.";

    /** Läuft nach dem Laden der Insel. Ein Umzug baut das ganze Plugin neu auf, die Welt bleibt hier also dieselbe. */
    public RegionModule(JavaPlugin plugin, Predicate<Player> playing) {
        this.plugin = plugin;
        this.playing = playing;
        land = load();
        RegionCommand command = new RegionCommand(this);
        var registered = plugin.getCommand("gebiet");
        registered.setExecutor(command);
        registered.setTabCompleter(command);
        if (broken) {
            Bukkit.getPluginManager().registerEvents(this, plugin);
        }
        if (land == null) {
            travel = null;
            return;
        }
        LostThings lost = new LostThings(plugin, land);
        travel = new Travel(plugin, land, lost);
        for (Listener listener : List.of(new BuildRules(land), travel, lost)) {
            Bukkit.getPluginManager().registerEvents(listener, plugin);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, SAVE_TICKS, SAVE_TICKS);
        plugin.getLogger().info("Gebiete: " + land.regions.map().regions().stream()
            .map(region -> region.id() + " " + land.regions.access(region).key).collect(Collectors.joining(", ")));
    }

    private Territory load() {
        World world = SurvivalWorld.world();
        Path file = Maps.regions();
        if (!Maps.isIsland(world.getName()) || !Files.exists(file)) {
            return null;
        }
        RegionMap map = readMap(file, plugin.getDataFolder().toPath().resolve("gebiete-letzte.json"));
        if (map == null) {
            return null;
        }
        Regions regions = new Regions(map, plugin.getDataFolder().toPath().resolve("gebiete-stand.json"));
        try {
            regions.load();
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "gebiete-stand.json war nicht lesbar und liegt daneben, es gilt der Zustand aus der Karte", e);
        }
        return new Territory(world, regions);
    }

    /** Ist die Datei kaputt, gilt ihre letzte gute Fassung weiter. Null nur, wenn es noch keine gab. */
    private RegionMap readMap(Path file, Path last) {
        try {
            String json = Files.readString(file);
            RegionMap map = RegionMap.parse(json);
            keepCopy(json, last);
            return map;
        } catch (IOException | IllegalArgumentException e) {
            broken = true;
            RegionMap map = null;
            try {
                map = Files.exists(last) ? RegionMap.parse(Files.readString(last)) : null;
            } catch (IOException | IllegalArgumentException again) {
                e.addSuppressed(again);
            }
            problem = "gebiete.json ist nicht lesbar, " + (map == null ? "deshalb ist gerade ALLES offen: " : "es gilt die letzte gute Fassung: ")
                + e.getMessage();
            plugin.getLogger().log(Level.SEVERE, problem, e);
            return map;
        }
    }

    private void keepCopy(String json, Path last) {
        try {
            Files.createDirectories(last.getParent());
            Path temp = last.resolveSibling(last.getFileName() + ".tmp");
            Files.writeString(temp, json);
            Files.move(temp, last, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Kopie von gebiete.json nicht gespeichert", e);
        }
    }

    /** Nur angemeldet, wenn die Datei kaputt ist. Das soll nicht nur im Log stehen. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (event.getPlayer().hasPermission("gebiet.verwalten")) {
            event.getPlayer().sendMessage(info(problem));
        }
    }

    public void disable() {
        if (land != null) {
            save();
        }
    }

    private void save() {
        if (land.regions.isChanged()) {
            write();
        }
    }

    private boolean write() {
        try {
            land.regions.save();
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "gebiete-stand.json nicht gespeichert", e);
            return false;
        }
    }

    // -------------------------------------------------------- Für andere Module

    /** Warum sender hier nichts bauen lassen darf, null wenn doch. Die Konsole darf immer. */
    public String objection(CommandSender sender, World world, int minX, int minZ, int maxX, int maxZ) {
        if (land == null || !world.equals(land.world) || !(sender instanceof Player player) || land.mayBuild(player)) {
            return null;
        }
        for (int x = minX >> 4; x <= maxX >> 4; x++) {
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                if (land.regions.accessAt(x * 16, z * 16) != Access.OPEN) {
                    return "Der Platz reicht in die Wildnis, dort darf noch nicht gebaut werden";
                }
            }
        }
        return null;
    }

    /** Auch für Admins mit Baufreigabe bleiben automatische Hilfen hier aus. */
    public boolean isOpen(Location spot) {
        return !broken && (land == null || !land.isLocked(spot));
    }

    /** Ob etwas, das von hier aus wächst, dort in ein gesperrtes Gebiet hineinragen würde. */
    public boolean crosses(World world, int fromX, int fromZ, int x, int z) {
        return land != null && world.equals(land.world) && land.regions.accessAt(x, z) != Access.OPEN
            && land.regions.accessAt(fromX, fromZ) == Access.OPEN;
    }

    /** Ein Bautrupp hat für jemanden gebaut. */
    public void built(CommandSender sender, World world, int x, int z, int blocks) {
        if (land != null && world.equals(land.world) && sender instanceof Player player && land.regions.accessAt(x, z) == Access.OPEN) {
            land.regions.built(land.regions.at(x, z), player.getUniqueId(), player.getName(), blocks);
        }
    }

    // ------------------------------------------------------------- Ansehen, ändern

    /** Die Datei ist kaputt, null wenn nicht. */
    String warning() {
        return broken ? problem : null;
    }

    /** Null, wenn es Gebiete gibt, sonst der Grund. */
    public String problem() {
        return land == null ? problem : null;
    }

    Regions regions() {
        return land.regions;
    }

    /** Je Gebiet eine Zeile. */
    public String overview() {
        if (land == null) {
            return problem;
        }
        List<String> lines = new ArrayList<>();
        if (broken) {
            lines.add(problem);
        }
        for (Region region : land.regions.map().regions()) {
            String builders = land.regions.builders(List.of(region));
            lines.add("Etappe " + region.stage() + ", " + region.id() + ": " + region.name() + ", " + land.regions.access(region).key
                + ", " + land.regions.map().size(region) + " Chunks" + (builders.isEmpty() ? "" : ", gebaut haben " + builders)
                + (visitors(List.of(region)).isEmpty() ? "" : ", gerade dort " + visitors(List.of(region))));
        }
        return String.join("\n", lines);
    }

    String visitors(List<Region> regions) {
        return land.world.getPlayers().stream().filter(player -> regions.contains(land.at(player.getLocation())))
            .map(Player::getName).collect(Collectors.joining(", "));
    }

    /**
     * Zeigt, was eine Änderung bewirkt, und führt sie nur mit sure auch aus. IllegalArgumentException, wenn es das
     * Gebiet oder den Zustand nicht gibt.
     */
    public List<String> change(String wanted, String state, boolean sure, String actor) {
        if (land == null) {
            throw new IllegalArgumentException(problem);
        }
        Regions.Selection selection = land.regions.select(wanted);
        if (selection == null) {
            throw new IllegalArgumentException("Das Gebiet " + wanted + " gibt es nicht. Vorhanden: " + String.join(", ", land.regions.choices()));
        }
        Access next = Access.of(state);
        List<String> lines = land.regions.preview(selection, next);
        String visitors = visitors(selection.regions());
        if (next != Access.OPEN && !visitors.isEmpty()) {
            lines.add("Gerade dort: " + visitors + ".");
        }
        if (!sure || land.regions.isDone(selection, next)) {
            return lines;
        }
        selection.regions().forEach(region -> land.regions.set(region, next));
        boolean saved = write();
        plugin.getLogger().info("Gebiet " + selection.id() + " ist jetzt " + next.key + ", geändert von " + actor);
        if (next == Access.OPEN) {
            celebrate(selection);
        } else {
            Bukkit.broadcast(info(selection.title() + (next == Access.LOCKED ? " ist jetzt gesperrt: ansehen ja, verändern nein."
                : " ist jetzt eine Baustelle, dort kommt gerade niemand hinein.")));
        }
        if (next == Access.SITE) {
            travel.clearSites();
        }
        return List.of(selection.title() + " ist jetzt " + next.key + "."
            + (saved ? "" : " Es ließ sich aber nicht speichern und gilt nur bis zum Neustart, der Grund steht im Server-Log."));
    }

    private void celebrate(Regions.Selection selection) {
        Bukkit.broadcast(info(selection.opening()).decorate(TextDecoration.BOLD));
        for (Player player : Bukkit.getOnlinePlayers()) {
            // Wer gerade spielt, liest es im Chat, Titel und Glocken würden stören
            if (playing.test(player)) {
                continue;
            }
            player.showTitle(Title.title(Component.text(selection.title(), NamedTextColor.GOLD), Component.text("Der Weg ist offen", NamedTextColor.WHITE),
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofSeconds(1))));
            for (int i = 0; i < BELLS; i++) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    player.playSound(player, Sound.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1, 1);
                    player.spawnParticle(Particle.FIREWORK, player.getLocation().add(0, 3, 0), 40, 1.5, 1, 1.5, 0.05);
                }, (long) i * BELL_TICKS);
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> player.playSound(player, Sound.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, 0.7f, 1),
                (long) BELLS * BELL_TICKS);
        }
    }

    /** Schaltet um, ob ein Admin überall bauen darf. Liefert den neuen Stand. */
    boolean toggleBuilding(Player player) {
        if (land.builders.remove(player.getUniqueId())) {
            return false;
        }
        plugin.getLogger().info(player.getName() + " darf bis zum Abmelden in gesperrten Gebieten bauen");
        return land.builders.add(player.getUniqueId());
    }

    /** Wo jemand steht, null in einer anderen Welt. */
    Region here(Player player) {
        return player.getWorld().equals(land.world) ? land.at(player.getLocation()) : null;
    }

    static Component info(String text) {
        return Component.text("⚑ ", NamedTextColor.GOLD).append(Component.text(text, NamedTextColor.WHITE));
    }
}
