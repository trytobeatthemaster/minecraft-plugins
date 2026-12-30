package io.github.trytobeatthemaster.serverplugin.punkte;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Die Punkte jedes Spielers, eine Datei pro Spieler. */
final class CheckpointStore {

    /** icon: Name des Materials, das im Menü für den Punkt steht. */
    record Checkpoint(String name, String icon, UUID world, String worldName, double x, double y, double z,
                      float yaw, float pitch) {
    }

    private final Path folder;

    CheckpointStore(Path folder) {
        this.folder = folder;
    }

    List<Checkpoint> load(UUID player) throws IOException {
        Path file = file(player);
        List<Checkpoint> points = new ArrayList<>();
        if (!Files.exists(file)) {
            return points;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file));
            for (Map<?, ?> entry : yaml.getMapList("punkte")) {
                points.add(new Checkpoint((String) entry.get("name"), (String) entry.get("icon"),
                    UUID.fromString((String) entry.get("world")), (String) entry.get("worldName"),
                    number(entry, "x"), number(entry, "y"), number(entry, "z"),
                    (float) number(entry, "yaw"), (float) number(entry, "pitch")));
            }
        } catch (InvalidConfigurationException | RuntimeException e) {
            throw new IOException("Punkte nicht lesbar: " + file, e);
        }
        return points;
    }

    void save(UUID player, List<Checkpoint> points) throws IOException {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (Checkpoint point : points) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", point.name);
            entry.put("icon", point.icon);
            entry.put("world", point.world.toString());
            entry.put("worldName", point.worldName);
            entry.put("x", point.x);
            entry.put("y", point.y);
            entry.put("z", point.z);
            entry.put("yaw", (double) point.yaw);
            entry.put("pitch", (double) point.pitch);
            entries.add(entry);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("punkte", entries);
        Files.createDirectories(folder);
        Path temp = folder.resolve(player + ".tmp");
        Files.writeString(temp, yaml.saveToString());
        Files.move(temp, file(player), StandardCopyOption.REPLACE_EXISTING);
    }

    static Checkpoint find(List<Checkpoint> points, String name) {
        return points.stream().filter(point -> point.name.equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    /** Erster freier Name der Form "Punkt 1". */
    static String freeName(List<Checkpoint> points) {
        int number = 1;
        while (find(points, "Punkt " + number) != null) {
            number++;
        }
        return "Punkt " + number;
    }

    private static double number(Map<?, ?> entry, String key) {
        return ((Number) entry.get(key)).doubleValue();
    }

    private Path file(UUID player) {
        return folder.resolve(player + ".yml");
    }
}
