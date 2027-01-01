package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.Distance;
import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.bautrupp.CrewWorkEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

/** Befehl /weihnacht: Strukturen auflisten, finden, bauen und eigene speichern. */
final class ChristmasCommand implements TabExecutor, Listener {

    static final String BUILD_PERMISSION = "weihnacht.bauen";
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{2,32}");
    private static final int GAP_TO_PLAYER = 5;
    /** So weit um die Mitte müssen die Chunks geladen sein. */
    static final int REACH = Plan.EXTENT + Site.WIDE_APRON + 1;

    private final JavaPlugin plugin;
    private final ChristmasModule module;
    private final BuildingMarker marker;
    private final Map<UUID, Location[]> corners = new HashMap<>();

    ChristmasCommand(JavaPlugin plugin, ChristmasModule module) {
        this.plugin = plugin;
        this.module = module;
        marker = new BuildingMarker(plugin, module,
            (player, building, shape, mark, permit) ->
                raise(player, building, shape, mark.getWorld(), mark.getBlockX(), mark.getBlockZ(), true, permit));
    }

    BuildingMarker marker() {
        return marker;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        corners.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "liste" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "liste" -> list(sender);
            case "finde" -> find(sender, args);
            case "bau", "sofort", "pos1", "pos2", "speichern", "entfernen" -> {
                if (!sender.hasPermission(BUILD_PERMISSION)) {
                    tell(sender, "Das dürfen nur Admins.");
                    return true;
                }
                switch (action) {
                    case "bau" -> build(sender, args, true);
                    case "sofort" -> build(sender, args, false);
                    case "speichern" -> save(sender, args);
                    case "entfernen" -> remove(sender, args);
                    default -> corner(sender, action.equals("pos1") ? 0 : 1);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void list(CommandSender sender) {
        tell(sender, "Diese Strukturen gibt es:");
        for (Building building : module.buildings()) {
            sender.sendMessage(Component.text("  " + building.id(), NamedTextColor.GOLD)
                .append(Component.text(" " + building.title() + (building.weight() == 0 ? ", wird nicht generiert" : ""),
                    NamedTextColor.GRAY)));
        }
        tell(sender, "Und diese Landschaften: " + String.join(", ", Stream.of(Zone.values()).map(Zone::id).toList()));
    }

    // ---------------------------------------------------------------- Finden

    private void find(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            tell(sender, "Das geht nur im Spiel.");
            return;
        }
        String id = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : null;
        for (Zone zone : Zone.values()) {
            if (zone.id().equals(id)) {
                findZone(player, zone);
                return;
            }
        }
        if (id != null && module.building(id) == null) {
            tellUnknown(sender, id);
            return;
        }
        String market = PlanStore.MARKET.equals(id) ? module.wayToMarket(player) : null;
        if (market != null) {
            // Den echten mit Verkäufern, nicht die gleichnamige Kulisse
            tell(sender, market);
            return;
        }
        Location here = player.getLocation();
        World world = player.getWorld();
        var nearest = module.finds().all().stream()
            .filter(find -> find.world().equals(world.getName()) && (id == null || find.id().equals(id)))
            .min(Comparator.comparingDouble(find -> Math.hypot(find.x() - here.getX(), find.z() - here.getZ())));
        if (nearest.isPresent()) {
            FindLog.Find find = nearest.get();
            Building building = module.building(find.id());
            tell(sender, (building == null ? find.id() : building.title()) + " bei " + find.x() + " " + (find.y() + 1) + " "
                + find.z() + ", " + Distance.text(here, find.x(), find.z()) + ".");
        }
        if (nearest.isEmpty() || id == null) {
            hintUnexplored(player);
        }
    }

    private void findZone(Player player, Zone zone) {
        World world = player.getWorld();
        ZoneMap zones = module.zones(world);
        if (zones == null || world.getEnvironment() != World.Environment.NORMAL) {
            tell(player, "Weihnachtliche Landschaften gibt es hier nicht.");
            return;
        }
        Location here = player.getLocation();
        int cellX = Math.floorDiv(here.getBlockX(), zones.size());
        int cellZ = Math.floorDiv(here.getBlockZ(), zones.size());
        List<ZoneMap.Center> centers = new ArrayList<>();
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                ZoneMap.Center center = zones.centerIn(cellX + dx, cellZ + dz);
                if (center != null) {
                    centers.add(center);
                }
            }
        }
        centers.stream()
            .filter(center -> center.zone() == zone && !world.isChunkGenerated(center.x() >> 4, center.z() >> 4))
            .min(Comparator.comparingDouble(center -> Math.hypot(center.x() - here.getX(), center.z() - here.getZ())))
            .ifPresentOrElse(center -> tell(player, "Unerforscht: Bei " + center.x() + " " + center.z() + " sollte "
                    + zone.title() + " liegen, " + Distance.text(here, center.x(), center.z()) + "."),
                () -> tell(player, "In der Nähe ist alles erforscht."));
    }

