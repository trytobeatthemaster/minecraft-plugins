package io.github.trytobeatthemaster.serverplugin.weihnachten;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.structure.Structure;

/** Weihnachtliche Strukturen in der Welt, eingebaute und selbst gebaute. */
public final class ChristmasModule {

    private static final int DEFAULT_WEIGHT = 10;

    private final JavaPlugin plugin;
    private final Path folder;
    private final Figures figures;
    private final FindLog finds;
    private final int spacing;
    private final ChristmasPopulator populator;
    private final Worksites worksites;
    private final BoughtPlans plans;
    private final PlanStore planStore;
    /** Wird als Ganzes ersetzt, weil die Weltgenerierung in anderen Threads mitliest. */
    private volatile List<Building> buildings = List.of();
    private Function<Player, String> wayToMarket = player -> null;
    private Predicate<Player> quiet = player -> false;
    private RegionModule regions;
    private boolean closed;
    private Consumer<Location> onBuilt = middle -> { };

    /** skins: Textur zu einem Weihnachtsskin, null wenn es sie nicht gibt. */
    public ChristmasModule(JavaPlugin plugin, Function<String, ProfileProperty> skins) {
        this.plugin = plugin;
        FileConfiguration config = plugin.getConfig();
        folder = plugin.getDataFolder().toPath().resolve("weihnachten");
        figures = new Figures(skins);
        finds = new FindLog(folder.resolve("fundorte.csv"), plugin.getLogger());
        spacing = config.getInt("weihnachten.abstand");
        int zoneSpacing = config.getBoolean("weihnachten.landschaften")
            ? Math.max(ZoneMap.MIN_SPACING, config.getInt("weihnachten.landschaften-abstand")) : 0;
        reload();

        boolean structures = config.getBoolean("weihnachten.generieren");
        if (structures || zoneSpacing > 0) {
            populator = new ChristmasPopulator(spacing, structures, zoneSpacing,
                Set.copyOf(config.getStringList("weihnachten.ausgeschlossene-biome")), () -> buildings, finds,
                plugin.getLogger());
            populator.setLayout(layout());
            worlds().forEach(this::attach);
        } else {
            populator = null;
        }
        var command = plugin.getCommand("weihnacht");
        plans = new BoughtPlans(folder.resolve("gekaufte-bauplaene.txt"), plugin.getLogger());
        ChristmasCommand executor = new ChristmasCommand(plugin, this);
        planStore = new PlanStore(this, executor.marker());
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        plugin.getServer().getPluginManager().registerEvents(executor, plugin);
        plugin.getServer().getPluginManager().registerEvents(new QuestGuard(), plugin);
        worksites = new Worksites(plugin, this, folder.resolve("baustellen.txt"));
    }

