package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Premises;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.bukkit.Material;

/**
 * Instandhalten: ersetzt, was fehlt, etwa nach einem Creeper. Was jemand an die Stelle eines Blocks gesetzt hat, bleibt. Wer mehr als
 * ein knappes Drittel umbaut, hat jetzt ein eigenes Haus.
 */
final class Upkeep {

    private static final double THEIRS = 0.3;
    /** So viele Blöcke bessert ein Ort an einem Dorftag aus */
    static final int PER_DAY = 16;

    /**
     * @param missing dort ist nichts mehr oder noch das, was der Ort selbst ersetzen wollte
     * @param touched so viele Blöcke hat jemand abgebaut oder ersetzt
     * @param counted so viele Blöcke zählen
     */
    record Survey(Set<Pos> missing, int touched, int counted) {

        boolean belongsToPlayers() {
            return counted > 0 && touched > THEIRS * counted;
        }

        /**
         * Ausgebessert wird nach und nach, von unten nach oben. Sonst ließe sich aus einem Haus jeden Tag dasselbe Holz holen.
         */
        Set<Pos> today() {
            return missing.stream().sorted(Comparator.comparingInt(Pos::y).thenComparingInt(Pos::x).thenComparingInt(Pos::z)).limit(PER_DAY)
                .collect(Collectors.toSet());
        }

        boolean isMore() {
            return missing.size() > PER_DAY;
        }
    }

    private Upkeep() {
    }

    /** @param own was der Ort dort selbst ersetzen wollte */
    static Survey survey(Map<Pos, String> blocks, Map<String, Material> materials, Map<Pos, Material> own, Function<Pos, Material> world) {
        return survey(blocks, materials, own, world, Upkeep::isFleeting, Material::isAir);
    }

    /** @param fleeting vergeht oder wächst von selbst und zählt nicht */
    static Survey survey(Map<Pos, String> blocks, Map<String, Material> materials, Map<Pos, Material> own, Function<Pos, Material> world,
                         Predicate<Material> fleeting, Predicate<Material> air) {
        Set<Pos> missing = new HashSet<>();
        int touched = 0;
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
            if (now == own.get(entry.getKey())) {
                missing.add(entry.getKey());
                continue;
            }
            touched++;
            if (air.test(now) || fleeting.test(now) || now == Material.FIRE) {
                missing.add(entry.getKey());
            }
        }
        return new Survey(missing, touched, counted);
    }

    /** Ernte, Schnee, Laub, Wasser und Boden, auf dem Gras wächst. */
    private static boolean isFleeting(Material material) {
        return switch (material) {
            case SNOW, WATER, ICE, FROSTED_ICE, FIRE, WHEAT, CARROTS, POTATOES, SWEET_BERRY_BUSH, FERN, SHORT_GRASS, AZALEA, COBWEB -> true;
            default -> Premises.isSoil(material) || material == Material.COARSE_DIRT;
        };
    }
}
