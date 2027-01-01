package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Patch.Stuff;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.Tag;

/** Sortiert die Blöcke der Welt in {@link Stuff} und vermisst damit einen Chunk. Muss im Haupt-Thread entstehen, danach darf jeder fragen. */
final class Soil {

    private final Map<Material, Stuff> kinds = new EnumMap<>(Material.class);

    Soil() {
        for (Material material : Material.values()) {
            if (!material.isLegacy() && material.isBlock()) {
                kinds.put(material, kind(material));
            }
        }
    }

    private static Stuff kind(Material material) {
        if (material.isAir()) {
            return Stuff.LUFT;
        }
        if (Tag.LOGS.isTagged(material) && !material.name().startsWith("STRIPPED_") || Tag.LEAVES.isTagged(material)) {
            return Stuff.BAUM;
        }
        if (Area.isWater(material)) {
            return Stuff.WASSER;
        }
        String name = material.name();
        if (name.endsWith("_ORE")) {
            return Stuff.ERZ;
        }
        return switch (name) {
            case "SNOW", "SNOW_BLOCK", "POWDER_SNOW" -> Stuff.SCHNEE;
            case "PACKED_ICE", "BLUE_ICE" -> Stuff.EIS;
            case "SAND", "RED_SAND", "SANDSTONE", "RED_SANDSTONE", "CLAY" -> Stuff.SAND;
            case "GRAVEL", "ANDESITE", "COARSE_DIRT", "TUFF" -> Stuff.KIES;
            case "DIRT_PATH", "COBBLESTONE", "MOSSY_COBBLESTONE", "STONE_BRICKS", "MOSSY_STONE_BRICKS", "CRACKED_STONE_BRICKS",
                "COBBLED_DEEPSLATE", "PACKED_MUD" -> Stuff.BELAG;
            case "GRASS_BLOCK", "DIRT", "ROOTED_DIRT", "PODZOL", "MYCELIUM", "MUD", "MOSS_BLOCK", "PALE_MOSS_BLOCK" -> Stuff.ERDE;
            // Schmuck an Bäumen
            case "SPRUCE_BUTTON", "CAVE_VINES", "CAVE_VINES_PLANT" -> Stuff.PFLANZE;
            default -> Area.isRemovable(material) ? Stuff.PFLANZE : Area.isRock(material) ? Stuff.FELS : Stuff.GEBAUT;
        };
    }

    Stuff of(Material material) {
        return kinds.getOrDefault(material, Stuff.GEBAUT);
    }

    /** Dauert zu lange für den Haupt-Thread. Die Aufnahme braucht die Höhenkarte. */
    Patch measure(ChunkSnapshot chunk, int bottom, int height) {
        Patch patch = new Patch();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int columnX = x;
                int columnZ = z;
                int top = Math.min(chunk.getHighestBlockYAt(x, z) + 1, height - 1);
                patch.set(x, z, Patch.scan(top, bottom, y -> of(chunk.getBlockType(columnX, y, columnZ))));
            }
        }
        return patch;
    }
}
