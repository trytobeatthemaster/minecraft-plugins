package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Building.Column;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.RegionAccessor;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.FaceAttachable;
import org.bukkit.block.sign.Side;
import org.bukkit.generator.LimitedRegion;

/**
 * Gemeinsamer Zugriff auf eine fertige Welt (Befehl) und auf einen Chunk, der gerade entsteht.
 * Der zweite Fall läuft nicht im Haupt-Thread, deshalb nur über {@link RegionAccessor}.
 */
public final class Area {

    static final int NO_GROUND = Integer.MIN_VALUE;

    private static final Map<String, BlockData> BLOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    private final RegionAccessor region;
    private final World world;
    private final Map<Column, Integer> ground = new HashMap<>();
    private final Map<Column, Terrain> terrain = new HashMap<>();
    private Wilderness wilderness;

    /**
     * Gelände einer Spalte für Orte, die ein Spieler selbst ausgesucht hat.
     * solid: fester Boden, auch unter Wasser. water: Wasseroberfläche. Beides sonst {@link #NO_GROUND}.
     * obstacle: Höhe des Blocks, der im Weg ist, wenn es keinen festen Boden gibt.
     */
    record Terrain(int solid, int water, int obstacle) {

        int level() {
            return water == NO_GROUND ? solid : water;
        }
    }

    Area(LimitedRegion region) {
        this.region = region;
        this.world = region.getWorld();
    }

    Area(World world) {
        this.region = world;
        this.world = world;
    }

    /** Nur in der fertigen Welt, bei der Weltgenerierung kommt die Landschaft erst dazu. */
    void setWilderness(Wilderness wilderness) {
        this.wilderness = wilderness;
    }

    RegionAccessor region() {
        return region;
    }

    World world() {
        return world;
    }

    boolean contains(int x, int z) {
        return !(region instanceof LimitedRegion limited) || limited.isInRegion(x, world.getMinHeight(), z);
    }

    int top() {
        return world.getMaxHeight() - 1;
    }

    Material get(int x, int y, int z) {
        return region.getType(x, y, z);
    }

    void set(int x, int y, int z, String block) {
        set(x, y, z, BLOCKS.computeIfAbsent(block, Bukkit::createBlockData));
    }

    void set(int x, int y, int z, BlockData block) {
        if (region == world) {
            // Ohne Physik, sonst fallen Laternen und Teppiche ab, bevor ihr Halt steht
            world.getBlockAt(x, y, z).setBlockData(block, false);
        } else {
            region.setBlockData(x, y, z, block);
        }
    }

    /** Beschriftet ein Schild, das schon steht. Gewachst, damit niemand es versehentlich ändert. */
    void write(int x, int y, int z, List<String> lines) {
        if (!(region.getBlockState(x, y, z) instanceof Sign sign)) {
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            sign.getSide(Side.FRONT).line(i, Component.text(lines.get(i)));
        }
        sign.setWaxed(true);
        if (region instanceof LimitedRegion limited) {
            limited.setBlockState(x, y, z, sign);
        } else {
            sign.update(true, false);
        }
    }

    int surface(int x, int z) {
        int y = region.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
        // Bei der Weltgenerierung liefert die Abfrage die Luft darüber, in der fertigen Welt den Block selbst
        while (y > world.getMinHeight() && get(x, y, z).isAir()) {
            y--;
        }
        return y;
    }

    /** Höhe des natürlichen Bodens unter Bäumen und Pflanzen, sonst {@link #NO_GROUND}. */
    int ground(int x, int z) {
        return ground.computeIfAbsent(new Column(x, z), column -> findGround(x, z));
    }

    private int findGround(int x, int z) {
        for (int y = surface(x, z); y > world.getMinHeight(); y--) {
            Material material = get(x, y, z);
            if (isVegetation(material)) {
                continue;
            }
            return isEarth(material) ? y : NO_GROUND;
        }
        return NO_GROUND;
    }

    Terrain terrain(int x, int z) {
        return terrain.computeIfAbsent(new Column(x, z), column -> findTerrain(x, z));
    }

    private Terrain findTerrain(int x, int z) {
        int water = NO_GROUND;
        for (int y = surface(x, z); y >= world.getMinHeight(); y--) {
            Material material = get(x, y, z);
            if (isWater(material)) {
                water = Math.max(water, y);
            } else if (!isRemovable(material) && !isTreeOrnament(region, x, y, z) && !isScenery(x, y, z)) {
                return isRock(material) || isLandscapeGround(x, y, z) ? new Terrain(y, water, NO_GROUND) : new Terrain(NO_GROUND, water, y);
            }
        }
        return new Terrain(NO_GROUND, water, NO_GROUND);
    }

    private boolean isScenery(int x, int y, int z) {
        return wilderness != null && wilderness.isScenery(x, y, z);
    }

    private boolean isLandscapeGround(int x, int y, int z) {
        return wilderness != null && wilderness.isGround(x, y, z);
    }

    /** Gewachsen oder Teil einer Landschaft, darf also abgetragen werden. */
    boolean isNatural(int x, int y, int z) {
        Material material = get(x, y, z);
        return isRock(material) || isRemovable(material) || isWater(material) || isTreeOrnament(region, x, y, z) || isScenery(x, y, z)
            || isLandscapeGround(x, y, z);
    }

