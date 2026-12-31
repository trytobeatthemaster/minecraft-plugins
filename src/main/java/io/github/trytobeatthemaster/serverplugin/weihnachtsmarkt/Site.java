package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Ground;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

/**
 * Der Platz, auf dem der Markt steht. Merkt sich auf der Festplatte, wie es dort vorher aussah,
 * damit der Abbau die Landschaft genau wiederherstellt.
 */
final class Site implements Ground {

    enum Stage { BUILDING, OPEN, DISMANTLING }

    /** Ergebnis der Platzprüfung: Höhe des Pflasters oder der Grund, warum es nicht geht. */
    record Check(int floor, String problem) {
        boolean fits() {
            return problem == null;
        }
    }

    /** So tief wird unter dem Pflaster aufgefüllt, und so hoch darf Gelände abgetragen werden. */
    static final int DEPTH = Builder.DEPTH;
    private static final int MAX_TREE_HEIGHT = 45;
    private static final int MAX_OFFSET_FROM_MARK = 6;
    private static final int WIDTH = 2 * MarketPlan.EXTENT + 1;
    private static final String STATE_FILE = "platz.txt";
    private static final String BEFORE_FILE = "vorher.gz";

    private final Plugin plugin;
    private final World world;
    private final int centerX;
    private final int floor;
    private final int centerZ;
    private Stage stage;

    private Site(Plugin plugin, World world, int centerX, int floor, int centerZ, Stage stage) {
        this.plugin = plugin;
        this.world = world;
        this.centerX = centerX;
        this.floor = floor;
        this.centerZ = centerZ;
        this.stage = stage;
    }

    // ------------------------------------------------------------- Platz prüfen

    static Check check(Location mark) {
        World world = mark.getWorld();
        int x0 = mark.getBlockX();
        int z0 = mark.getBlockZ();
        int reach = MarketPlan.EXTENT;
        for (int x = x0 - reach >> 4; x <= x0 + reach >> 4; x++) {
            for (int z = z0 - reach >> 4; z <= z0 + reach >> 4; z++) {
                if (!world.isChunkLoaded(x, z)) {
                    return new Check(0, "Geh näher heran, der Platz ist noch nicht geladen");
                }
            }
        }
        int[] heights = new int[WIDTH * WIDTH];
        int tallest = world.getMinHeight();
        for (int i = 0; i < heights.length; i++) {
            int x = x0 - reach + i % WIDTH;
            int z = z0 - reach + i / WIDTH;
            int highest = world.getHighestBlockYAt(x, z);
            tallest = Math.max(tallest, highest);
            heights[i] = surface(world, x, z, highest);
        }
        int[] sorted = heights.clone();
        Arrays.sort(sorted);
        // Die mittlere Höhe, damit möglichst wenig Erde bewegt wird
        int floor = sorted[sorted.length / 2];
        if (Math.abs(floor - surface(world, x0, z0, world.getHighestBlockYAt(x0, z0))) > MAX_OFFSET_FROM_MARK
            || sorted[sorted.length - 1] - floor > DEPTH || floor - sorted[0] > DEPTH) {
            return new Check(floor, "Hier ist es zu hügelig");
        }
        if (floor - DEPTH <= world.getMinHeight() || floor + MarketPlan.TOP + 2 >= world.getMaxHeight()
            || tallest - floor > MAX_TREE_HEIGHT) {
            return new Check(floor, "Über oder unter dem Platz ist nicht genug Raum");
        }
        BoundingBox box = new BoundingBox(x0 - reach, floor - DEPTH, z0 - reach,
            x0 + reach + 1, floor + MAX_TREE_HEIGHT, z0 + reach + 1);
        for (int x = x0 - reach >> 4; x <= x0 + reach >> 4; x++) {
            for (int z = z0 - reach >> 4; z <= z0 + reach >> 4; z++) {
                for (BlockState state : world.getChunkAt(x, z).getTileEntities(false)) {
                    if (state.getType() != Material.BEE_NEST && box.contains(state.getLocation().toVector())) {
                        return new Check(floor, "Hier ist schon etwas gebaut (" + state.getX() + " " + state.getY()
                            + " " + state.getZ() + ")");
                    }
                }
            }
        }
        for (Entity entity : world.getNearbyEntities(box, other -> other instanceof Hanging || other instanceof ArmorStand)) {
            return new Check(floor, "Hier steht oder hängt schon Deko (" + entity.getLocation().getBlockX() + " "
                + entity.getLocation().getBlockY() + " " + entity.getLocation().getBlockZ() + ")");
        }
        return new Check(floor, null);
    }