    /** Was die Insel vorgibt, leer wenn sie nicht da ist. */
    private Layout layout() {
        Path file = Maps.card();
        try {
            return Files.exists(file) ? Layout.read(file) : Layout.EMPTY;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, file + " ist nicht lesbar", e);
            return Layout.EMPTY;
        }
    }

    public void disable() {
        closed = true;
        worksites.disable();
        if (populator != null) {
            populator.stop();
            plugin.getServer().getWorlds().forEach(populator::detach);
        }
    }

    /** way: wo der echte Weihnachtsmarkt steht, null wenn es keinen gibt. */
    public void setWayToMarket(Function<Player, String> way) {
        wayToMarket = way;
    }

    String wayToMarket(Player player) {
        return wayToMarket.apply(player);
    }

    /** Wer gerade etwas Wichtigeres in der Aktionsleiste liest, etwa einen Preis, sieht so lange keine Bauplan-Vorschau. */
    public void setQuiet(Predicate<Player> quiet) {
        this.quiet = quiet;
    }

    boolean isQuiet(Player player) {
        return quiet.test(player);
    }

    public void setRegions(RegionModule regions) {
        this.regions = regions;
    }

    /** Warum jemand diesen Platz noch nicht bebauen darf, null wenn doch. */
    String landProblem(CommandSender sender, World world, Building.Shape shape, int x, int z) {
        var alongX = shape.columns().stream().mapToInt(Building.Column::x).summaryStatistics();
        var alongZ = shape.columns().stream().mapToInt(Building.Column::z).summaryStatistics();
        int margin = Site.WIDE_APRON;
        return regions.objection(sender, world, x + alongX.getMin() - margin, z + alongZ.getMin() - margin, x + alongX.getMax() + margin,
            z + alongZ.getMax() + margin);
    }

    /** Abgeschaltet, etwa mitten im Umzug auf eine andere Karte. Was noch lädt, darf dann nichts mehr bauen. */
    boolean isClosed() {
        return closed;
    }

    void built(CommandSender sender, World world, Building.Shape shape, int x, int z) {
        regions.built(sender, world, x, z, shape.columns().size());
    }

    /** Bekommt die Mitte jedes Baus, mit dem ein Bautrupp fertig ist. */
    public void setOnBuilt(Consumer<Location> onBuilt) {
        this.onBuilt = onBuilt;
    }

    void built(Location middle) {
        onBuilt.accept(middle);
    }

    /** Für Welten, die erst nach dem Start dazukommen. */
    public void attach(World world) {
        if (populator != null) {
            populator.attach(world);
        }
    }

    /** Nur normale Oberwelten, keine Welten mit eigenem Generator. */
    private Stream<World> worlds() {
        return plugin.getServer().getWorlds().stream()
            .filter(world -> world.getEnvironment() == World.Environment.NORMAL && world.getGenerator() == null);
    }

    List<Building> buildings() {
        return buildings;
    }

    Building building(String id) {
        return buildings.stream().filter(building -> building.id().equals(id)).findFirst().orElse(null);
    }

    /** Baupläne zum Verkaufen. */
    public PlanStore planStore() {
        return planStore;
    }

    BoughtPlans plans() {
        return plans;
    }

    /** Bezahlt, noch nicht verbaut und auch nicht gerade im Bau. */
    boolean isUnused(UUID permit) {
        return plans.get(permit) != null && !worksites.uses(permit);
    }

    /** Bekannter Ort einer Struktur, für andere Pakete. */
    public record Place(String id, String title, String world, int x, int z) {
    }

    public List<Place> places() {
        return finds.all().stream().map(find -> {
            Building building = building(find.id());
            return new Place(find.id(), building == null ? find.id() : building.title(), find.world(), find.x(), find.z());
        }).toList();
    }

    Worksites worksites() {
        return worksites;
    }

    FindLog finds() {
        return finds;
    }

    Grid grid(World world) {
        return new Grid(world.getSeed(), spacing);
    }

    /** Verteilung der Landschaften, null wenn sie abgeschaltet sind. */
    ZoneMap zones(World world) {
        return populator == null ? null : populator.zones(world);
    }

    /** Gelände für Orte, die ein Spieler ausgesucht hat. */
    Area area(World world) {
        return populator == null || world.getEnvironment() != World.Environment.NORMAL ? new Area(world) : populator.area(world);
    }

    // ------------------------------------------------------- Eigene Strukturen

    private Path file(String id) {
        return folder.resolve("strukturen").resolve(id + ".nbt");
    }

    void save(String id, Structure structure) throws IOException {
        Path file = file(id);
        Files.createDirectories(file.getParent());
        // Erst daneben schreiben, damit eine halbe Datei nie eine gute ersetzt
        Path temp = file.resolveSibling(id + ".tmp");
        plugin.getServer().getStructureManager().saveStructure(temp.toFile(), structure);
        Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        reload();
    }

    boolean delete(String id) throws IOException {
        boolean deleted = Files.deleteIfExists(file(id));
        reload();
        return deleted;
    }

    private void reload() {
        List<Building> result = new ArrayList<>();
        for (Design design : Designs.ALL) {
            result.add(new PlanBuilding(design, weight(design.id(), design.weight()), figures));
        }
        File[] files = folder.resolve("strukturen").toFile().listFiles((directory, name) -> name.endsWith(".nbt"));
        for (File file : files == null ? new File[0] : files) {
            String id = file.getName().substring(0, file.getName().length() - 4);
            try {
                Structure structure = plugin.getServer().getStructureManager().loadStructure(file);
                if (CustomBuilding.fits(structure.getSize())) {
                    result.add(new CustomBuilding(id, weight(id, DEFAULT_WEIGHT), structure));
                } else {
                    plugin.getLogger().warning("Struktur " + id + " ist zu groß: " + structure.getSize());
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Struktur " + id + " nicht lesbar", e);
            }
        }
        buildings = List.copyOf(result);
    }

    private int weight(String id, int standard) {
        return Math.max(0, plugin.getConfig().getInt("weihnachten.gewichte." + id, standard));
    }
}
