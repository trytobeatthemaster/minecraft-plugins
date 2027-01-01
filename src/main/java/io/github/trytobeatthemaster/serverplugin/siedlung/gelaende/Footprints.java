package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.bautrupp.CrewWorkEvent;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Merkt sich im Umkreis der Orte, was Spieler setzen und abbauen, und sagt daraus, wo der Ort nichts zu suchen hat. Die Wahrheit steht
 * beim Chunk, wie bei {@code wald/PlacedLogs}. Der Ort hat eine Abschrift, damit er auch Chunks kennt, die gerade nicht geladen sind.
 */
final class Footprints implements Listener {

    interface Watch {

        /** Orte, zu denen diese Stelle gehört. */
        Collection<Territory> at(World world, int x, int z);

        /** Ein Spieler hat etwas verändert. */
        void touched(Territory territory);

        void loaded(Territory territory, Chunk chunk);
    }

    private record Place(World world, long chunk) {
    }

    private final NamespacedKey key;
    private final Soil soil;
    private final Watch watch;
    /** Noch nicht beim Chunk vermerkt */
    private final Map<Place, Prints> unsaved = new HashMap<>();
    /** Spalten mit etwas Gesetztem, bis sich dort etwas ändert */
    private final Map<Prints, BitSet> columns = new WeakHashMap<>();
    /** Gehört das zu einer Baustelle des Orts? Wer dort hilft, wohnt noch nicht da */
    private Predicate<Block> help = block -> false;

