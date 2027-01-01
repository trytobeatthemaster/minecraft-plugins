package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Haggling;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/** Was ein Dorf verkauft, bringt nirgends wieder etwas ein. Auch nicht, wenn die Kennung "gekauft" verloren geht. */
class VillageResaleTest {

    /**
     * Alles, was sich aus Dorfware herstellen lässt, wenn man die übrigen Zutaten geschenkt bekommt. Abgeglichen mit allen
     * 1.764 Rezepten von 26.3 für das bisherige Sortiment, ergänzt um die neuen Waren und was beim Benutzen übrig bleibt.
     */
    private static final Map<String, List<String>> PRODUCTS = Map.of(
        "torch", List.of("jack_o_lantern", "lantern"),
        "beetroot_soup", List.of("bowl"),
        "white_banner", List.of("shield", "red_banner"),
        "bundle", List.of("black_bundle", "blue_bundle", "brown_bundle", "cyan_bundle", "gray_bundle", "green_bundle",
            "light_blue_bundle", "light_gray_bundle", "lime_bundle", "magenta_bundle", "orange_bundle", "pink_bundle",
            "purple_bundle", "red_bundle", "white_bundle", "yellow_bundle"),
        "arrow", List.of("spectral_arrow", "tipped_arrow"),
        "item_frame", List.of("glow_item_frame"),
        "bricks", List.of("brick_slab", "brick_stairs", "brick_wall", "field_masoned_banner_pattern"),
        "glowstone_dust", List.of("glowstone", "redstone_lamp", "respawn_anchor", "spectral_arrow"),
        "iron_chain", List.of("oak_hanging_sign", "spruce_hanging_sign", "bamboo_hanging_sign", "crimson_hanging_sign"));

    private static double taler(String item) {
        Material material = Material.matchMaterial(item);
        assertNotNull(material, item);
        return Resale.taler(material);
    }

    @Test
    void nobodyBuysWhatVillagesSell() {
        for (Wares.Ware ware : Wares.sold()) {
            assertEquals(0, taler(ware.item()), ware.item());
            assertFalse(Resale.EMERALDS.containsKey(ware.item()), ware.item());
            assertTrue(Haggling.cheapest(ware) > 0, ware.item());
            for (String product : PRODUCTS.getOrDefault(ware.item(), List.of())) {
                assertEquals(0, taler(product), product);
            }
        }
    }

    /** Wer beim Dorf für Smaragde einkauft, soll das merken, bevor eine neue Ware dazukommt. */
    @Test
    void emeraldsCount() {
        assertEquals(0.25, Resale.EMERALDS.get("iron_ingot"));
        assertEquals(1.5 / 6, taler("pumpkin"), 0.05);
        assertTrue(taler("stone") > 0);
    }

    @Test
    void villagesPayForRawGoods() {
        assertEquals(5 / 8.0, Resale.village(Material.IRON_INGOT));
        assertEquals(3 / 16.0, Resale.village(Material.CHERRY_LOG));
        assertEquals(0, Resale.village(Material.STRIPPED_OAK_LOG));
        assertEquals(0, Resale.village(Material.OAK_PLANKS));
    }
}