    /** Nächster möglicher Bauplatz, den noch niemand betreten hat. */
    private void hintUnexplored(Player player) {
        World world = player.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) {
            tell(player, "Weihnachtsstrukturen gibt es nur in der Oberwelt.");
            return;
        }
        Location here = player.getLocation();
        Grid grid = module.grid(world);
        int cellX = Math.floorDiv(here.getBlockX() >> 4, grid.spacing());
        int cellZ = Math.floorDiv(here.getBlockZ() >> 4, grid.spacing());
        List<Grid.Spot> spots = new ArrayList<>();
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                spots.add(grid.spotIn(cellX + dx, cellZ + dz));
            }
        }
        spots.stream()
            .sorted(Comparator.comparingDouble(
                spot -> Math.hypot(spot.chunkX() * 16 + 8 - here.getX(), spot.chunkZ() * 16 + 8 - here.getZ())))
            .filter(spot -> !world.isChunkGenerated(spot.chunkX(), spot.chunkZ())).findFirst()
            .ifPresentOrElse(spot -> {
                int x = spot.chunkX() * 16 + 8;
                int z = spot.chunkZ() * 16 + 8;
                tell(player, "Unerforscht: Bei " + x + " " + z + " könnte etwas stehen, " + Distance.text(here, x, z) + ".");
            }, () -> tell(player, "In der Nähe ist alles erforscht."));
    }

    // ----------------------------------------------------------------- Bauen

    private void build(CommandSender sender, String[] args, boolean crew) {
        if (args.length < 2) {
            tell(sender, crew ? "Nutze /weihnacht bau <Struktur> für einen Bauplan, dahinter hier oder x z [Welt] für einen festen Ort."
                : "Nutze /weihnacht sofort <Struktur>, dahinter optional x z [Welt].");
            return;
        }
        Building building = module.building(args[1].toLowerCase(Locale.ROOT));
        if (building == null) {
            tellUnknown(sender, args[1]);
            return;
        }
        long seed = ThreadLocalRandom.current().nextLong();
        World world = sender instanceof Player player ? player.getWorld() : SurvivalWorld.world();
        int turns = ThreadLocalRandom.current().nextInt(4);
        int x;
        int z;
        Building.Shape shape;
        if (args.length >= 4) {
            try {
                x = Integer.parseInt(args[2]);
                z = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                tell(sender, "x und z müssen ganze Zahlen sein.");
                return;
            }
            if (args.length > 4) {
                world = plugin.getServer().getWorld(args[4]);
            }
            if (world == null || Math.abs(x) > 29_000_000 || Math.abs(z) > 29_000_000) {
                tell(sender, "Diesen Ort gibt es nicht.");
                return;
            }
            shape = building.shape(seed, turns);
        } else if (crew && sender instanceof Player player && args.length == 2) {
            tell(sender, marker.give(player, building)
                ? "Hier ist dein Bauplan. Nimm ihn in die Hand, schau auf den Platz und mach einen Rechtsklick."
                : "Dein Inventar ist voll.");
            return;
        } else if (sender instanceof Player player && (args.length == 2 || args[2].equalsIgnoreCase("hier"))) {
            // Vor den Spieler, mit der Vorderseite zu ihm
            int facing = facing(player);
            shape = building.shape(seed, facing + 2);
            int distance = GAP_TO_PLAYER + shape.columns().stream()
                .mapToInt(column -> Math.max(Math.abs(column.x()), Math.abs(column.z()))).max().orElse(0);
            x = player.getLocation().getBlockX() + new int[] {0, -1, 0, 1}[facing] * distance;
            z = player.getLocation().getBlockZ() + new int[] {1, 0, -1, 0}[facing] * distance;
        } else {
            tell(sender, "Mit Ort: /weihnacht " + args[0] + " <Struktur> <x> <z> [Welt].");
            return;
        }
        raise(sender, building, shape, world, x, z, crew, null);
    }

    /** Blickrichtung als Vierteldrehung, 0 ist Süden. */
    static int facing(Player player) {
        return Math.floorMod(Math.round(player.getYaw() / 90), 4);
    }

    /**
     * crew: Villager bauen es live, sonst steht es sofort. Eigene Strukturen gehen nur sofort.
     * permit: gekaufter Bauplan oder null. Er bleibt beim Käufer, bis der Bau wirklich losgeht.
     */
    private void raise(CommandSender sender, Building building, Building.Shape shape, World target, int x, int z, boolean crew,
                       UUID permit) {
        List<CompletableFuture<Chunk>> chunks = new ArrayList<>();
        for (int chunkX = x - REACH >> 4; chunkX <= x + REACH >> 4; chunkX++) {
            for (int chunkZ = z - REACH >> 4; chunkZ <= z + REACH >> 4; chunkZ++) {
                chunks.add(target.getChunkAtAsync(chunkX, chunkZ));
            }
        }
        CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new)).thenRunAsync(() -> {
            if (module.isClosed()) {
                return;
            }
            Site site = new Site(module.area(target), shape, x, z, true);
            int floor = site.findFloor();
            String land = module.landProblem(sender, target, shape, x, z);
            String problem = land != null ? land : floor == Area.NO_GROUND || permit == null ? site.problem()
                : Consideration.objection(target, site, shape, x, floor, z);
            if (problem != null) {
                tell(sender, problem + ". Such dir einen anderen Platz." + (permit == null ? "" : " Dein Plan bleibt dir."));
                return;
            }
            if (permit != null && !module.isUnused(permit)) {
                tell(sender, BuildingMarker.USED);
                return;
            }
            if (module.worksites().overlaps(target, x, z, REACH)) {
                tell(sender, "Hier wird gerade schon gebaut.");
                return;
            }
            if (crew && shape instanceof PlanBuilding.PlanShape plan) {
                if (module.worksites().isFull()) {
                    tell(sender, permit != null ? BuildingMarker.BUSY
                        : "Alle Bautrupps sind beschäftigt. Warte kurz oder nutze /weihnacht sofort.");
                    return;
                }
                site.prepare(floor);
                module.worksites().start(plan, target, x, floor, z, permit);
                module.built(sender, target, shape, x, z);
                if (permit != null) {
                    // Kein Fundort: Gekauftes soll niemand suchen, und es bringt keine Belohnung
                    marker.take(permit);
                    String text = sender.getName() + " lässt " + building.title() + " bauen, bei " + x + " " + (floor + 1) + " " + z + ".";
                    plugin.getServer().getOnlinePlayers().forEach(player -> tell(player, text));
                    plugin.getLogger().info(text);
                    return;
                }
                module.finds().add(new FindLog.Find(building.id(), target.getName(), x, floor, z));
                tell(sender, "Der Bautrupp ist da und baut " + building.title() + " bei " + x + " " + (floor + 1) + " " + z + ".");
                return;
            }
            site.build(floor);
            report(target, shape, x, floor, z);
            module.built(sender, target, shape, x, z);
            liftPlayers(target, shape, x, floor, z);
            module.finds().add(new FindLog.Find(building.id(), target.getName(), x, floor, z));
            tell(sender, building.title() + " steht bei " + x + " " + (floor + 1) + " " + z + ".");
        }, plugin.getServer().getScheduler().getMainThreadExecutor(plugin));
    }

    /** Hier war kein Bautrupp, trotzdem gehört es jetzt jemandem. */
    private static void report(World world, Building.Shape shape, int x, int floor, int z) {
        for (Building.Column column : shape.columns()) {
            for (int y = floor + 1; y <= floor + shape.height(); y++) {
                Block block = world.getBlockAt(x + column.x(), y, z + column.z());
                if (!block.getType().isAir()) {
                    Bukkit.getPluginManager().callEvent(new CrewWorkEvent(block, false));
                }
            }
        }
    }

    /** Wer im Weg stand, soll nicht in einer Wand stecken. */
    private static void liftPlayers(World world, Building.Shape shape, int x, int floor, int z) {
        for (Player player : world.getPlayers()) {
            Location feet = player.getLocation();
            boolean inside = shape.columns().contains(new Building.Column(feet.getBlockX() - x, feet.getBlockZ() - z))
                && feet.getY() > floor - Site.WIDE_APRON && feet.getY() <= floor + shape.height();
            if (inside && (!feet.getBlock().isPassable() || !feet.clone().add(0, 1, 0).getBlock().isPassable())) {
                feet.setY(world.getHighestBlockYAt(feet) + 1);
                player.setFallDistance(0);
                player.teleport(feet);
            }
        }
    }

    // ------------------------------------------------------- Eigene Strukturen

    private void corner(CommandSender sender, int index) {
        if (!(sender instanceof Player player)) {
            tell(sender, "Das geht nur im Spiel.");
            return;
        }
        var target = player.getTargetBlockExact(6);
        Location spot = target == null ? player.getLocation().getBlock().getLocation() : target.getLocation();
        corners.computeIfAbsent(player.getUniqueId(), key -> new Location[2])[index] = spot;
        tell(sender, "Ecke " + (index + 1) + " ist " + spot.getBlockX() + " " + spot.getBlockY() + " " + spot.getBlockZ()
            + (target == null ? " (deine Füße)." : " (angeschauter Block)."));
    }

    private void save(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            tell(sender, "Das geht nur im Spiel.");
            return;
        }
        if (args.length != 2 || !ID.matcher(args[1]).matches()) {
            tell(sender, "Nutze /weihnacht speichern <name>, erlaubt sind a-z, 0-9, _ und -.");
            return;
        }
        if (Designs.ALL.stream().anyMatch(design -> design.id().equals(args[1]))) {
            tell(sender, "So heißt schon eine eingebaute Struktur.");
            return;
        }
        Location[] spots = corners.getOrDefault(player.getUniqueId(), new Location[2]);
        if (spots[0] == null || spots[1] == null || !spots[0].getWorld().equals(spots[1].getWorld())) {
            tell(sender, "Setze zuerst zwei gegenüberliegende Ecken mit /weihnacht pos1 und /weihnacht pos2. "
                + "Die unterste Schicht wird der Boden.");
            return;
        }
        BlockVector size = new BlockVector(Math.abs(spots[0].getBlockX() - spots[1].getBlockX()) + 1,
            Math.abs(spots[0].getBlockY() - spots[1].getBlockY()) + 1,
            Math.abs(spots[0].getBlockZ() - spots[1].getBlockZ()) + 1);
        if (!CustomBuilding.fits(size)) {
            tell(sender, "Höchstens " + CustomBuilding.MAX_WIDTH + " x " + CustomBuilding.MAX_WIDTH + " Blöcke breit und "
                + (Plan.TOP + 1) + " hoch, mindestens 2 hoch.");
            return;
        }
        Location origin = new Location(spots[0].getWorld(), Math.min(spots[0].getBlockX(), spots[1].getBlockX()),
            Math.min(spots[0].getBlockY(), spots[1].getBlockY()), Math.min(spots[0].getBlockZ(), spots[1].getBlockZ()));
        Structure structure = plugin.getServer().getStructureManager().createStructure();
        structure.fill(origin, size, false);
        try {
            module.save(args[1], structure);
            tell(sender, args[1] + " ist gespeichert und taucht ab jetzt in neuen Gebieten auf.");
        } catch (IOException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Struktur nicht gespeichert", e);
            tell(sender, "Speichern hat nicht geklappt, siehe Server-Log.");
        }
    }

    private void remove(CommandSender sender, String[] args) {
        if (args.length != 2 || !ID.matcher(args[1]).matches()) {
            tell(sender, "Nutze /weihnacht entfernen <name>.");
            return;
        }
        try {
            tell(sender, module.delete(args[1]) ? args[1] + " wird nicht mehr generiert."
                : "Eine eigene Struktur mit diesem Namen gibt es nicht. Eingebaute schaltest du in der config.yml ab.");
        } catch (IOException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Struktur nicht gelöscht", e);
            tell(sender, "Löschen hat nicht geklappt, siehe Server-Log.");
        }
    }

    // ---------------------------------------------------------------- Helfer

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        boolean admin = sender.hasPermission(BUILD_PERMISSION);
        Stream<String> options = Stream.empty();
        if (args.length == 1) {
            options = admin ? Stream.of("liste", "finde", "bau", "sofort", "pos1", "pos2", "speichern", "entfernen")
                : Stream.of("liste", "finde");
        } else if (args.length == 2) {
            options = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "finde" -> Stream.concat(module.buildings().stream().map(Building::id),
                    Stream.of(Zone.values()).map(Zone::id));
                case "bau", "sofort" -> module.buildings().stream().map(Building::id);
                case "entfernen" -> module.buildings().stream().filter(CustomBuilding.class::isInstance).map(Building::id);
                default -> Stream.empty();
            };
        } else if (args.length == 3 && admin && (args[0].equalsIgnoreCase("bau") || args[0].equalsIgnoreCase("sofort"))) {
            options = Stream.of("hier");
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.startsWith(typed)).toList();
    }

    private void tellUnknown(CommandSender sender, String id) {
        tell(sender, "Die Struktur " + id + " gibt es nicht. /weihnacht liste zeigt alle.");
    }

    static void tell(CommandSender sender, String text) {
        sender.sendMessage(Component.text("🎄 ", NamedTextColor.GREEN).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
