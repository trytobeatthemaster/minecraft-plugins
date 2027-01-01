package io.github.trytobeatthemaster.serverplugin.welten;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.event.entity.EntityPortalReadyEvent;
import io.papermc.paper.event.world.StructuresLocateEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.PortalType;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Befehl /insel: holt die fertige Insel im laufenden Betrieb und macht sie zur Survival-Welt. Die Hauptwelt des Servers
 * bleibt unberührt im Hintergrund, deshalb geht es jederzeit zurück.
 */
public final class IslandModule implements TabExecutor, Listener {

    /** Baut das Plugin ab, führt etwas aus und baut es wieder auf. */
    public interface Restart {
        void around(Runnable between);
    }

    private static final int REPORT_TICKS = 100;
    private static final int LOCATE_RADIUS = 12;

    private record Site(String structure, int x, int z) {
    }

    private record Visit(Location from, GameMode mode) {
    }

    private final JavaPlugin plugin;
    private final WorldModule worlds;
    private final Predicate<Player> busy;
    private final Restart restart;
    private final Map<UUID, Visit> visits = new HashMap<>();
    private final ClimatePack climates = ClimatePack.read();
    private List<Site> sites = List.of();
    /** Anfang der Kennungen von Bauwerken, die nach Seed verteilt sind, zum Beispiel mineshaft. */
    private List<String> scattered = List.of();
    private volatile boolean cancelled;
    /** Was gerade geschieht, null wenn nichts. */
    private volatile String work;
    private volatile long total;
    private volatile long loaded;

    public IslandModule(JavaPlugin plugin, WorldModule worlds, Predicate<Player> busy, Restart restart) {
        this.plugin = plugin;
        this.worlds = worlds;
        this.busy = busy;
        this.restart = restart;
        var command = plugin.getCommand("insel");
        command.setExecutor(this);
        command.setTabCompleter(this);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        if (Files.isDirectory(Maps.island())) {
            sites = readSites();
        }
    }

    public void disable() {
        cancelled = true;
        List.copyOf(visits.keySet()).stream().map(Bukkit::getPlayer).forEach(this::endVisit);
    }

    /** Vor allen anderen Modulen, damit jedes die richtige Survival-Welt vorfindet. */
    public static void openCurrent(JavaPlugin plugin) {
        try {
            Maps.load(plugin);
        } catch (IOException | RuntimeException e) {
            // Halb getauscht darf niemand spielen, sonst vermischen sich die beiden Karten
            Bukkit.shutdown();
            throw new IllegalStateException("Ein abgebrochener Umzug ließ sich nicht beenden, der Server fährt deshalb herunter. Was wohin "
                + "gehört, steht in plugins/ServerPlugin/karten/umzug.txt", e);
        }
        boolean written = writeClimates(plugin);
        if (!Maps.current().equals(Maps.ISLAND)) {
            return;
        }
        if (written && lacksClimates() && Files.isDirectory(Maps.island())) {
            // Etwa nach einem Versionswechsel. Ein Start später sind sie da, und solange darf niemand in der falschen Welt spielen
            plugin.getLogger().warning("Die Klimagebiete der Insel waren veraltet und sind neu geschrieben, der Server startet deshalb noch einmal");
            Bukkit.restart();
            return;
        }
        World island = open();
        if (island == null) {
            plugin.getLogger().severe("Die Insel konnte nicht geladen werden, gespielt wird in der alten Welt");
            return;
        }
        // Steht auch in der level.dat, nach einem Absturz kurz nach dem Umzug aber noch nicht
        Bukkit.getServer().setRespawnWorld(island);
    }

    private static World open() {
        World world = Bukkit.getWorld(Maps.ISLAND);
        // Seed, Startpunkt und Grenze stehen in den Dateien der Insel
        return world != null ? world : Files.isDirectory(Maps.island()) && !lacksClimates() ? new WorldCreator(Maps.ISLAND).createWorld() : null;
    }

    /**
     * Legt die Klimagebiete der Insel als Datenpaket in die Hauptwelt. Der Server liest Datenpakete vor allen Plugins, deshalb
     * wirkt es erst beim nächsten Start.
     */
    private static boolean writeClimates(JavaPlugin plugin) {
        try {
            Path game = ClimatePack.gameData(Bukkit.getServer().getClass());
            boolean written = ClimatePack.read().write(game, ClimatePack.gameFormat(game),
                Bukkit.getServer().getLevelDirectory().resolve("datapacks").resolve(ClimatePack.FOLDER), false);
            if (written) {
                plugin.getLogger().info("Klimagebiete der Insel geschrieben, sie gelten ab dem nächsten Start");
            }
            return written;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Die Klimagebiete der Insel ließen sich nicht schreiben", e);
            return false;
        }
    }