    /** Boden ohne Bäume, Pflanzen und Schneeschicht. */
    private static int surface(World world, int x, int z, int from) {
        int y = from;
        while (y > world.getMinHeight() && !isGround(world.getBlockAt(x, y, z).getType())) {
            y--;
        }
        return y;
    }

    private static boolean isGround(Material type) {
        return (type.isSolid() || type == Material.WATER || type == Material.LAVA)
            && !Tag.LEAVES.isTagged(type) && !Tag.LOGS.isTagged(type);
    }

    // ------------------------------------------------------ Anlegen und Speichern

    /** Hält den Platz fest und ruft danach done auf, mit null falls das Speichern scheitert. */
    static void create(Plugin plugin, Location mark, int floor, java.util.function.Consumer<Site> done) {
        Site site = new Site(plugin, mark.getWorld(), mark.getBlockX(), floor, mark.getBlockZ(), Stage.BUILDING);
        Map<Long, ChunkSnapshot> chunks = new HashMap<>();
        int top = floor + MarketPlan.TOP;
        for (int x = site.centerX - MarketPlan.EXTENT; x <= site.centerX + MarketPlan.EXTENT; x++) {
            for (int z = site.centerZ - MarketPlan.EXTENT; z <= site.centerZ + MarketPlan.EXTENT; z++) {
                top = Math.max(top, site.world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE));
                chunks.computeIfAbsent(chunkKey(x, z), key ->
                    site.world.getChunkAt((int) (key >> 32), (int) (long) key).getChunkSnapshot());
            }
        }
        int highest = top;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean saved = false;
            try {
                site.writeBefore(chunks, highest);
                site.writeState();
                saved = true;
            } catch (IOException e) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Alter Zustand des Platzes nicht speicherbar, deshalb wird nicht gebaut", e);
            }
            boolean success = saved;
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> done.accept(success ? site : null));
            }
        });
    }

    private static long chunkKey(int x, int z) {
        return (long) (x >> 4) << 32 | (z >> 4) & 0xffffffffL;
    }

    private void writeBefore(Map<Long, ChunkSnapshot> chunks, int highest) throws IOException {
        Map<BlockData, Integer> palette = new LinkedHashMap<>();
        int layers = highest - floor + DEPTH + 1;
        int[] cells = new int[layers * WIDTH * WIDTH];
        int i = 0;
        for (int y = floor - DEPTH; y <= highest; y++) {
            for (int x = centerX - MarketPlan.EXTENT; x <= centerX + MarketPlan.EXTENT; x++) {
                for (int z = centerZ - MarketPlan.EXTENT; z <= centerZ + MarketPlan.EXTENT; z++) {
                    BlockData data = chunks.get(chunkKey(x, z)).getBlockData(x & 15, y, z & 15);
                    Integer id = palette.putIfAbsent(data, palette.size());
                    cells[i++] = id == null ? palette.size() - 1 : id;
                }
            }
        }
        Files.createDirectories(folder(plugin));
        try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(folder(plugin).resolve(BEFORE_FILE))))) {
            out.writeInt(layers);
            out.writeInt(palette.size());
            for (BlockData data : palette.keySet()) {
                out.writeUTF(data.getAsString());
            }
            for (int cell : cells) {
                out.writeInt(cell);
            }
        }
    }

    /** Der Zustand vor dem Bau, Schicht für Schicht von unten nach oben. Darf außerhalb des Haupt-Threads laufen. */
    List<BlockData[]> readBefore() throws IOException {
        try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(folder(plugin).resolve(BEFORE_FILE))))) {
            int layers = in.readInt();
            BlockData[] palette = new BlockData[in.readInt()];
            for (int i = 0; i < palette.length; i++) {
                palette[i] = Bukkit.createBlockData(in.readUTF());
            }
            List<BlockData[]> result = new ArrayList<>();
            for (int layer = 0; layer < layers; layer++) {
                BlockData[] cells = new BlockData[WIDTH * WIDTH];
                for (int i = 0; i < cells.length; i++) {
                    cells[i] = palette[in.readInt()];
                }
                result.add(cells);
            }
            return result;
        }
    }

    private void writeState() throws IOException {
        Files.createDirectories(folder(plugin));
        Files.writeString(folder(plugin).resolve(STATE_FILE),
            world.getUID() + " " + centerX + " " + floor + " " + centerZ + " " + stage);
    }

    void setStage(Stage next) {
        stage = next;
        try {
            writeState();
        } catch (IOException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Stand des Weihnachtsmarkts nicht gespeichert", e);
        }
    }

    /** Der Markt vom letzten Mal oder null. */
    static Site load(Plugin plugin) {
        Path file = folder(plugin).resolve(STATE_FILE);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            String[] part = Files.readString(file).trim().split(" ");
            World world = Bukkit.getWorld(UUID.fromString(part[0]));
            if (world == null) {
                throw new IllegalStateException("Welt ist nicht geladen");
            }
            return new Site(plugin, world, Integer.parseInt(part[1]), Integer.parseInt(part[2]),
                Integer.parseInt(part[3]), Stage.valueOf(part[4]));
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Weihnachtsmarkt nicht lesbar", e);
            return null;
        }
    }

    /** Nach dem Abbau. Erst die Welt sichern, sonst brächte ein Absturz den Markt ohne Aufzeichnung zurück. */
    void forget() {
        world.save();
        try {
            Files.deleteIfExists(folder(plugin).resolve(STATE_FILE));
            Files.deleteIfExists(folder(plugin).resolve(BEFORE_FILE));
        } catch (IOException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Aufzeichnung des Weihnachtsmarkts nicht gelöscht", e);
        }
    }

    /** Gibt es noch eine Aufzeichnung, die ein neuer Markt überschreiben würde? */
    static boolean hasRecord(Plugin plugin) {
        return Files.exists(folder(plugin).resolve(STATE_FILE));
    }

    private static Path folder(Plugin plugin) {
        return plugin.getDataFolder().toPath().resolve("weihnachtsmarkt");
    }

    // ------------------------------------------------------------------ Abfragen

    Stage stage() {
        return stage;
    }

    @Override
    public World world() {
        return world;
    }

    @Override
    public int floor() {
        return floor;
    }

    @Override
    public Block block(Pos pos) {
        return world.getBlockAt(centerX + pos.x(), floor + pos.y(), centerZ + pos.z());
    }

    /** Block einer Schicht aus {@link #readBefore}. */
    Block blockBefore(int layer, int index) {
        return world.getBlockAt(centerX - MarketPlan.EXTENT + index / WIDTH, floor - DEPTH + layer,
            centerZ - MarketPlan.EXTENT + index % WIDTH);
    }

    /** Punkt relativ zur Mitte des mittleren Blocks, y = 1 heißt: steht auf dem Pflaster. */
    @Override
    public Location at(double x, double y, double z, float yaw) {
        return new Location(world, centerX + 0.5 + x, floor + y, centerZ + 0.5 + z, yaw, 0);
    }

    boolean covers(Location location) {
        return world.equals(location.getWorld())
            && Math.abs(location.getBlockX() - centerX) <= MarketPlan.EXTENT
            && Math.abs(location.getBlockZ() - centerZ) <= MarketPlan.EXTENT
            && location.getY() >= floor - DEPTH && location.getY() < floor + MarketPlan.TOP + 2;
    }

    double distance(Location location) {
        return world.equals(location.getWorld())
            ? Math.hypot(location.getX() - centerX, location.getZ() - centerZ) : Double.POSITIVE_INFINITY;
    }

    /** Wo ein Villager steht, solange der Boden noch uneben ist (relativ zum Pflaster). */
    @Override
    public double standingHeight(double x, double z) {
        int blockX = (int) Math.round(x);
        int blockZ = (int) Math.round(z);
        for (int y = DEPTH; y >= -DEPTH; y--) {
            if (isGround(block(new Pos(blockX, y, blockZ)).getType())) {
                return y + 1;
            }
        }
        return 1;
    }

    void keepLoaded(boolean loaded) {
        for (int x = centerX - MarketPlan.EXTENT >> 4; x <= centerX + MarketPlan.EXTENT >> 4; x++) {
            for (int z = centerZ - MarketPlan.EXTENT >> 4; z <= centerZ + MarketPlan.EXTENT >> 4; z++) {
                if (loaded) {
                    world.addPluginChunkTicket(x, z, plugin);
                } else {
                    world.removePluginChunkTicket(x, z, plugin);
                }
            }
        }
    }

    boolean isLoaded() {
        for (int x = centerX - MarketPlan.EXTENT >> 4; x <= centerX + MarketPlan.EXTENT >> 4; x++) {
            for (int z = centerZ - MarketPlan.EXTENT >> 4; z <= centerZ + MarketPlan.EXTENT >> 4; z++) {
                if (!world.isChunkLoaded(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }
}
