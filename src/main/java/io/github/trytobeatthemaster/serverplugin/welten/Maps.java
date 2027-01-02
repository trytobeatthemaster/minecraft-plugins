package io.github.trytobeatthemaster.serverplugin.welten;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/**
 * Welche Karte gerade Survival ist: die Hauptwelt des Servers oder die Insel, die zusätzlich geladen wird.
 * Alles, was wir uns zu einer Karte merken, liegt für die jeweils andere in karten/ und wird beim Umzug getauscht.
 */
public final class Maps {

    static final String ISLAND = "insel";
    static final String OLD = "alt";
    private static final String FILE = "karte.yml";
    private static final String STORE = "karten";
    /** Liegt nur da, während getauscht wird, siehe {@link MapSwap}. */
    private static final String JOURNAL = "umzug.txt";
    /** Gehört zum Server oder zu Personen, nicht zu einer Karte. */
    private static final Set<String> SHARED = Set.of(FILE, STORE, "config.yml", "ki-modell.txt", "ki-verbrauch.json",
        "ki-stadtplanung.json", "ki-stadtplanung.json.neu", "ki-leitung.json", "ki-leitung.json.neu",
        "rennrekorde.yml", "schneeball-sicherungen");
    /** Selbst gebaute Vorlagen gelten auf jeder Karte. */
    private static final Path TEMPLATES = Path.of("weihnachten", "strukturen");

    private static volatile String current = OLD;
    private static volatile boolean nether = true;
    private static volatile boolean end = true;

    private Maps() {
    }

