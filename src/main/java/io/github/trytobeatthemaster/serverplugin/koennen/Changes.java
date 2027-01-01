package io.github.trytobeatthemaster.serverplugin.koennen;

import static io.github.trytobeatthemaster.serverplugin.koennen.Field.*;

import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.BitSet;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class Changes implements Listener {
    private final SkillsModule module;
    private final PlacedLogs logs;
    private final Set<BlockBreakEvent> built = Collections.newSetFromMap(new WeakHashMap<>());
    boolean automatic;

    Changes(SkillsModule module, PlacedLogs logs) {
        this.module = module;
        this.logs = logs;
    }

    private static boolean stone(Material type) {
        return type.name().endsWith("_ORE") || switch (type) {
            case STONE, DEEPSLATE, ANDESITE, GRANITE, DIORITE, TUFF, CALCITE, BASALT, BLACKSTONE,
                NETHERRACK, END_STONE, DRIPSTONE_BLOCK, ANCIENT_DEBRIS, AMETHYST_BLOCK, OBSIDIAN -> true;
            default -> false;
        };
    }

    /** Je Höhenabschnitt höchstens ein halbes KiB, auch bei einer ganzen Burg aus Stein. */
    private boolean mark(Block block, boolean set) {
        var data = block.getChunk().getPersistentDataContainer();
        var key = new NamespacedKey(module.plugin, "gesetzt_" + (block.getY() >> 4));
        byte[] bytes = data.get(key, PersistentDataType.BYTE_ARRAY);
        if (bytes == null && !set) {
            return false;
        }
        BitSet bits = bytes == null ? new BitSet() : BitSet.valueOf(bytes);
        int at = (block.getY() & 15) << 8 | (block.getX() & 15) << 4 | block.getZ() & 15;
        boolean before = bits.get(at);
        if (before != set) {
            bits.set(at, set);
            if (bits.isEmpty()) {
                data.remove(key);
            } else {
                data.set(key, PersistentDataType.BYTE_ARRAY, bits.toByteArray());
            }
        }
        return before;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) {
        Block block = event.getBlock();
        if (!event.canBuild() || Mode.of(block.getWorld()) != Mode.SURVIVAL || Maps.isResting(block.getWorld())) {
            return;
        }
        Material type = block.getType();
        if (stone(type)) {
            mark(block, true);
        }
        Session session = module.playing(event.getPlayer());
        if (session != null && !automatic) {
            Field field = Sowing.seed(type) != null ? FELD : Tag.SAPLINGS.isTagged(type) ? HOLZ : BAUEN;
            session.practice.place(Activity.spot(block.getLocation()), field, type.name());
        }
    }

    /** Vor PlacedLogs, das beim MONITOR die Markierung entfernt. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void before(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (Tag.LOGS.isTagged(block.getType()) && !Maps.isResting(block.getWorld()) && logs.contains(block)) {
            built.add(event);
        }
    }

    boolean built(BlockBreakEvent event) {
        return built.contains(event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (Mode.of(block.getWorld()) != Mode.SURVIVAL || Maps.isResting(block.getWorld())) {
            return;
        }
        Material type = block.getType();
        Field field = stone(type) ? BERGBAU : Tag.LOGS.isTagged(type) ? HOLZ
            : Sowing.seed(type) != null && Sowing.ripe(block.getBlockData()) ? FELD : null;
        boolean placed = field == BERGBAU ? mark(block, false) : built(event);
        Session session = module.playing(event.getPlayer());
        if (session != null && !automatic) {
            session.practice.breakAt(Activity.spot(block.getLocation()), field, type.name(), placed);
        }
    }

    boolean allowed(Player player, Block block) {
        int x = block.getX();
        int z = block.getZ();
        var world = block.getWorld();
        return player.getGameMode() == GameMode.SURVIVAL && player.getWorld().equals(world)
            && block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
            && world.isChunkLoaded(x >> 4, z >> 4) && world.getWorldBorder().isInside(block.getLocation())
            && module.regions.isOpen(block.getLocation()) && module.regions.objection(player, world, x, z, x, z) == null;
    }

    /** Spielerabbau löst das gewöhnliche Ereignis aus und nutzt die Axt dabei ab. */
    boolean chop(Player player, Block block, Material log) {
        if (automatic || !allowed(player, block) || block.getType() != log || logs.contains(block)) {
            return false;
        }
        automatic = true;
        try {
            return player.breakBlock(block);
        } finally {
            automatic = false;
        }
    }

    /** Wie beim Setzen von Hand sieht der Listener schon den neuen Block. Bei Widerspruch bleibt alles beim Alten. */
    boolean place(Player player, Block block, Block against, BlockData data, ItemStack item, EquipmentSlot hand, BooleanSupplier pay) {
        if (automatic || !allowed(player, block) || !block.isEmpty() || !block.canPlace(data) || !data.isSupported(block)
            || !allowed(player, against)) {
            return false;
        }
        BlockState before = block.getState();
        boolean accepted = false;
        automatic = true;
        try {
            block.setBlockData(data, false);
            BlockPlaceEvent event = new BlockPlaceEvent(block, before, against, item.clone(), player, true, hand);
            accepted = event.callEvent() && event.canBuild() && block.getType() == data.getMaterial() && pay.getAsBoolean();
            return accepted;
        } finally {
            automatic = false;
            if (!accepted) {
                before.update(true, false);
            }
        }
    }
}
