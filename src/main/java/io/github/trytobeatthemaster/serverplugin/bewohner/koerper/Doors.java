package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Villager;

/**
 * Türen auf unseren Wegen. Vanilla öffnet sie nur auf Wegen, die das Gehirn selbst gewählt hat, auf allen anderen läuft
 * ein Villager dagegen. Wie in Vanilla nur Holz und Kupfer, und hinterher wird wieder zugemacht.
 */
public final class Doors {

    private static final int OPEN_TICKS = 20;
    private static final double REACH = 2.5;
    private static final double DOORWAY = 1.4;

    private final Map<Block, Integer> opened = new LinkedHashMap<>();

    /** Macht auf, wenn der nächste Schritt des Weges in einer geschlossenen Tür liegt. */
    void pass(Villager villager, Location next, int now) {
        if (next == null || !next.isWorldLoaded() || !next.isChunkLoaded() || next.distance(villager.getLocation()) > REACH) {
            return;
        }
        // Steht er schon im Türrahmen, ist der nächste Punkt dahinter
        open(villager.getLocation().getBlock(), now);
        open(next.getBlock(), now);
    }

    private void open(Block block, int now) {
        if (!Tag.MOB_INTERACTABLE_DOORS.isTagged(block.getType()) || !(block.getBlockData() instanceof Door door)) {
            return;
        }
        Block bottom = door.getHalf() == Bisected.Half.TOP ? block.getRelative(0, -1, 0) : block;
        // Wie bei Vanilla macht er auch eine Tür zu, die schon offen stand. Sonst bleibt offen, was das Gehirn vor uns geöffnet hat
        set(bottom, true);
        opened.put(bottom, now + OPEN_TICKS);
    }

    /** Alle paar Ticks: schließt, was niemand mehr braucht. */
    public void tick(int now) {
        for (Iterator<Map.Entry<Block, Integer>> doors = opened.entrySet().iterator(); doors.hasNext(); ) {
            Map.Entry<Block, Integer> entry = doors.next();
            Block block = entry.getKey();
            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
                // Bleibt offen, wie auch bei Vanilla, wenn der Chunk mitten im Gehen entladen wird
                doors.remove();
            } else if (now >= entry.getValue() && block.getWorld()
                .getNearbyEntitiesByType(LivingEntity.class, block.getLocation().add(0.5, 0.5, 0.5), DOORWAY).isEmpty()) {
                set(block, false);
                doors.remove();
            }
        }
    }

    public void closeAll() {
        opened.keySet().stream().filter(block -> block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4))
            .forEach(block -> set(block, false));
        opened.clear();
    }

    private static void set(Block bottom, boolean open) {
        if (bottom.getBlockData() instanceof Door door && door.isOpen() != open && !door.isPowered() && door.getHalf() == Bisected.Half.BOTTOM) {
            door.setOpen(open);
            bottom.setBlockData(door);
            bottom.getWorld().playSound(bottom.getLocation().add(0.5, 1, 0.5),
                open ? Sound.BLOCK_WOODEN_DOOR_OPEN : Sound.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, 0.7f, 1);
        }
    }
}
