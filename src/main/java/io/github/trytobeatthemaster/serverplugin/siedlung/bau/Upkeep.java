package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Premises;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.bukkit.Material;

/**
 * Instandhalten: ersetzt, was fehlt, etwa nach einem Creeper. Was jemand an die Stelle eines Blocks gesetzt hat, bleibt. Wer mehr als
 * ein knappes Drittel umbaut, hat jetzt ein eigenes Haus.
 */
final class Upkeep {

    private static final double THEIRS = 0.3;

    /**
     * @param missing dort ist nichts mehr
     * @param changed dort steht etwas anderes
     * @param counted so viele Blöcke zählen
     */
    record Survey(Set<Pos> missing, int changed, int counted) {

        boolean belongsToPlayers() {
            return counted > 0 && missing.size() + changed > THEIRS * counted;
        }
    }

    private Upkeep() {
    }

    static Survey survey(Map<Pos, String> blocks, Map<String, Material> materials, Function<Pos, Material> world) {
        return survey(blocks, materials, world, Upkeep::isFleeting, Material::isAir);
    }

    /** @param fleeting vergeht oder wächst von selbst und zählt nicht */
    static Survey survey(Map<Pos, String> blocks, Map<String, Material> materials, Function<Pos, Material> world,
                         Predicate<Material> fleeting, Predicate<Material> air) {
        Set<Pos> missing = new HashSet<>();
        int changed = 0;
        int counted = 0;
        for (Map.Entry<Pos, String> entry : blocks.entrySet()) {
            Material planned = materials.get(entry.getValue());
            if (air.test(planned) || fleeting.test(planned)) {
                continue;
            }
            counted++;
            Material now = world.apply(entry.getKey());
            if (now == planned) {
                continue;
            }
            if (air.test(now) || fleeting.test(now) || now == Material.FIRE) {
                missing.add(entry.getKey());
            } else {
                changed++;
            }
        }
        return new Survey(missing, changed, counted);
    }

    /** Ernte, Schnee, Laub, Wasser und Boden, auf dem Gras wächst. */
    private static boolean isFleeting(Material material) {
        return switch (material) {
            case SNOW, WATER, ICE, FROSTED_ICE, FIRE, WHEAT, CARROTS, POTATOES, SWEET_BERRY_BUSH, FERN, SHORT_GRASS, AZALEA, COBWEB -> true;
            default -> Premises.isSoil(material) || material == Material.COARSE_DIRT;
        };
    }
}
