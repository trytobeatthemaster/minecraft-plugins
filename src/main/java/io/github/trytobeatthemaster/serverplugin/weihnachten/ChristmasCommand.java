package io.github.trytobeatthemaster.serverplugin.weihnachten;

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
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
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

    private static final String BUILD_PERMISSION = "weihnacht.bauen";
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{2,32}");
    private static final int GAP_TO_PLAYER = 5;

    private final JavaPlugin plugin;
    private final ChristmasModule module;
    private final Map<UUID, Location[]> corners = new HashMap<>();

    ChristmasCommand(JavaPlugin plugin, ChristmasModule module) {
        this.plugin = plugin;
        this.module = module;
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
        Location here = player.getLocation();
        World world = player.getWorld();
        var nearest = module.finds().all().stream()
            .filter(find -> find.world().equals(world.getName()) && (id == null || find.id().equals(id)))
            .min(Comparator.comparingDouble(find -> Math.hypot(find.x() - here.getX(), find.z() - here.getZ())));
        if (nearest.isPresent()) {
            FindLog.Find find = nearest.get();
            Building building = module.building(find.id());
            tell(sender, (building == null ? find.id() : building.title()) + " bei " + find.x() + " " + (find.y() + 1) + " "
                + find.z() + ", " + distance(here, find.x(), find.z()));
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
                    + zone.title() + " liegen, " + distance(here, center.x(), center.z())),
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
                tell(player, "Unerforscht: Bei " + x + " " + z + " könnte etwas stehen, " + distance(here, x, z));
            }, () -> tell(player, "In der Nähe ist alles erforscht."));
    }

    private static String distance(Location from, int x, int z) {
        double dx = x - from.getX();
        double dz = z - from.getZ();
        String[] names = {"Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten", "Osten", "Südosten"};
        int index = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45), 8);
        return Math.round(Math.hypot(dx, dz)) + " Blöcke Richtung " + names[index] + ".";
    }

    // ----------------------------------------------------------------- Bauen

    /** crew: Villager bauen es live, sonst steht es sofort. Eigene Strukturen gehen nur sofort. */
    private void build(CommandSender sender, String[] args, boolean crew) {
        if (args.length < 2) {
            tell(sender, "Nutze /weihnacht " + args[0] + " <Struktur> [x z] [Welt].");
            return;
        }
        Building building = module.building(args[1].toLowerCase(Locale.ROOT));
        if (building == null) {
            tellUnknown(sender, args[1]);
            return;
        }
        if (crew && building.id().equals("weihnachtsmarkt")) {
            tell(sender, "Den großen Markt bauen Villager mit /weihnachtsmarkt. Den kleinen gibt es mit "
                + "/weihnacht sofort weihnachtsmarkt.");
            return;
        }
        PlanBuilding live = crew && building instanceof PlanBuilding plan ? plan : null;
        if (live != null && module.worksites().isFull()) {
            tell(sender, "Alle Bautrupps sind beschäftigt. Warte kurz oder nutze /weihnacht sofort.");
            return;
        }
        long seed = ThreadLocalRandom.current().nextLong();
        World world = sender instanceof Player player ? player.getWorld() : plugin.getServer().getWorlds().getFirst();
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
            shape = building.shape(new Random(seed), turns);
        } else if (sender instanceof Player player) {
            // Vor den Spieler, mit der Vorderseite zu ihm
            int facing = Math.floorMod(Math.round(player.getYaw() / 90), 4);
            turns = (facing + 2) % 4;
            shape = building.shape(new Random(seed), turns);
            int distance = GAP_TO_PLAYER + shape.columns().stream()
                .mapToInt(column -> Math.max(Math.abs(column.x()), Math.abs(column.z()))).max().orElse(0);
            x = player.getLocation().getBlockX() + new int[] {0, -1, 0, 1}[facing] * distance;
            z = player.getLocation().getBlockZ() + new int[] {1, 0, -1, 0}[facing] * distance;
        } else {
            tell(sender, "Von hier aus nur mit Ort: /weihnacht " + args[0] + " <Struktur> <x> <z> [Welt].");
            return;
        }
        World target = world;
        int finalTurns = turns;
        int reach = Plan.EXTENT + Site.APRON + 1;
        List<CompletableFuture<Chunk>> chunks = new ArrayList<>();
        for (int chunkX = x - reach >> 4; chunkX <= x + reach >> 4; chunkX++) {
            for (int chunkZ = z - reach >> 4; chunkZ <= z + reach >> 4; chunkZ++) {
                chunks.add(target.getChunkAtAsync(chunkX, chunkZ));
            }
        }
        CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new)).thenRunAsync(() -> {
            Site site = new Site(new Area(target), shape, x, z);
            int floor = site.findFloor();
            if (floor == Area.NO_GROUND) {
                tell(sender, "Hier ist kein Platz: Es braucht ziemlich ebenes, trockenes Gelände ohne Gebautes.");
                return;
            }
            if (module.worksites().overlaps(target, x, z, reach)) {
                tell(sender, "Hier wird gerade schon gebaut.");
                return;
            }
            if (live != null && !module.worksites().isFull()) {
                site.blendApron(floor);
                module.worksites().start(live, target, x, floor, z, seed, finalTurns);
                module.finds().add(new FindLog.Find(building.id(), target.getName(), x, floor, z));
                tell(sender, "Der Bautrupp ist da und baut " + building.title() + " bei " + x + " " + (floor + 1) + " " + z + ".");
                return;
            }
            site.build(floor);
            module.finds().add(new FindLog.Find(building.id(), target.getName(), x, floor, z));
            tell(sender, building.title() + " steht bei " + x + " " + (floor + 1) + " " + z + ".");
        }, plugin.getServer().getScheduler().getMainThreadExecutor(plugin));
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
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.startsWith(typed)).toList();
    }

    private void tellUnknown(CommandSender sender, String id) {
        tell(sender, "Die Struktur " + id + " gibt es nicht. /weihnacht liste zeigt alle.");
    }

    private static void tell(CommandSender sender, String text) {
        sender.sendMessage(Component.text("🎄 ", NamedTextColor.GREEN).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
