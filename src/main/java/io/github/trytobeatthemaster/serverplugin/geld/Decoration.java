package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

/** Schmuck fürs Zuhause. Alles sind normale Blöcke, die auch ohne das Plugin bleiben, wie sie sind. */
enum Decoration {

    HEAD("Dein Kopf aus Gips", 90, "Du standest selbst Modell. Berechnet wird es trotzdem."),
    CANDY("Zwei Zuckerstangen-Banner", 45, "Nicht ablecken. Hat schon jemand."),
    SNOWFLAKE("Zwei Schneeflocken-Banner", 45, "Jede Flocke ist einmalig. Diese hier gibt es doppelt."),
    PRESENT("Zwei Geschenk-Banner", 45, "Macht aus jeder Wand ein Geschenk. Umtausch der Wand ausgeschlossen."),
    LIGHTS("Lichterkette", 60, "Acht Laternen samt Ketten. Entwirren kostet extra, also gar nicht erst fragen."),
    WREATH("Adventskranz zum Selberlegen", 35, "Vier Kerzen, etwas Tanne. Das Legen ist im Preis nicht enthalten.");

    private final String title;
    private final long price;
    private final String excuse;

    Decoration(String title, long price, String excuse) {
        this.title = title;
        this.price = price;
        this.excuse = excuse;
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

    /** Das Erste steht im Menü. */
    List<ItemStack> items(Player buyer) {
        return switch (this) {
            case HEAD -> List.of(named(PurseMenu.head(buyer.getUniqueId()), "Kopf von " + buyer.getName()));
            case CANDY -> List.of(banner(Material.WHITE_BANNER, "Zuckerstangen-Banner",
                new Pattern(DyeColor.RED, PatternType.SMALL_STRIPES)));
            case SNOWFLAKE -> List.of(banner(Material.BLUE_BANNER, "Schneeflocken-Banner",
                new Pattern(DyeColor.WHITE, PatternType.CROSS), new Pattern(DyeColor.WHITE, PatternType.STRAIGHT_CROSS),
                new Pattern(DyeColor.LIGHT_BLUE, PatternType.CIRCLE), new Pattern(DyeColor.BLUE, PatternType.BORDER)));
            case PRESENT -> List.of(banner(Material.RED_BANNER, "Geschenk-Banner",
                new Pattern(DyeColor.YELLOW, PatternType.STRAIGHT_CROSS), new Pattern(DyeColor.YELLOW, PatternType.CIRCLE)));
            case LIGHTS -> List.of(new ItemStack(Material.LANTERN, 8), new ItemStack(Material.IRON_CHAIN, 8));
            case WREATH -> List.of(new ItemStack(Material.RED_CANDLE, 4), new ItemStack(Material.SPRUCE_LEAVES, 8));
        };
    }

    private static ItemStack banner(Material color, String name, Pattern... patterns) {
        ItemStack banner = named(new ItemStack(color, 2), name);
        banner.editMeta(BannerMeta.class, meta -> meta.setPatterns(List.of(patterns)));
        return banner;
    }

    private static ItemStack named(ItemStack item, String name) {
        item.editMeta(meta -> meta.displayName(Component.text(name, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)));
        return item;
    }
}
