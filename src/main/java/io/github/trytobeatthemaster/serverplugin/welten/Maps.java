package io.github.trytobeatthemaster.serverplugin.welten;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
    /** Gehört zum Server oder zu Personen, nicht zu einer Karte. */
    private static final Set<String> SHARED = Set.of(FILE, STORE, "config.yml", "ki-modell.txt", "ki-verbrauch.json",
        "rennrekorde.yml", "schneeball-sicherungen");
    /** Selbst gebaute Vorlagen gelten auf jeder Karte. */
    private static final Path TEMPLATES = Path.of("weihnachten", "strukturen");

    private static volatile String current = OLD;
    private static volatile boolean nether = true;
    private static volatile boolean end = true;

    private Maps() {
    }

    /** Muss vor allen Modulen laufen. */
    public static void load(Plugin plugin) {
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
    }

    private static void save(Path folder) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("karte", current);
        yaml.set("nether", nether);
        yaml.set("ende", end);
        Files.createDirectories(folder);
        Path temp = folder.resolve(FILE + ".tmp");
        Files.writeString(temp, yaml.saveToString());
        Files.move(temp, folder.resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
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

    /** Legt den Stand der jetzigen Karte beiseite und holt den der anderen. Läuft, während alle Module aus sind. */
    static void swap(Plugin plugin, String next) throws IOException {
        String previous = current;
        Path folder = plugin.getDataFolder().toPath();
        exchange(folder, store(plugin, previous), store(plugin, next));
        current = next;
        try {
            save(folder);
        } catch (IOException e) {
            current = previous;
            exchange(folder, store(plugin, next), store(plugin, previous));
            throw e;
        }
    }

    /** Alles oder nichts: Geht unterwegs etwas schief, liegt danach alles wieder, wo es war. */
    static void exchange(Path folder, Path old, Path fresh) throws IOException {
        Files.createDirectories(old);
        Files.createDirectories(fresh);
        List<Path[]> moved = new ArrayList<>();
        try {
            for (Path entry : entries(folder)) {
                if (!SHARED.contains(entry.getFileName().toString())) {
                    move(entry, old.resolve(entry.getFileName()), moved);
                }
            }
            for (Path entry : entries(fresh)) {
                move(entry, folder.resolve(entry.getFileName()), moved);
            }
        } catch (IOException e) {
            for (Path[] step : moved.reversed()) {
                Files.move(step[1], step[0]);
            }
            throw e;
        }
        if (Files.isDirectory(old.resolve(TEMPLATES)) && !Files.exists(folder.resolve(TEMPLATES))) {
            Files.createDirectories(folder.resolve(TEMPLATES));
            for (Path file : entries(old.resolve(TEMPLATES))) {
                Files.copy(file, folder.resolve(TEMPLATES).resolve(file.getFileName()));
            }
        }
    }

    private static void move(Path from, Path to, List<Path[]> moved) throws IOException {
        Files.move(from, to);
        moved.add(new Path[] {from, to});
    }

    private static List<Path> entries(Path folder) throws IOException {
        try (Stream<Path> found = Files.list(folder)) {
            return found.toList();
        }
    }
}
