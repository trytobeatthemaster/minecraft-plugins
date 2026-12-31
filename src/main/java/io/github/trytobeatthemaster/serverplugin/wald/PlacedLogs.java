package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Welche Stämme Spieler gesetzt haben. Ein Blockhaus am Waldrand besteht aus demselben Holz wie die Bäume daneben, ohne
 * dieses Gedächtnis ließe sich beides nicht sicher trennen. Es liegt beim Chunk und bleibt so lange wie die Welt.
 */
public final class PlacedLogs implements Listener {

    /** Tiefer als jede Welt. */
    private static final int LOWEST = -2048;

    private final NamespacedKey key;

    /** Für eine Suche: liest jeden Chunk nur einmal. */
    final class Memory {

        private final World world;
        private final Map<Long, Set<Integer>> chunks = new HashMap<>();

        private Memory(World world) {
            this.world = world;
        }

        /** Hat diesen Stamm jemand gesetzt? Der Chunk muss geladen sein. */
        boolean contains(Pos pos) {
            return chunks.computeIfAbsent(Chunk.getChunkKey(pos.x() >> 4, pos.z() >> 4), any ->
                Arrays.stream(read(world.getChunkAt(pos.x() >> 4, pos.z() >> 4))).boxed().collect(Collectors.toSet()))
                .contains(pack(pos.x(), pos.y(), pos.z()));
        }
    }

    public PlacedLogs(JavaPlugin plugin) {
        key = new NamespacedKey(plugin, "gesetzte_staemme");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    Memory in(World world) {
        return new Memory(world);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        if (!Tag.LOGS.isTagged(block.getType()) || Mode.of(block.getWorld()) == null) {
            return;
        }
        int[] old = read(block.getChunk());
        int now = pack(block.getX(), block.getY(), block.getZ());
        if (Arrays.stream(old).noneMatch(there -> there == now)) {
            int[] more = Arrays.copyOf(old, old.length + 1);
            more[old.length] = now;
            write(block.getChunk(), more);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!Tag.LOGS.isTagged(block.getType()) || Mode.of(block.getWorld()) == null) {
            return;
        }
        int[] old = read(block.getChunk());
        int gone = pack(block.getX(), block.getY(), block.getZ());
        int[] left = Arrays.stream(old).filter(there -> there != gone).toArray();
        if (left.length < old.length) {
            write(block.getChunk(), left);
        }
    }

    private int[] read(Chunk chunk) {
        return chunk.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER_ARRAY, new int[0]);
    }

    private void write(Chunk chunk, int[] places) {
        PersistentDataContainer data = chunk.getPersistentDataContainer();
        if (places.length == 0) {
            data.remove(key);
        } else {
            data.set(key, PersistentDataType.INTEGER_ARRAY, places);
        }
    }

    static int pack(int x, int y, int z) {
        return y - LOWEST << 8 | (x & 15) << 4 | z & 15;
    }
}
