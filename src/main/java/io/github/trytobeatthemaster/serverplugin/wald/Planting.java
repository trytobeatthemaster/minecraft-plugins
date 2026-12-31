package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Block;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Part;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.RegionAccessor;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.generator.LimitedRegion;

/**
 * Setzt Baumpläne beim Bau der Welt. Für Chunks, die gerade entstehen, darf es in den Threads der Weltgenerierung laufen.
 * Ein Baum, der über mehrere Chunks reicht, entsteht stückweise: Jeder Chunk setzt mit demselben Plan seinen Teil, das
 * Ergebnis hängt nicht von der Reihenfolge ab. Was schon steht, bleibt, nur Boden weicht Wurzeln, Erdreich und Hohlräumen.
 */
public final class Planting {

    /** So weit reicht der Fuß des Stamms nach unten, wenn der Boden abfällt. */
    private static final int DEEPEST = 8;

    private static final Map<String, BlockData> DATA = new ConcurrentHashMap<>();

    private Planting() {
    }

    /** Der Teil des Baums, der in diesem Chunk liegt. x, y und z sind die Stelle des Setzlings in der Welt. */
    public static void plant(LimitedRegion region, TreePlan plan, int x, int y, int z, int chunkX, int chunkZ) {
        plant(region, plan, x, y, z, block -> x + block.x() >> 4 == chunkX && z + block.z() >> 4 == chunkZ);
    }

    /** Ein ganzer Baum in der fertigen Welt, im Haupt-Thread. */
    public static void plant(World world, TreePlan plan, int x, int y, int z) {
        plant(world, plan, x, y, z, block -> true);
    }

    private static void plant(RegionAccessor region, TreePlan plan, int x, int y, int z, Predicate<Block> here) {
        int lowest = region instanceof LimitedRegion limited ? limited.getWorld().getMinHeight() : ((World) region).getMinHeight();
        Set<Pos> hollow = plan.blocks().stream().filter(block -> block.part() == Part.HOLLOW).map(Block::pos).collect(Collectors.toSet());
        for (Block block : plan.blocks()) {
            int blockY = y + block.y();
            if (!here.test(block) || blockY <= lowest) {
                continue;
            }
            if (mayReplace(region, block, x + block.x(), blockY, z + block.z())) {
                set(region, x + block.x(), blockY, z + block.z(), data(block.block()));
                if (block.y() == 0 && block.part().isWood() && !hollow.contains(block.pos().plus(0, -1, 0))) {
                    foot(region, x + block.x(), blockY, z + block.z(), foot(block));
                }
            }
        }
    }

    private static boolean mayReplace(RegionAccessor region, Block block, int x, int y, int z) {
        Material here = region.getType(x, y, z);
        boolean soft = Surroundings.isSoft(region, x, y, z);
        return switch (block.part()) {
            case TRUNK, BARK, ROOT -> soft || Area.isWater(here) || Area.isRock(here) && (block.y() < 0 || block.y() > TreePlan.FOOT);
            case SOIL, HOLLOW -> soft || Area.isWater(here) || Area.isRock(here);
            case LEAVES -> soft && !Tag.LEAVES.isTagged(here);
            // Kein Schnee und kein Moos über einem Blatt, das hier fehlt
            case ORNAMENT -> here.isAir() && (block.block().startsWith("vine") || !region.getType(x, y + support(block), z).isAir());
        };
    }

    private static int support(Block block) {
        return block.block().startsWith("snow") || block.block().startsWith("moss") ? -1 : 1;
    }

    /** Füllt Luft und Wasser unter dem Stamm, damit er am Hang nicht schwebt. */
    private static void foot(RegionAccessor region, int x, int y, int z, String block) {
        for (int down = 1; down <= DEEPEST; down++) {
            if (!Surroundings.isSoft(region, x, y - down, z) && !Area.isWater(region.getType(x, y - down, z))) {
                return;
            }
            set(region, x, y - down, z, data(block));
        }
    }

    /** Woraus der Baum unter seiner untersten Lage weitergeht. */
    static String foot(Block block) {
        return block.part() == Part.TRUNK ? block.name().replace("_log", "_wood") : block.block();
    }

    static BlockData data(String block) {
        return DATA.computeIfAbsent(block, Bukkit::createBlockData);
    }

    /** Ohne Physik, sonst fällt etwas ab, bevor sein Halt steht. Hohe Pflanzen verschwinden als Ganzes. */
    static void set(RegionAccessor region, int x, int y, int z, BlockData data) {
        BlockData old = region.getBlockData(x, y, z);
        if (old instanceof Bisected plant && Tag.REPLACEABLE_BY_TREES.isTagged(old.getMaterial())) {
            int other = plant.getHalf() == Bisected.Half.BOTTOM ? y + 1 : y - 1;
            if (region.getType(x, other, z) == old.getMaterial()) {
                put(region, x, other, z, data("air"));
            }
        }
        if (old.getMaterial() == Material.WATER && data instanceof Waterlogged wet) {
            data = wet.clone();
            ((Waterlogged) data).setWaterlogged(true);
        }
        put(region, x, y, z, data);
    }

    private static void put(RegionAccessor region, int x, int y, int z, BlockData data) {
        if (region instanceof World world) {
            world.getBlockAt(x, y, z).setBlockData(data, false);
        } else {
            region.setBlockData(x, y, z, data);
        }
    }
}