    /** Muss vor allen Modulen laufen. Wirft nur, wenn ein abgebrochener Umzug sich nicht beenden lässt, dann darf niemand spielen. */
    static void load(Plugin plugin) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        Path file = plugin.getDataFolder().toPath().resolve(FILE);
        try {
            if (Files.exists(file)) {
                yaml.loadFromString(Files.readString(file));
            }
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.SEVERE, file + " ist nicht lesbar", e);
        }
        current = yaml.getString("karte", OLD);
        nether = yaml.getBoolean("nether", true);
        end = yaml.getBoolean("ende", true);
        finishSwap(plugin);
    }

    private static void save(Path folder) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("karte", current);
        yaml.set("nether", nether);
        yaml.set("ende", end);
        MapSwap.write(folder.resolve(FILE), yaml.saveToString());
    }

    static String current() {
        return current;
    }

    static boolean isOpen(World.Environment dimension) {
        return switch (dimension) {
            case NETHER -> nether;
            case THE_END -> end;
            default -> true;
        };
    }

    static void setOpen(Plugin plugin, World.Environment dimension, boolean open) throws IOException {
        if (dimension == World.Environment.NETHER) {
            nether = open;
        } else {
            end = open;
        }
        save(plugin.getDataFolder().toPath());
    }

    /** Die Welt, in der Survival gespielt wird. */
    public static World survival() {
        World island = current.equals(ISLAND) ? Bukkit.getWorld(ISLAND) : null;
        return island != null ? island : Bukkit.getWorlds().getFirst();
    }

    /** Die Insel oder die Kreativwelt, solange sie eine Kopie der Insel ist. */
    public static boolean isIsland(String world) {
        return world.equals(ISLAND) || current.equals(ISLAND) && world.equals(Mode.CREATIVE_WORLD);
    }

    /**
     * Die Oberwelt der Karte, die gerade niemand spielt. Was dort noch geladen ist, Dorfbewohner etwa, bleibt unberührt, damit
     * nach der Rückkehr alles wieder passt.
     */
    public static boolean isResting(World world) {
        return world.getEnvironment() == World.Environment.NORMAL && Mode.of(world) == Mode.SURVIVAL && !world.equals(survival());
    }

    /** Für Werte am Spieler, die zu einer Karte gehören: Auf der Insel ist es ein anderer Schlüssel als in der alten Welt. */
    public static NamespacedKey key(Plugin plugin, String name) {
        return new NamespacedKey(plugin, current.equals(ISLAND) ? name + "_" + ISLAND : name);
    }

    /** Ordner der Insel, neben dem der Hauptwelt. Gibt es ihn, ist sie vollständig. */
    static Path island() {
        return WorldModule.folder(Bukkit.getWorlds().getFirst()).resolveSibling(ISLAND);
    }

    /** Ordner der Kreativwelt. Die der anderen Karte liegt als kreativ-alt oder kreativ-insel daneben. */
    static Path creative() {
        return island().resolveSibling(Mode.CREATIVE_WORLD);
    }

    /** Angaben zur Karte, sie kommen mit dem Paket: Klimagebiete, Landschaften und Bauwerke. */
    public static Path card() {
        return island().resolve("karte.json");
    }

    /** Einteilung der Insel in offene und gesperrte Gebiete. Fehlt sie, ist alles offen. */
    public static Path regions() {
        return island().resolve("gebiete.json");
    }

    /** Hier liegt der Stand einer Karte, die gerade nicht gespielt wird. */
    static Path store(Plugin plugin, String map) {
        return plugin.getDataFolder().toPath().resolve(STORE).resolve(map);
    }

    /** Ob auf einer Karte, die gerade ruht, schon jemand gespielt hat. Inventare entstehen erst beim Wegziehen. */
    static boolean hasBeenPlayed(Plugin plugin, String map) {
        return Files.isDirectory(store(plugin, map).resolve(ProfileStore.FOLDER));
    }

    private static Path journal(Plugin plugin) {
        return plugin.getDataFolder().toPath().resolve(STORE).resolve(JOURNAL);
    }

    /**
     * Legt den Stand der jetzigen Karte samt Kreativwelt beiseite und holt den der anderen. Läuft, während alle Module aus sind und
     * die Kreativwelt entladen ist. Geht etwas schief, liegt danach alles wieder, wo es war.
     */
    static void swap(Plugin plugin, String next) throws IOException {
        String previous = current;
        boolean netherBefore = nether;
        boolean endBefore = end;
        Path folder = plugin.getDataFolder().toPath();
        MapSwap swap = plan(folder, creative(), previous, next);
        swap.check();
        swap.save(journal(plugin));
        try {
            swap.run();
            arrive(folder, next);
        } catch (IOException e) {
            current = previous;
            nether = netherBefore;
            end = endBefore;
            swap.undo();
            Files.delete(journal(plugin));
            throw e;
        }
        Files.delete(journal(plugin));
    }

    /** Was ein Absturz mitten im Umzug übrig gelassen hat. Die Spieler sind da schon für die neue Karte gespeichert. */
    private static void finishSwap(Plugin plugin) throws IOException {
        if (!Files.exists(journal(plugin))) {
            return;
        }
        MapSwap swap = MapSwap.read(journal(plugin));
        plugin.getLogger().warning("Der Server ist mitten im Umzug stehen geblieben, der Umzug nach " + swap.next() + " wird jetzt beendet");
        swap.run();
        arrive(plugin.getDataFolder().toPath(), swap.next());
        Files.delete(journal(plugin));
    }

    private static void arrive(Path folder, String next) throws IOException {
        current = next;
        nether = next.equals(OLD);
        end = next.equals(OLD);
        save(folder);
    }

    static MapSwap plan(Path folder, Path creative, String previous, String next) throws IOException {
        Path old = folder.resolve(STORE).resolve(previous);
        Path fresh = folder.resolve(STORE).resolve(next);
        Files.createDirectories(old);
        Files.createDirectories(fresh);
        copyTemplates(folder.resolve(TEMPLATES), fresh.resolve(TEMPLATES));
        List<MapSwap.Step> steps = new ArrayList<>();
        Path creativeBefore = creative.resolveSibling(Mode.CREATIVE_WORLD + "-" + next);
        if (Files.isDirectory(creative)) {
            steps.add(new MapSwap.Step(creative, creative.resolveSibling(Mode.CREATIVE_WORLD + "-" + previous)));
        }
        if (Files.isDirectory(creativeBefore)) {
            steps.add(new MapSwap.Step(creativeBefore, creative));
        }
        steps.addAll(MapSwap.contents(folder, old, SHARED));
        steps.addAll(MapSwap.contents(fresh, folder, Set.of()));
        return new MapSwap(next, steps);
    }

    private static void copyTemplates(Path from, Path to) throws IOException {
        if (!Files.isDirectory(from) || Files.exists(to)) {
            return;
        }
        Path temp = to.resolveSibling(to.getFileName() + ".tmp");
        WorldCopy.delete(temp);
        Files.createDirectories(temp);
        try (Stream<Path> found = Files.list(from)) {
            for (Path file : found.toList()) {
                Files.copy(file, temp.resolve(file.getFileName()));
            }
        }
        Files.move(temp, to);
    }
}
