package io.github.trytobeatthemaster.serverplugin.roulette;

import io.github.trytobeatthemaster.serverplugin.roulette.Place.Cell;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Alle aufgestellten Tische in einer Datei, mit allem, was nach einem Absturz noch gebraucht wird. */
final class TableStore {

    enum Stage { AUFBAU, OFFEN, ABBAU }

    /**
     * @param before was vorher an den Stellen war, die nicht leer waren, etwa Gras
     * @param owed   Einsätze der laufenden Runde in Talern. Stehen sie nach dem Start noch da, bekommt sie jeder zurück
     */
    record Saved(UUID world, Place place, UUID owner, Stage stage, Map<Cell, String> before, Map<UUID, Long> owed, List<Integer> numbers) {
    }

    private final Path file;

    TableStore(Path file) {
        this.file = file;
    }

    List<Saved> load() throws IOException {
        List<Saved> tables = new ArrayList<>();
        if (!Files.exists(file)) {
            return tables;
        }
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(Files.readString(file));
            for (Map<?, ?> entry : yaml.getMapList("tische")) {
                tables.add(read(entry));
            }
            return tables;
        } catch (InvalidConfigurationException | RuntimeException e) {
            // Daneben legen, sonst überschreibt der nächste Tisch alles
            Files.move(file, file.resolveSibling(file.getFileName() + ".kaputt"), StandardCopyOption.REPLACE_EXISTING);
            throw new IOException("Roulette-Tische nicht lesbar: " + file, e);
        }
    }

    private static Saved read(Map<?, ?> entry) {
        Map<Cell, String> before = new LinkedHashMap<>();
        for (Object line : (List<?>) entry.get("vorher")) {
            String[] parts = ((String) line).split(" ", 4);
            before.put(new Cell(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])), parts[3]);
        }
        Map<UUID, Long> owed = new LinkedHashMap<>();
        ((Map<?, ?>) entry.get("einsaetze")).forEach((id, amount) -> owed.put(UUID.fromString((String) id), ((Number) amount).longValue()));
        List<Integer> numbers = ((List<?>) entry.get("zahlen")).stream().map(number -> ((Number) number).intValue()).toList();
        return new Saved(UUID.fromString((String) entry.get("welt")), new Place(number(entry, "x"), number(entry, "y"), number(entry, "z"),
            number(entry, "richtung")), UUID.fromString((String) entry.get("besitzer")), Stage.valueOf((String) entry.get("stand")), before,
            owed, numbers);
    }

    private static int number(Map<?, ?> entry, String key) {
        return ((Number) entry.get(key)).intValue();
    }

    void save(Collection<Saved> tables) throws IOException {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (Saved table : tables) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("welt", table.world.toString());
            entry.put("x", table.place.x());
            entry.put("y", table.place.y());
            entry.put("z", table.place.z());
            entry.put("richtung", table.place.facing());
            entry.put("besitzer", table.owner.toString());
            entry.put("stand", table.stage.name());
            entry.put("vorher", table.before.entrySet().stream()
                .map(old -> old.getKey().x() + " " + old.getKey().y() + " " + old.getKey().z() + " " + old.getValue()).toList());
            Map<String, Long> owed = new LinkedHashMap<>();
            table.owed.forEach((id, amount) -> owed.put(id.toString(), amount));
            entry.put("einsaetze", owed);
            entry.put("zahlen", table.numbers);
            entries.add(entry);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("tische", entries);
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, yaml.saveToString());
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