    Footprints(Plugin plugin, Soil soil, Watch watch) {
        key = new NamespacedKey(plugin, "spuren");
        this.soil = soil;
        this.watch = watch;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    void setHelp(Predicate<Block> help) {
        this.help = help;
    }

    // -------------------------------------------------------------- Was geschieht

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onPlace(BlockPlaceEvent event) {
        if (event instanceof BlockMultiPlaceEvent both) {
            // Betten und Türen
            both.getReplacedBlockStates().stream().map(BlockState::getBlock).forEach(this::placed);
        } else {
            placed(event.getBlockPlaced());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        removed(List.of(event.getBlock()), true);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        placed(event.getBlock());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onFill(PlayerBucketFillEvent event) {
        removed(List.of(event.getBlock()), false);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBurn(BlockBurnEvent event) {
        removed(List.of(event.getBlock()), false);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onExplode(BlockExplodeEvent event) {
        removed(event.blockList(), false);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onExplode(EntityExplodeEvent event) {
        removed(event.blockList(), false);
    }

    /** Was ein Bautrupp für Spieler hinstellt, ist von Anfang an ein Zuhause, auch ohne Bett und Tür. */
    @EventHandler
    public void onCrew(CrewWorkEvent event) {
        Block block = event.block();
        if (watch.at(block.getWorld(), block.getX(), block.getZ()).isEmpty()) {
            return;
        }
        Prints prints = change(block, prints(block));
        if (event.isRestored()) {
            prints.clear(block.getX(), block.getZ());
        } else {
            prints.place(block.getX(), block.getY(), block.getZ(), true);
        }
    }

    private void placed(Block block) {
        if (watch.at(block.getWorld(), block.getX(), block.getZ()).isEmpty() || help.test(block)) {
            return;
        }
        change(block, prints(block)).place(block.getX(), block.getY(), block.getZ(), isFurniture(block));
    }

    /** @param byHand nur dann zählt ein Loch im Boden, einen Krater gräbt niemand */
    private void removed(Collection<Block> blocks, boolean byHand) {
        for (Block block : blocks) {
            if (!watch.at(block.getWorld(), block.getX(), block.getZ()).isEmpty()) {
                change(block, prints(block)).remove(block.getX(), block.getY(), block.getZ(),
                    byHand && soil.of(block.getType()).soil() && !help.test(block));
            }
        }
    }

    private static boolean isFurniture(Block block) {
        Material material = block.getType();
        return Tag.BEDS.isTagged(material) || Tag.DOORS.isTagged(material) || block.getState(false) instanceof Container;
    }

    private Prints change(Block block, Prints prints) {
        unsaved.put(new Place(block.getWorld(), Field.key(block.getX() >> 4, block.getZ() >> 4)), prints);
        columns.remove(prints);
        watch.at(block.getWorld(), block.getX(), block.getZ()).forEach(watch::touched);
        return prints;
    }

    // --------------------------------------------------------------------- Chunks

    /** Orte können sich überschneiden, dann teilen sie sich dieselben Spuren. */
    private Prints prints(Block block) {
        long chunk = Field.key(block.getX() >> 4, block.getZ() >> 4);
        Collection<Territory> here = watch.at(block.getWorld(), block.getX(), block.getZ());
        for (Territory territory : here) {
            Prints known = territory.prints.get(chunk);
            if (known != null) {
                return known;
            }
        }
        Prints fresh = Prints.none();
        here.forEach(territory -> territory.prints.put(chunk, fresh));
        return fresh;
    }

    @EventHandler
    public void onLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        watch.at(chunk.getWorld(), chunk.getX() << 4, chunk.getZ() << 4).forEach(territory -> take(territory, chunk));
    }

    /** Übernimmt, was beim Chunk steht. */
    void take(Territory territory, Chunk chunk) {
        long at = Field.key(chunk.getX(), chunk.getZ());
        if (!unsaved.containsKey(new Place(chunk.getWorld(), at))) {
            byte[] bytes = chunk.getPersistentDataContainer().get(key, PersistentDataType.BYTE_ARRAY);
            Prints known = territory.prints.get(at);
            try {
                Prints prints = bytes == null ? null : Prints.read(bytes);
                if (prints == null && known != null) {
                    // Der Server stand still, bevor der Chunk gespeichert war. Dann gilt die Abschrift
                    unsaved.put(new Place(chunk.getWorld(), at), known);
                } else if (prints != null && (known == null || !known.same(prints))) {
                    watch.at(chunk.getWorld(), chunk.getX() << 4, chunk.getZ() << 4).forEach(other -> other.prints.put(at, prints));
                    watch.touched(territory);
                }
            } catch (IllegalArgumentException e) {
                if (known != null) {
                    unsaved.put(new Place(chunk.getWorld(), at), known);
                }
            }
        }
        watch.loaded(territory, chunk);
    }

    @EventHandler
    public void onUnload(ChunkUnloadEvent event) {
        Place place = new Place(event.getWorld(), Field.key(event.getChunk().getX(), event.getChunk().getZ()));
        Prints prints = unsaved.remove(place);
        if (prints != null) {
            write(event.getChunk(), prints);
        }
    }

    /** Schreibt alles Neue zu seinem Chunk. */
    void flush() {
        unsaved.forEach((place, prints) -> {
            int x = (int) (place.chunk >> 32);
            int z = (int) place.chunk;
            if (place.world.isChunkLoaded(x, z)) {
                write(place.world.getChunkAt(x, z), prints);
            }
        });
        unsaved.clear();
    }

    private void write(Chunk chunk, Prints prints) {
        // Sand fällt, Kolben schieben: Wo nichts mehr steht, hat auch niemand mehr etwas
        prints.keep((x, y, z) -> y >= chunk.getWorld().getMinHeight() && y < chunk.getWorld().getMaxHeight()
            && !chunk.getBlock(x, y, z).getType().isAir());
        columns.remove(prints);
        PersistentDataContainer data = chunk.getPersistentDataContainer();
        if (prints.isEmpty()) {
            data.remove(key);
        } else {
            data.set(key, PersistentDataType.BYTE_ARRAY, prints.write());
        }
    }

    // -------------------------------------------------------------------- Auskunft

    /** Hat hier jemand etwas hingestellt? Weiß es sofort, die Karte erst nach ein paar Sekunden. */
    boolean any(Territory territory, Area area) {
        for (int z = area.minZ(); z <= area.maxZ(); z++) {
            for (int x = area.minX(); x <= area.maxX(); x++) {
                Prints prints = territory.prints.get(Field.key(x >> 4, z >> 4));
                if (prints != null && columns.computeIfAbsent(prints, Prints::placedColumns).get(Prints.column(x, z))) {
                    return true;
                }
            }
        }
        return false;
    }
}
