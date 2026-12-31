package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

/**
 * Wie ein Bauplatz vorher aussah, Schicht für Schicht, für Plätze jeder Größe. Lesen, Schreiben und Aufnehmen gehören
 * in einen eigenen Thread, {@link #restore} in den Haupt-Thread. Koordinaten sind relativ zur Mitte, y zum Boden.
 */
public final class Backup {

    private final int extent;
    private final int bottom;
    private final int layers;
    private final List<BlockData> palette;
    private final char[] cells;
    private int restored;

    private Backup(int extent, int bottom, int layers, List<BlockData> palette, char[] cells) {
        this.extent = extent;
        this.bottom = bottom;
        this.layers = layers;
        this.palette = palette;
        this.cells = cells;
    }

    public static long chunkKey(int blockX, int blockZ) {
        return (long) (blockX >> 4) << 32 | (blockZ >> 4) & 0xffffffffL;
    }

    /** chunks nach {@link #chunkKey}, sie müssen den ganzen Platz abdecken. */
    public static Backup capture(Map<Long, ChunkSnapshot> chunks, int centerX, int floor, int centerZ, int extent,
                                 int bottom, int top) {
        int width = 2 * extent + 1;
        int layers = top - bottom + 1;
        char[] cells = new char[layers * width * width];
        List<BlockData> palette = new ArrayList<>();
        Map<BlockData, Character> index = new HashMap<>();
        for (int z = 0; z < width; z++) {
            for (int x = 0; x < width; x++) {
                int worldX = centerX - extent + x;
                int worldZ = centerZ - extent + z;
                ChunkSnapshot chunk = chunks.get(chunkKey(worldX, worldZ));
                for (int layer = 0; layer < layers; layer++) {
                    BlockData data = chunk.getBlockData(worldX & 15, floor + bottom + layer, worldZ & 15);
                    cells[(layer * width + z) * width + x] = index.computeIfAbsent(data, key -> {
                        palette.add(key);
                        return (char) (palette.size() - 1);
                    });
                }
            }
        }
        return new Backup(extent, bottom, layers, palette, cells);
    }

    public void write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        try (var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(file))))) {
            out.writeInt(extent);
            out.writeInt(bottom);
            out.writeInt(layers);
            out.writeInt(palette.size());
            for (BlockData data : palette) {
                out.writeUTF(data.getAsString());
            }
            for (char cell : cells) {
                out.writeChar(cell);
            }
        }
    }

    public static Backup read(Path file) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            int extent = in.readInt();
            int bottom = in.readInt();
            int layers = in.readInt();
            List<BlockData> palette = new ArrayList<>();
            for (int left = in.readInt(); left > 0; left--) {
                palette.add(Bukkit.createBlockData(in.readUTF()));
            }
            char[] cells = new char[layers * (2 * extent + 1) * (2 * extent + 1)];
            for (int i = 0; i < cells.length; i++) {
                cells[i] = in.readChar();
            }
            return new Backup(extent, bottom, layers, palette, cells);
        }
    }

    public int bottom() {
        return bottom;
    }

    public int top() {
        return bottom + layers - 1;
    }

    /** Block vor dem Bau, null außerhalb der Aufnahme. */
    public BlockData at(int x, int y, int z) {
        int width = 2 * extent + 1;
        int layer = y - bottom;
        return layer < 0 || layer >= layers || Math.abs(x) > extent || Math.abs(z) > extent ? null
            : palette.get(cells[(layer * width + z + extent) * width + x + extent]);
    }

    /**
     * Stellt von oben nach unten wieder her, höchstens so lange. Liefert true, wenn alles wie vorher ist.
     * Neben den bebauten Spalten kommt nur zerfallenes Laub zurück, dort könnte inzwischen jemand gebaut haben.
     */
    public boolean restore(Ground site, BuildPlan plan, long nanos) {
        int width = 2 * extent + 1;
        int layer = width * width;
        long start = System.nanoTime();
        for (; restored < cells.length; restored++) {
            if (restored % 64 == 0 && System.nanoTime() - start > nanos) {
                return false;
            }
            int fromTop = layers - 1 - restored / layer;
            int cell = restored % layer;
            int x = cell % width - extent;
            int z = cell / width - extent;
            BlockData before = palette.get(cells[fromTop * layer + cell]);
            boolean built = plan.usesColumn(x, z);
            if (!built && !Tag.LEAVES.isTagged(before.getMaterial())) {
                continue;
            }
            Pos pos = new Pos(x, bottom + fromTop, z);
            Block block = site.block(pos);
            if ((built ? !block.getBlockData().equals(before) : block.getType().isAir()) && !site.spares(pos, before)) {
                block.setBlockData(before, false);
                if (before.getMaterial().isSolid()) {
                    Builder.liftPlayers(site, block);
                }
            }
        }
        return true;
    }
}
