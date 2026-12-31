package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class VillageGoodsTest {

    /**
     * Beim Hinstellen verschwindet die Kennung "gekauft". Eine Bitte darf deshalb nur Dorfware wollen, die man nicht
     * hinstellen kann, sonst trägt man sie für Lohn vom einen zum anderen.
     */
    @Test
    void favorsWantNoPlaceableVillageGoods() {
        Set<String> sold = Wares.sold().stream().map(Wares.Ware::item).collect(Collectors.toSet());
        assertEquals(Set.of("bread"), FavorIdeas.all().stream().map(FavorIdeas.Ware::item).filter(sold::contains)
            .collect(Collectors.toSet()));
    }
}
