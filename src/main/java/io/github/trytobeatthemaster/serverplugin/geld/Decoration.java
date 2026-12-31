package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.Items;
import java.util.List;
import java.util.Map;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.SkullMeta;

/** Schmuck und Raketen. Alles sind normale Gegenstände, die auch ohne das Plugin bleiben, wie sie sind. */
enum Decoration {

    HEAD("Dein Kopf aus Gips", 90, "Du standest selbst Modell. Berechnet wird es trotzdem.",
        Map.entry(Material.PLAYER_HEAD, 1)),
    CANDY("Zwei Zuckerstangen-Banner", 45, "Nicht ablecken. Hat schon jemand.",
        Map.entry(Material.WHITE_BANNER, 2)),
    SNOWFLAKE("Zwei Schneeflocken-Banner", 45, "Jede Flocke ist einmalig. Diese hier gibt es doppelt.",
        Map.entry(Material.BLUE_BANNER, 2)),
    PRESENT("Zwei Geschenk-Banner", 45, "Macht aus jeder Wand ein Geschenk. Umtausch der Wand ausgeschlossen.",
        Map.entry(Material.RED_BANNER, 2)),
    LIGHTS("Lichterkette", 60, "Acht Laternen samt Ketten. Entwirren kostet extra, also gar nicht erst fragen.",
        Map.entry(Material.LANTERN, 8), Map.entry(Material.IRON_CHAIN, 8)),
    WREATH("Adventskranz zum Selberlegen", 35, "Vier Kerzen, etwas Tanne. Das Legen ist im Preis nicht enthalten.",
        Map.entry(Material.RED_CANDLE, 4), Map.entry(Material.SPRUCE_LEAVES, 8)),
    ROCKETS("Zehn Raketen zum Selberzünden", 60, "Die Raketen sind bio. Fragt nicht.",
        Map.entry(Material.FIREWORK_ROCKET, 10));

    private final String title;
    private final long price;
    private final String excuse;
    private final List<Map.Entry<Material, Integer>> contents;

    @SafeVarargs
    Decoration(String title, long price, String excuse, Map.Entry<Material, Integer>... contents) {
        this.title = title;
        this.price = price;
        this.excuse = excuse;
        this.contents = List.of(contents);
    }

    String title() {
        return title;
    }

    long price() {
        return price;
    }

    String excuse() {
        return excuse;
    }

    /** Zum Vergleich mit den Ankaufspreisen, siehe ResaleTest. */
    List<Map.Entry<Material, Integer>> contents() {
        return contents;
    }

    /** Das Erste steht im Menü. */
    List<ItemStack> items(Player buyer) {
        List<ItemStack> items = contents.stream().map(part -> new ItemStack(part.getKey(), part.getValue())).toList();
        ItemStack first = items.getFirst();
        switch (this) {
            case HEAD -> {
                first.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(buyer.getPlayerProfile()));
                Items.named(first, "Kopf von " + buyer.getName());
            }
            case CANDY -> banner(first, "Zuckerstangen-Banner", new Pattern(DyeColor.RED, PatternType.SMALL_STRIPES));
            case SNOWFLAKE -> banner(first, "Schneeflocken-Banner",
                new Pattern(DyeColor.WHITE, PatternType.CROSS), new Pattern(DyeColor.WHITE, PatternType.STRAIGHT_CROSS),
                new Pattern(DyeColor.LIGHT_BLUE, PatternType.CIRCLE), new Pattern(DyeColor.BLUE, PatternType.BORDER));
            case PRESENT -> banner(first, "Geschenk-Banner",
                new Pattern(DyeColor.YELLOW, PatternType.STRAIGHT_CROSS), new Pattern(DyeColor.YELLOW, PatternType.CIRCLE));
            case ROCKETS -> Items.named(first, "Bio-Rakete").editMeta(FireworkMeta.class, meta -> {
                meta.setPower(2);
                meta.addEffects(
                    FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.RED, Color.GREEN)
                        .withFade(Color.WHITE).withTrail().build(),
                    FireworkEffect.builder().with(FireworkEffect.Type.STAR).withColor(Color.YELLOW).withFlicker().build());
            });
            case LIGHTS, WREATH -> { }
        }
        return items;
    }

    private static void banner(ItemStack banner, String name, Pattern... patterns) {
        Items.named(banner, name).editMeta(BannerMeta.class, meta -> meta.setPatterns(List.of(patterns)));
    }
}
