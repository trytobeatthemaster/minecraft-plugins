package io.github.trytobeatthemaster.serverplugin.schneeball;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;

/**
 * Baut die Schneeinsel für eine Runde in freie Luft über den Spielern und danach restlos wieder ab.
 * Gebaut wird nur, wo vorher ausschließlich Luft war. Was gebaut wurde, steht in einer Datei,
 * damit die Insel auch nach einem Absturz beim nächsten Start verschwindet.
 */
final class Arena {

    private static final int BLOCKS_PER_TICK = 160;
    private static final int GAP_TO_GROUND = 6;
    private static final int MIN_HEIGHT_ABOVE_PLAYER = 32;
    /** So lange nach dem Abbau könnte ein ungespeicherter Chunk die Insel noch zurückbringen. */
    private static final Duration KEEP_RECORDS = Duration.ofMinutes(15);

    private final Plugin plugin;
    private final Path folder;
    private final ArenaPlan plan = new ArenaPlan();
    private final List<Map.Entry<ArenaPlan.Pos, String>> order = plan.buildOrder();
    private final Map<String, BlockData> blockData = new HashMap<>();
    private final Deque<Map.Entry<ArenaPlan.Pos, String>> open = new ArrayDeque<>();

    private World world;
    private int centerX;
    private int centerZ;
    private int floor;

    Arena(Plugin plugin) {
        this.plugin = plugin;
        this.folder = plugin.getDataFolder().toPath().resolve("schneeball-arena");
        for (var entry : order) {
            blockData.computeIfAbsent(entry.getValue(), Bukkit::createBlockData);
        }
    }

    // ---------------------------------------------------------- Auf- und Abbau

    /** Sucht Platz über dem Ort und beginnt den Bau. Liefert false, wenn dort keiner ist. */
    boolean raise(Location below) {
        World target = below.getWorld();
        int x0 = below.getBlockX();
        int z0 = below.getBlockZ();
        int highest = target.getMinHeight();
        for (int x = x0 - ArenaPlan.EXTENT; x <= x0 + ArenaPlan.EXTENT; x++) {
            for (int z = z0 - ArenaPlan.EXTENT; z <= z0 + ArenaPlan.EXTENT; z++) {
                highest = Math.max(highest, target.getHighestBlockYAt(x, z));
            }
        }
        int height = Math.max(highest + GAP_TO_GROUND - ArenaPlan.BOTTOM, below.getBlockY() + MIN_HEIGHT_ABOVE_PLAYER);
        if (height + ArenaPlan.TOP + 1 >= target.getMaxHeight()) {
            return false;
        }
        world = target;
        centerX = x0;
        centerZ = z0;
        floor = height;
        if (!writeRecord()) {
            world = null;
            return false;
        }
        open.addAll(order);
        return true;
    }

    /** Setzt die nächsten Blöcke. */
    void buildStep() {
        build(BLOCKS_PER_TICK);
    }

    void finishBuilding() {
        build(open.size());
    }

    private void build(int amount) {
        for (int i = 0; i < amount && !open.isEmpty(); i++) {
            var entry = open.poll();
            Block block = block(entry.getKey());
            if (block.isEmpty()) {
                block.setBlockData(blockData.get(entry.getValue()), false);
                if (i % 16 == 0) {
                    world.spawnParticle(Particle.SNOWFLAKE, block.getLocation().add(0.5, 0.5, 0.5), 4, 0.5, 0.5, 0.5, 0.02);
                }
            }
        }
    }

    void remove() {
        if (world == null) {
            return;
        }
        open.clear();
        for (var entry : order) {
            clear(block(entry.getKey()), blockData.get(entry.getValue()).getMaterial());
        }
        world.spawnParticle(Particle.CLOUD, center(), 200, 10, 2, 10, 0.05);
        world = null;
    }

    /** Nur wegnehmen, was wirklich zur Insel gehört. */
    private static void clear(Block block, Material planned) {
        if (block.getType() == planned) {
            block.setType(Material.AIR, false);
        }
    }

    // --------------------------------------------------- Aufräumen nach Absturz

