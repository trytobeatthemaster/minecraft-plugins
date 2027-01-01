package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Wo Pokerräume stehen. Das steht im Chunk des Tisches, kommt also zugleich mit den Blöcken auf die Platte und gilt auch für
 * Häuser, die niemand mit /haus gebaut hat. Wer ein Haus mit {@link House#den} baut, meldet es hier. Nur im Haupt-Thread.
 */
public final class Dens implements Listener {

    /** So weit auseinander liegen zwei mindestens, mehr wären nichts Besonderes. */
    public static final int SPACING = 200;
    private static final String SEPARATOR = ";";

    private final JavaPlugin plugin;
    private final NamespacedKey key;
    /** Nur geladene Chunks, in denen es einen gibt */
    private final Map<Place, List<Den>> loaded = new HashMap<>();

    private record Place(UUID world, int x, int z) {

        static Place of(Chunk chunk) {
            return new Place(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
        }
    }

    public Dens(JavaPlugin plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "pokerraum");
        Bukkit.getWorlds().stream().flatMap(world -> Stream.of(world.getLoadedChunks())).forEach(this::load);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    /** In Koordinaten der Welt. Der Chunk des Tisches muss geladen sein. */
    public void remember(World world, Den den) {
        Pos table = den.table().getFirst();
        forget(world, table::equals);
        Chunk chunk = world.getChunkAt(table.x() >> 4, table.z() >> 4);
        List<Den> dens = new ArrayList<>(loaded.getOrDefault(Place.of(chunk), List.of()));
        dens.add(den);
        write(chunk, dens);
    }

    /** Vergisst alle, deren Tisch auf diesen Stellen steht. Sucht nur in geladenen Chunks. */
    public void forget(World world, Predicate<Pos> spots) {
        for (Map.Entry<Place, List<Den>> entry : List.copyOf(loaded.entrySet())) {
            List<Den> left = entry.getValue().stream().filter(den -> !spots.test(den.table().getFirst())).toList();
            if (entry.getKey().world().equals(world.getUID()) && left.size() < entry.getValue().size()) {
                write(world.getChunkAt(entry.getKey().x(), entry.getKey().z()), left);
            }
        }
    }

    /** Alle in geladenen Chunks, deren Tisch höchstens so weit entfernt ist, der nächste zuerst. */
    public List<Den> near(Location spot, double radius) {
        return loaded.entrySet().stream().filter(entry -> entry.getKey().world().equals(spot.getWorld().getUID()))
            .flatMap(entry -> entry.getValue().stream()).filter(den -> distance(spot, den) <= radius)
            .sorted(Comparator.comparingDouble(den -> distance(spot, den))).toList();
    }

    private static double distance(Location spot, Den den) {
        Pos table = den.table().getFirst();
        return spot.distance(new Location(spot.getWorld(), table.x() + 0.5, table.y(), table.z() + 0.5));
    }

    private void write(Chunk chunk, List<Den> dens) {
        if (dens.isEmpty()) {
            loaded.remove(Place.of(chunk));
            chunk.getPersistentDataContainer().remove(key);
        } else {
            loaded.put(Place.of(chunk), List.copyOf(dens));
            chunk.getPersistentDataContainer().set(key, PersistentDataType.STRING,
                dens.stream().map(Den::write).collect(Collectors.joining(SEPARATOR)));
        }
    }

    private void load(Chunk chunk) {
        String text = chunk.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (text != null) {
            try {
                loaded.put(Place.of(chunk), Stream.of(text.split(SEPARATOR)).map(Den::read).toList());
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Pokerraum im Chunk " + chunk.getX() + " " + chunk.getZ() + " nicht lesbar: " + e.getMessage());
            }
        }
    }

    @EventHandler
    public void onLoad(ChunkLoadEvent event) {
        load(event.getChunk());
    }

    @EventHandler
    public void onUnload(ChunkUnloadEvent event) {
        loaded.remove(Place.of(event.getChunk()));
    }
}