    /** Zapfen und Lichter der eigenen Bäume aus dem Paket wald: Knöpfe und Leuchtbeeren, die an einem Ast oder im Laub hängen. */
    public static boolean isTreeOrnament(RegionAccessor region, int x, int y, int z) {
        return hangsInTrees(region.getType(x, y, z).getKey().getKey()) && isTreeOrnament(height -> region.getBlockData(x, height, z), y);
    }

    /** Dasselbe für eine Spalte aus einer Aufnahme, null heißt außerhalb. */
    public static boolean isTreeOrnament(IntFunction<BlockData> column, int y) {
        BlockData data = column.apply(y);
        if (data == null || !hangsInTrees(data.getMaterial().getKey().getKey())
            || data instanceof FaceAttachable button && button.getAttachedFace() != FaceAttachable.AttachedFace.CEILING) {
            return false;
        }
        BlockData holder = column.apply(++y);
        while (holder != null && isVine(holder.getMaterial())) {
            holder = column.apply(++y);
        }
        return holder != null && (Tag.LEAVES.isTagged(holder.getMaterial()) || Tag.LOGS.isTagged(holder.getMaterial()));
    }

    private static boolean isVine(Material material) {
        return material == Material.CAVE_VINES || material == Material.CAVE_VINES_PLANT;
    }

    /** Schmuck, der nur an Bäumen als gewachsen gilt. */
    public static boolean hangsInTrees(String block) {
        return switch (block) {
            case "spruce_button", "cave_vines", "cave_vines_plant" -> true;
            default -> false;
        };
    }

    void clearDecor(Set<Column> columns) {
        if (wilderness != null) {
            wilderness.clearDecor(columns);
        }
    }

    public static boolean isWater(Material material) {
        String name = material.name();
        return name.contains("CORAL") || switch (name) {
            case "WATER", "BUBBLE_COLUMN", "ICE", "FROSTED_ICE", "SEAGRASS", "TALL_SEAGRASS", "KELP", "KELP_PLANT",
                "SEA_PICKLE" -> true;
            default -> false;
        };
    }

    /** Pflanzen und Stelzwurzeln, aber keine entrindeten Stämme: Die hat immer jemand gebaut oder als Wahrzeichen hingestellt. */
    public static boolean isRemovable(Material material) {
        return material == Material.LILY_PAD || material == Material.MANGROVE_ROOTS
            || isVegetation(material) && !material.name().startsWith("STRIPPED_");
    }

    public static boolean isRock(Material material) {
        return isEarth(material) || switch (material.name()) {
            case "SMOOTH_BASALT", "MAGMA_BLOCK", "BLUE_ICE", "INFESTED_STONE", "INFESTED_DEEPSLATE" -> true;
            default -> false;
        };
    }

    /** Darf für ein Bauwerk weg. Alles, was hier fehlt, gilt als gebaut und bleibt unberührt. */
    static boolean isVegetation(Material material) {
        if (material.isAir() || Tag.LEAVES.isTagged(material) || Tag.LOGS.isTagged(material)
            || Tag.FLOWERS.isTagged(material) || Tag.SAPLINGS.isTagged(material)) {
            return true;
        }
        String name = material.name();
        return switch (name) {
            case "SHORT_GRASS", "TALL_GRASS", "FERN", "LARGE_FERN", "SNOW", "VINE", "BUSH", "DEAD_BUSH", "FIREFLY_BUSH",
                "SHORT_DRY_GRASS", "TALL_DRY_GRASS", "LEAF_LITTER", "WILDFLOWERS", "PINK_PETALS", "BROWN_MUSHROOM",
                "RED_MUSHROOM", "BROWN_MUSHROOM_BLOCK", "RED_MUSHROOM_BLOCK", "MUSHROOM_STEM", "SWEET_BERRY_BUSH",
                "BEE_NEST", "BAMBOO", "SUGAR_CANE", "CACTUS", "CACTUS_FLOWER", "PUMPKIN", "MELON", "MOSS_CARPET",
                "PALE_MOSS_CARPET", "PALE_HANGING_MOSS", "HANGING_ROOTS", "COCOA" -> true;
            default -> false;
        };
    }

    static boolean isEarth(Material material) {
        String name = material.name();
        return name.endsWith("_ORE") || switch (name) {
            case "GRASS_BLOCK", "DIRT", "COARSE_DIRT", "ROOTED_DIRT", "PODZOL", "MYCELIUM", "MUD", "CLAY", "MOSS_BLOCK",
                "PALE_MOSS_BLOCK", "SNOW_BLOCK", "POWDER_SNOW", "PACKED_ICE", "SAND", "RED_SAND", "GRAVEL", "SANDSTONE",
                "RED_SANDSTONE", "STONE", "ANDESITE", "DIORITE", "GRANITE", "CALCITE", "TUFF", "DEEPSLATE",
                "DRIPSTONE_BLOCK", "TERRACOTTA", "MUDDY_MANGROVE_ROOTS" -> true;
            default -> false;
        };
    }
}