    private boolean writeRecord() {
        StringBuilder text = new StringBuilder(world.getUID() + " " + centerX + " " + floor + " " + centerZ + "\n");
        for (var entry : order) {
            ArenaPlan.Pos pos = entry.getKey();
            text.append(pos.x()).append(' ').append(pos.y()).append(' ').append(pos.z()).append(' ')
                .append(blockData.get(entry.getValue()).getMaterial().name()).append('\n');
        }
        try {
            Files.createDirectories(folder);
            try (Stream<Path> files = Files.list(folder)) {
                for (Path old : files.toList()) {
                    if (Files.getLastModifiedTime(old).toInstant().isBefore(Instant.now().minus(KEEP_RECORDS))) {
                        Files.delete(old);
                    }
                }
            }
            Files.writeString(folder.resolve(UUID.randomUUID() + ".txt"), text);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Bauplan der Arena nicht speicherbar, deshalb wird nicht gebaut", e);
            return false;
        }
    }

    /** Beim Start: Reste früherer Inseln entfernen. */
    void removeLeftovers() {
        if (!Files.isDirectory(folder)) {
            return;
        }
        List<Path> records = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            records.addAll(files.toList());
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Arena-Reste nicht prüfbar", e);
        }
        for (Path record : records) {
            try {
                removeLeftover(Files.readAllLines(record));
                Files.delete(record);
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Arena-Rest nicht entfernt: " + record, e);
            }
        }
    }

    private static void removeLeftover(List<String> lines) {
        String[] head = lines.getFirst().split(" ");
        World world = Bukkit.getWorld(UUID.fromString(head[0]));
        if (world == null) {
            throw new IllegalStateException("Welt ist nicht geladen");
        }
        for (String line : lines.subList(1, lines.size())) {
            String[] part = line.split(" ");
            clear(world.getBlockAt(Integer.parseInt(head[1]) + Integer.parseInt(part[0]),
                Integer.parseInt(head[2]) + Integer.parseInt(part[1]),
                Integer.parseInt(head[3]) + Integer.parseInt(part[2])), Material.valueOf(part[3]));
        }
    }

    // ---------------------------------------------------------------- Abfragen

    World world() {
        return world;
    }

    boolean covers(Location location) {
        return world != null && world.equals(location.getWorld())
            && Math.abs(location.getX() - centerX) <= ArenaPlan.EXTENT + 1
            && Math.abs(location.getZ() - centerZ) <= ArenaPlan.EXTENT + 1
            && location.getY() >= floor + ArenaPlan.BOTTOM - 1 && location.getY() <= floor + ArenaPlan.TOP + 4;
    }

    double horizontalDistance(Location location) {
        return world != null && world.equals(location.getWorld())
            ? Math.hypot(location.getX() - centerX - 0.5, location.getZ() - centerZ - 0.5)
            : Double.POSITIVE_INFINITY;
    }

    boolean isBelow(Location location) {
        return location.getY() < floor + ArenaPlan.BOTTOM - 4;
    }

    /** Höhe, auf der man auf dem Schnee steht. */
    double groundY() {
        return floor + 1;
    }

    Location center() {
        return new Location(world, centerX + 0.5, floor + 1, centerZ + 0.5);
    }

    /** Punkt unter der Insel für alle, die zu weit weg sind, um hinzufliegen. */
    Location launchPad() {
        return center().subtract(0, 1 - ArenaPlan.BOTTOM + GAP_TO_GROUND - 2, 0);
    }

    Location spawn(int index, int count) {
        return standing(plan.spawn(index, count));
    }

    Location randomSpot() {
        return standing(plan.randomSpot());
    }

    private Location standing(ArenaPlan.Pos pos) {
        Location spot = new Location(world, centerX + pos.x() + 0.5, floor + 1, centerZ + pos.z() + 0.5);
        spot.setDirection(center().toVector().subtract(spot.toVector()));
        return spot;
    }

    private Block block(ArenaPlan.Pos pos) {
        return world.getBlockAt(centerX + pos.x(), floor + pos.y(), centerZ + pos.z());
    }
}