    /** Ob dem Server Klimagebiete fehlen, die auf der Insel vorkommen. Das Spiel würde sie beim Laden für immer durch Ebenen ersetzen. */
    private static boolean lacksClimates() {
        try {
            var known = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME);
            JsonObject card = JsonParser.parseString(Files.readString(Maps.card())).getAsJsonObject();
            return card.has("klima") && card.getAsJsonArray("klima").asList().stream()
                .anyMatch(name -> known.get(NamespacedKey.fromString(name.getAsString())) == null);
        } catch (IOException | RuntimeException e) {
            Bukkit.getLogger().log(Level.SEVERE, "karte.json der Insel ist nicht lesbar", e);
            return true;
        }
    }

    // ----------------------------------------------------------------- Befehle

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "status" : args[0].toLowerCase();
        boolean sure = args.length > 1 && args[1].equalsIgnoreCase("ja");
        switch (action) {
            case "vorbereiten" -> prepare(sender);
            case "abbrechen" -> {
                cancelled = true;
                tell(sender, work != null ? "Das Vorbereiten wird angehalten. /insel vorbereiten fängt wieder an." : "Es läuft gerade nichts.");
            }
            case "ansehen" -> visit(sender);
            case "umziehen" -> move(sender, Maps.ISLAND, sure);
            case "zurueck", "zurück" -> move(sender, Maps.OLD, sure);
            case "nether", "ende" -> gate(sender, action, args.length > 1 ? args[1] : "");
            default -> status(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options = args.length == 1 ? List.of("status", "vorbereiten", "abbrechen", "ansehen", "umziehen", "zurueck", "nether", "ende")
            : args.length == 2 && (args[0].equals("nether") || args[0].equals("ende")) ? List.of("auf", "zu") : List.of();
        return options.stream().filter(option -> option.startsWith(args[args.length - 1].toLowerCase())).toList();
    }

    private void status(CommandSender sender) {
        boolean here = Files.isDirectory(Maps.island());
        boolean active = Maps.current().equals(Maps.ISLAND);
        tell(sender, "Survival spielt " + (active ? "auf der Insel." : "in der alten Welt.") + " Nether " + (Maps.isOpen(World.Environment.NETHER)
            ? "offen" : "zu") + ", Ende " + (Maps.isOpen(World.Environment.THE_END) ? "offen." : "zu."));
        if (work != null) {
            tell(sender, progress());
        } else if (!here) {
            requirements(sender);
        } else if (!active && lacksClimates()) {
            tell(sender, missing());
        } else if (!active) {
            offer(sender, "Die Insel ist bereit.", "/insel ansehen", "/insel umziehen");
        }
    }

    // -------------------------------------------------------------- Vorbereiten

    private Path file() {
        return Maps.store(plugin, "download").resolve(IslandPackage.FILE);
    }

    private String progress() {
        return work + ": " + (loaded >> 20) + " von " + (total >> 20) + " MB";
    }

    /** Sagt, was zum Vorbereiten noch fehlt. Das Paket nur, wenn es losgehen kann, sonst null. */
    private IslandPackage requirements(CommandSender sender) {
        try {
            Files.createDirectories(file().getParent());
            IslandPackage source = IslandPackage.read();
            if (source == null) {
                tell(sender, "Diese Fassung des Plugins kennt die Karte noch nicht, in der Jar fehlen Prüfsumme und Größe. Die kommen mit einem "
                    + "Update des Plugins, vorher geht es nicht weiter. " + (Files.exists(file()) ? IslandPackage.FILE + " liegt schon bereit."
                    : "Die Datei " + IslandPackage.FILE + " fehlt auch noch. " + IslandPackage.place(file())));
                return null;
            }
            String missing = source.isByHand() ? source.missing(file()) : null;
            if (missing != null) {
                tell(sender, missing + " Danach: /insel vorbereiten");
                return null;
            }
            offer(sender, source.isByHand() ? IslandPackage.FILE + " liegt bereit, " + (source.bytes() >> 20) + " MB. Als Nächstes wird sie geprüft und ausgepackt."
                : "Die Insel ist noch nicht auf dem Server.", "/insel vorbereiten");
            return source;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "insel.properties oder der Ordner für die Karte ist nicht lesbar", e);
            tell(sender, "Das Paket der Karte lässt sich nicht ansehen: " + e.getMessage() + ". Näheres steht im Server-Log.");
            return null;
        }
    }

    private void prepare(CommandSender sender) {
        if (work != null) {
            tell(sender, "Das läuft schon. " + progress());
            return;
        }
        if (Files.isDirectory(Maps.island())) {
            status(sender);
            return;
        }
        IslandPackage source = requirements(sender);
        if (source != null) {
            cancelled = false;
            next(source.isByHand() ? "Prüfen" : "Herunterladen", source.bytes());
            tell(sender, "Es geht los, ihr könnt weiterspielen. Anhalten: /insel abbrechen");
            fetch(sender, source);
        }
    }

    private void next(String step, long size) {
        loaded = 0;
        total = size;
        work = step;
    }

    private void fetch(CommandSender sender, IslandPackage source) {
        Path target = Maps.island();
        Path file = file();
        Path temp = Bukkit.getWorldContainer().toPath().resolve("insel.tmp");
        var reports = Bukkit.getScheduler().runTaskTimer(plugin, () -> tell(sender, progress()),
            REPORT_TICKS, REPORT_TICKS);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String result;
            try {
                source.download(file, done -> loaded = done, () -> cancelled);
                next("Prüfen", source.bytes());
                source.verify(file, done -> loaded = done, () -> cancelled);
                next("Auspacken", source.unpacked());
                source.unpack(file, temp, target, done -> loaded = done, () -> cancelled);
                Files.delete(file);
                // Fundorte und Ähnliches, was die Insel schon mitbringt
                if (Files.isDirectory(target.resolve("stand")) && !Files.exists(Maps.store(plugin, Maps.ISLAND))) {
                    Files.move(target.resolve("stand"), Maps.store(plugin, Maps.ISLAND));
                }
                result = null;
            } catch (CancellationException e) {
                result = "Angehalten. An der Welt hat sich nichts geändert.";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Die Insel konnte nicht geholt werden", e);
                result = "Das hat nicht geklappt. " + e.getMessage() + " An der Welt hat sich nichts geändert.";
            }
            work = null;
            if (!plugin.isEnabled()) {
                return;
            }
            String problem = result;
            Bukkit.getScheduler().runTask(plugin, () -> {
                reports.cancel();
                if (problem != null) {
                    tell(sender, problem);
                    return;
                }
                sites = readSites();
                tell(sender, "Die Karte ist ausgepackt. " + IslandPackage.FILE + " wird nicht mehr gebraucht und ist gelöscht.");
                status(sender);
            });
        });
    }

    // ------------------------------------------------------------------ Ansehen

    /** Als Zuschauer, damit nichts von einer Karte auf die andere gelangt. */
    private void visit(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            tell(sender, "Das geht nur im Spiel.");
            return;
        }
        if (visits.containsKey(player.getUniqueId())) {
            endVisit(player);
            return;
        }
        if (busy.test(player) || player.isDead()) {
            tell(sender, "Das geht erst nach dem Spiel.");
            return;
        }
        World island = open();
        if (island == null || Maps.current().equals(Maps.ISLAND)) {
            tell(sender, island == null ? missing() : "Ihr spielt schon auf der Insel.");
            return;
        }
        visits.put(player.getUniqueId(), new Visit(player.getLocation(), player.getGameMode()));
        player.leaveVehicle();
        player.setGameMode(GameMode.SPECTATOR);
        player.teleport(island.getSpawnLocation().add(0.5, 40, 0.5));
        offer(player, "Du schwebst als Zuschauer über der Insel. Noch einmal bringt dich zurück.", "/insel ansehen");
    }

    private static String missing() {
        return !Files.isDirectory(Maps.island()) ? "Die Insel ist noch nicht da."
            : !lacksClimates() ? "Die Insel ist da, ließ sich aber nicht laden. Der Grund steht im Server-Log."
            : "Die Insel ist da, aber der Server kennt ihre Klimagebiete noch nicht. Einmal neu starten, dann geht es weiter.";
    }

    private void endVisit(Player player) {
        Visit visit = player == null ? null : visits.remove(player.getUniqueId());
        if (visit != null) {
            player.teleport(visit.from());
            player.setGameMode(visit.mode());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        endVisit(event.getPlayer());
    }

    // ------------------------------------------------------------------- Umzug

    private void move(CommandSender sender, String next, boolean sure) {
        boolean toIsland = next.equals(Maps.ISLAND);
        if (Maps.current().equals(next)) {
            tell(sender, toIsland ? "Ihr spielt schon auf der Insel." : "Ihr spielt schon in der alten Welt.");
            return;
        }
        if (work != null || worlds.isCopying()) {
            tell(sender, "Im Hintergrund wird noch kopiert. Versuch es gleich noch einmal.");
            return;
        }
        List.copyOf(visits.keySet()).stream().map(Bukkit::getPlayer).forEach(this::endVisit);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (busy.test(player) || player.isDead()) {
                tell(sender, player.getName() + " steckt noch in einem Spiel oder ist tot. Erst danach geht es los.");
                return;
            }
        }
        World target = toIsland ? open() : Bukkit.getWorlds().getFirst();
        if (target == null) {
            if (Files.isDirectory(Maps.island())) {
                tell(sender, missing());
            } else {
                offer(sender, missing(), "/insel vorbereiten");
            }
            return;
        }
        String obstacle = toIsland ? obstacle(target) : null;
        if (obstacle != null) {
            tell(sender, obstacle);
            return;
        }
        boolean played = Maps.hasBeenPlayed(plugin, next);
        if (!sure) {
            offer(sender, toIsland ? "Alle ziehen auf die Insel" + (played ? ", mit dem Stand von damals." : " und fangen dort bei null an.")
                + " Inventare, Taler, Häuser, Bewohner und Kreativwelt der alten Karte werden aufgehoben, mit /insel zurueck ist alles wieder da."
                : "Alle ziehen zurück in die alte Welt, mit dem Stand von damals. Der Stand der Insel wird aufgehoben.",
                "/insel " + (toIsland ? "umziehen" : "zurueck") + " ja");
            return;
        }
        String previous = Maps.current();
        plugin.getLogger().info("Umzug von " + previous + " nach " + next + ", ausgelöst von " + sender.getName());
        List<Player> moved = new ArrayList<>();
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) {
            if (!worlds.moveTo(player, next, target)) {
                moved.forEach(other -> worlds.moveTo(other, previous, Maps.survival()));
                tell(sender, player.getName() + " ließ sich nicht umziehen, deshalb bleiben alle hier. Der Grund steht im Server-Log.");
                return;
            }
            moved.add(player);
        }
        boolean[] done = {false};
        restart.around(() -> {
            try {
                WorldModule.unloadCreative();
                Maps.swap(plugin, next);
                Bukkit.getServer().setRespawnWorld(target);
                done[0] = true;
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Der Umzug hat nicht geklappt", e);
            }
        });
        if (!done[0]) {
            tell(sender, "Der Umzug hat nicht geklappt, gespielt wird weiter auf der bisherigen Karte. Der Grund steht im Server-Log.");
            return;
        }
        Bukkit.broadcast(info(!toIsland ? "Ihr seid zurück in der alten Welt."
            : played ? "Ihr seid zurück auf der Insel, alles ist wie damals." : "Willkommen auf der Insel! Alles beginnt von vorn."));
    }

    private String obstacle(World island) {
        try {
            String shortage = WorldModule.creativeObstacle(Maps.ISLAND, island);
            return shortage == null ? null : "Beim Umzug wird die Insel für die Kreativwelt kopiert. " + shortage + " Mach erst Platz.";
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Der freie Platz ist nicht lesbar", e);
            return "Der freie Platz lässt sich nicht prüfen. Der Grund steht im Server-Log.";
        }
    }

    // -------------------------------------------------------- Nether und Ende

    private void gate(CommandSender sender, String name, String wanted) {
        World.Environment dimension = name.equals("nether") ? World.Environment.NETHER : World.Environment.THE_END;
        String title = name.equals("nether") ? "Der Nether" : "Das Ende";
        if (!wanted.equals("auf") && !wanted.equals("zu")) {
            tell(sender, title + " ist " + (Maps.isOpen(dimension) ? "offen." : "zu.") + " Ändern mit /insel " + name + " auf oder zu.");
            return;
        }
        try {
            Maps.setOpen(plugin, dimension, wanted.equals("auf"));
            tell(sender, title + " ist jetzt " + (wanted.equals("auf") ? "offen." : "zu."));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "karte.yml nicht schreibbar", e);
            tell(sender, "Das ließ sich nicht speichern.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortalLit(PortalCreateEvent event) {
        if (event.getReason() == PortalCreateEvent.CreateReason.FIRE && !Maps.isOpen(World.Environment.NETHER)) {
            event.setCancelled(true);
            if (event.getEntity() instanceof Player player) {
                player.sendMessage(info("Die Flamme zuckt kurz und erlischt. Auf der anderen Seite hält jemand das Tor zu."));
            }
        }
    }

    /** Portale kennen nur die Hauptwelt des Servers. Aus dem Nether geht es dorthin, wo Survival gerade spielt. */
    @EventHandler(ignoreCancelled = true)
    public void onPortalReady(EntityPortalReadyEvent event) {
        if (event.getPortalType() == PortalType.NETHER && event.getEntity().getWorld().getEnvironment() == World.Environment.NETHER) {
            event.setTargetWorld(Maps.survival());
        }
        if (event.getTargetWorld() != null && !Maps.isOpen(event.getTargetWorld().getEnvironment())) {
            event.setCancelled(true);
        }
    }

    /** Deckt jeden Weg ab: Portale, Teleport zu anderen, eigene Punkte, Befehle. Admins dürfen immer. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        World to = event.getTo().getWorld();
        if (!to.equals(event.getFrom().getWorld()) && !Maps.isOpen(to.getEnvironment()) && !event.getPlayer().isOp()) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(info("Dorthin führt noch kein Weg"));
        }
    }

    // ------------------------------------------------------------ Dorfbewohner

    /** Das Spiel kennt zu jedem seiner Biome die Tracht, unsere hält es alle für Ebenen. */
    @EventHandler(ignoreCancelled = true)
    public void onBirth(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.BREEDING && event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) {
            return;
        }
        String people = event.getEntity() instanceof Villager || event.getEntity() instanceof ZombieVillager
            ? climates.people(event.getLocation().getBlock().getBiome().getKey().toString()) : null;
        Villager.Type type = people == null ? null : Registry.VILLAGER_TYPE.get(NamespacedKey.minecraft(people));
        if (type != null && event.getEntity() instanceof Villager villager && villager.getVillagerType() == Villager.Type.PLAINS) {
            villager.setVillagerType(type);
        } else if (type != null && event.getEntity() instanceof ZombieVillager villager && villager.getVillagerType() == Villager.Type.PLAINS) {
            villager.setVillagerType(type);
        }
    }

    // ---------------------------------------------------------------- Bauwerke

    /** Feste Bauwerke liegen, wo die Karte sie will. Das Spiel würde sie an den Stellen suchen, die zum Seed gehören. */
    @EventHandler
    public void onLocate(StructuresLocateEvent event) {
        if (!Maps.current().equals(Maps.ISLAND) && !event.getWorld().getName().equals(Maps.ISLAND)
            || Mode.of(event.getWorld()) == null || event.getWorld().getEnvironment() != World.Environment.NORMAL) {
            return;
        }
        Location from = event.getOrigin();
        double nearest = Double.MAX_VALUE;
        boolean exists = false;
        for (var structure : event.getStructures()) {
            var key = io.papermc.paper.registry.RegistryAccess.registryAccess()
                .getRegistry(io.papermc.paper.registry.RegistryKey.STRUCTURE).getKey(structure);
            exists |= key != null && scattered.stream().anyMatch(key.getKey()::startsWith);
            for (Site site : sites) {
                double distance = Math.hypot(site.x() - from.getX(), site.z() - from.getZ());
                if (key != null && site.structure().equals(key.getKey()) && distance < nearest) {
                    nearest = distance;
                    event.setResult(new StructuresLocateEvent.Result(new Location(event.getWorld(), site.x(), 32, site.z()), structure));
                }
            }
        }
        // Was es hier nicht gibt, würde das Spiel weit hinter der Grenze suchen und dort Gelände erzeugen
        if (!exists && event.getResult() == null) {
            event.setCancelled(true);
        }
        event.setRadius(Math.min(event.getRadius(), LOCATE_RADIUS));
    }

    private List<Site> readSites() {
        List<Site> result = new ArrayList<>();
        try {
            JsonObject card = JsonParser.parseString(Files.readString(Maps.card())).getAsJsonObject();
            for (var entry : card.getAsJsonArray("strukturen")) {
                JsonObject site = entry.getAsJsonObject();
                result.add(new Site(site.get("art").getAsString().replace("minecraft:", ""), site.get("x").getAsInt(), site.get("z").getAsInt()));
            }
            if (card.has("zufall")) {
                scattered = card.getAsJsonArray("zufall").asList().stream()
                    .map(name -> name.getAsString().replace("minecraft:", "").replaceAll("ies$", "y").replaceAll("s$", "")).toList();
            }
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Die Bauwerke der Insel sind nicht lesbar", e);
        }
        return result;
    }

    // ------------------------------------------------------------------- Texte

    private void offer(CommandSender sender, String text, String... commands) {
        Component message = info(text);
        for (String command : commands) {
            message = message.append(Component.text(" [" + command + "]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand(command)));
        }
        sender.sendMessage(message);
    }

    private static void tell(CommandSender sender, String text) {
        sender.sendMessage(info(text));
    }

    private static Component info(String text) {
        return Component.text("⚓ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
