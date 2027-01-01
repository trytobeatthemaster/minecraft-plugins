package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Notiz im Chunk, welchen Zustand eines Baus er zeigt. Sie kommt zugleich mit den Blöcken auf die Platte, anders als die Datei des
 * Baus. Nur im Haupt-Thread, lädt nie Chunks.
 */
final class Marks {

    private Marks() {
    }

    private static NamespacedKey key(Plugin plugin, Town town, int building) {
        return new NamespacedKey(plugin, "siedlung_" + town.id() + "_" + building);
    }

    /** Alle Chunks des Bauplatzes mit einem Block Rand. */
    static List<int[]> chunks(Parcel parcel) {
        int reach = new Tract(parcel).extent() + 1;
        List<int[]> chunks = new ArrayList<>();
        for (int x = parcel.x() - reach >> 4; x <= parcel.x() + reach >> 4; x++) {
            for (int z = parcel.z() - reach >> 4; z <= parcel.z() + reach >> 4; z++) {
                chunks.add(new int[] {x, z});
            }
        }
        return chunks;
    }

    static boolean isLoaded(World world, Parcel parcel) {
        return chunks(parcel).stream().allMatch(chunk -> world.isChunkLoaded(chunk[0], chunk[1])
            && world.getChunkAt(chunk[0], chunk[1]).isEntitiesLoaded());
    }

    static Map<Long, Integer> read(Plugin plugin, World world, Town town, int building, Parcel parcel) {
        NamespacedKey key = key(plugin, town, building);
        Map<Long, Integer> marks = new HashMap<>();
        for (int[] at : chunks(parcel)) {
            Chunk chunk = world.getChunkAt(at[0], at[1]);
            marks.put(Backup.chunkKey(at[0] << 4, at[1] << 4),
                chunk.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0));
        }
        return marks;
    }

    static void write(Plugin plugin, World world, Town town, int building, Parcel parcel, int mark) {
        NamespacedKey key = key(plugin, town, building);
        chunks(parcel).forEach(at -> world.getChunkAt(at[0], at[1]).getPersistentDataContainer().set(key, PersistentDataType.INTEGER, mark));
    }
}
