package io.github.trytobeatthemaster.serverplugin.siedlung.lager;

import java.util.Map;
import org.bukkit.Material;

/** Was ein Gegenstand höchstens an Talern bringt, wenn man ihn einem Ort schenkt. */
public final class Donated {

    private static final Map<Material, Double> INTO = Map.of(Material.IRON_BLOCK, 9.0, Material.STRING, 0.25, Material.IRON_NUGGET,
        1 / 9.0, Material.LANTERN, 8 / 9.0);

    private Donated() {
    }

    public static double taler(Material material) {
        for (Load load : Load.values()) {
            if (load.materials().contains(material)) {
                return Load.REWARD / (double) load.items();
            }
        }
        return material == Material.STRING ? 0.25 * taler(Material.WHITE_WOOL)
            : INTO.getOrDefault(material, 0.0) * taler(Material.IRON_INGOT);
    }

    public static double taler(String block) {
        Material material = Material.matchMaterial(block.replaceFirst("\\[.*", ""));
        return material == null ? 0 : taler(material);
    }
}
