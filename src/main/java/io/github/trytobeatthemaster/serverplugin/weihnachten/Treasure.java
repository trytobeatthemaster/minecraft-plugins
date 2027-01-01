package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.MusicInstrument;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.FireworkEffectMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.MusicInstrumentMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Besondere Fundstücke. Die Kennung steht im Gegenstand und darf sich nie ändern, weil Quests und
 * Texturen sie auch an alten Funden erkennen müssen.
 */
public enum Treasure {

    STAR_COOKIE("sternplaetzchen", "Sternplätzchen", Material.COOKIE, Rarity.COMMON, 3, 6, false, Treasure::shine,
        "Fünf Zacken, eine schon angeknabbert."),
    GINGERBREAD_MAN("lebkuchenmann", "Lebkuchenmann", Material.PUMPKIN_PIE, Rarity.COMMON, 1, 3, false, Treasure::plain,
        "Er lächelt. Noch."),
    COCOA("heisser_kakao", "Heißer Kakao", Material.POTION, Rarity.COMMON, 1, 1, false, Treasure::cocoa,
        "Mit Sahne. Ohne Diskussion."),
    KING_COAL("kohle_frostkoenig", "Kohle vom Frostkönig", Material.COAL, Rarity.COMMON, 1, 4, false, Treasure::shine,
        "Du weißt, warum.", "Brennt aber tadellos."),
    BAUBLE("christbaumkugel", "Christbaumkugel", Material.FIREWORK_STAR, Rarity.COMMON, 1, 1, false, Treasure::plain,
        "Bitte nicht als Schneeball benutzen."),
    CANDY_CANE("zuckerstange", "Zuckerstange", Material.STICK, Rarity.UNCOMMON, 1, 1, false,
        item -> item.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1),
        "Schmeckt nach Pfefferminz.", "Überzeugt auch Zombies."),
    KING_SOCKS("klirr_socken", "Klirrs Socken", Material.LEATHER_BOOTS, Rarity.UNCOMMON, 1, 1, false,
        item -> dye(item, 0xD8ECFF),
        "Geschenk Nummer 299.", "Von Klirr, ungetragen."),
    ELF_HAT("wichtelmuetze", "Wichtelmütze", Material.LEATHER_HELMET, Rarity.UNCOMMON, 1, 1, false,
        item -> dye(item, 0x2E8B3A),
        "Hält die Ohren warm,", "sogar im Pulverschnee."),
    WRAPPED_GIFT("geschenk_rot", "Verpacktes Geschenk", Material.RED_BUNDLE, Rarity.UNCOMMON, 1, 1, false,
        Treasure::plain,
        "Für dich. Oder den, der es findet.", "Nicht schütteln."),
    SNOW_SHOVEL("schneeschippe", "Schneeschippe", Material.IRON_SHOVEL, Rarity.RARE, 1, 1, false,
        item -> enchant(item, Enchantment.EFFICIENCY, 2, Enchantment.UNBREAKING, 2),
        "Wer lacht, schippt Schnee.", "Eigentum des Eispalasts"),
    ICE_SKATES("schlittschuhe", "Schlittschuhe", Material.IRON_BOOTS, Rarity.RARE, 1, 1, false,
        item -> item.addUnsafeEnchantment(Enchantment.FROST_WALKER, 1),
        "Leihgabe. Rückgabe bis Januar.", "Das Jahr steht nicht dabei."),
    NUTCRACKER_SABRE("nussknacker_saebel", "Nussknackersäbel", Material.IRON_SWORD, Rarity.RARE, 1, 1, false,
        item -> enchant(item, Enchantment.SMITE, 2, Enchantment.UNBREAKING, 2),
        "Knackt Nüsse, Knochen und Schweigen."),
    STAR_SHARD("sternsplitter", "Sternsplitter", Material.PRISMARINE_CRYSTALS, Rarity.RARE, 1, 1, true, Treasure::shine,
        "Noch warm. Er gehört zu einem Stern.", "Fünf davon ergeben etwas."),
    REINDEER_BELL("rentiergloeckchen", "Rentierglöckchen", Material.GOLD_NUGGET, Rarity.RARE, 1, 1, true,
        Treasure::shine,
        "Graviert: eine Acht.", "Oder ein liegendes Unendlich."),
    TICKET("fahrkarte", "Fahrkarte", Material.PAPER, Rarity.RARE, 1, 1, true, Treasure::shine,
        "Nordpolexpress, einfache Fahrt.", "Klirr zahlt keine Rückfahrt."),
    GOLDEN_GEAR("zahnrad_gold", "Goldenes Zahnrad", Material.CLOCK, Rarity.RARE, 1, 1, true, Treasure::shine,
        "Tickt nicht. Sollte es auch nicht."),
    WARM_GLOVES("warme_handschuhe", "Warme Handschuhe", Material.RABBIT_HIDE, Rarity.RARE, 1, 1, true, Treasure::shine,
        "Größe: königlich.", "Endlich keine Socken."),
    KRAMPUS_HORN("krampushorn", "Krampushorn", Material.GOAT_HORN, Rarity.RARE, 1, 1, true, Treasure::horn,
        "Klingt wie eine Mahnung."),
    BALL_INVITATION("ball_einladung", "Einladung zum Ball", Material.PAPER, Rarity.UNCOMMON, 1, 1, true, Treasure::shine,
        "Vom Fürsten persönlich.", "Nie abgeschickt.");

    private enum Rarity {
        COMMON(NamedTextColor.WHITE), UNCOMMON(NamedTextColor.YELLOW), RARE(NamedTextColor.AQUA);

        final NamedTextColor color;

        Rarity(NamedTextColor color) {
            this.color = color;
        }
    }

    private static final NamespacedKey KEY = new NamespacedKey("serverplugin", "fundstueck");
    private static final int[] BAUBLES = {0xC0202A, 0xE0B030, 0x2E8B3A};

    private final String id;
    private final String title;
    private final Material material;
    private final Rarity rarity;
    private final int min;
    private final int max;
    private final boolean quest;
    private final Consumer<ItemStack> extras;
    private final List<String> description;

    Treasure(String id, String title, Material material, Rarity rarity, int min, int max, boolean quest,
             Consumer<ItemStack> extras, String... description) {
        this.id = id;
        this.title = title;
        this.material = material;
        this.rarity = rarity;
        this.min = min;
        this.max = max;
        this.quest = quest;
        this.extras = extras;
        this.description = List.of(description);
    }

    public String id() {
        return id;
    }

    public Material material() {
        return material;
    }

    String title() {
        return title;
    }

    /** Gehört zur Geschichte und darf nicht verbraucht werden. */
    public boolean isQuest() {
        return quest;
    }

    public ItemStack item(Random random) {
        ItemStack item = new ItemStack(material, min + random.nextInt(max - min + 1));
        item.editMeta(meta -> {
            meta.displayName(Component.text(title, rarity.color).decoration(TextDecoration.ITALIC, false));
            meta.lore(description.stream().<Component>map(line -> Component.text(line, NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)).toList());
            meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, id);
            var model = meta.getCustomModelDataComponent();
            model.setStrings(List.of(id));
            meta.setCustomModelDataComponent(model);
        });
        extras.accept(item);
        if (this == BAUBLE) {
            Color color = Color.fromRGB(BAUBLES[random.nextInt(BAUBLES.length)]);
            item.editMeta(FireworkEffectMeta.class, meta -> {
                meta.setEffect(FireworkEffect.builder().withColor(color).build());
                meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            });
        } else if (this == WRAPPED_GIFT) {
            item.editMeta(BundleMeta.class, meta -> meta.setItems(
                Stream.generate(() -> Gifts.small(random)).limit(2).toList()));
        }
        return item;
    }

    /** Fundstück hinter diesem Gegenstand oder null. */
    public static Treasure of(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return null;
        }
        String id = item.getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        return id == null ? null
            : Stream.of(values()).filter(treasure -> treasure.id.equals(id)).findFirst().orElse(null);
    }

    private static void plain(ItemStack item) {
        // Name und Beschreibung genügen
    }

    private static void shine(ItemStack item) {
        item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
    }

    private static void dye(ItemStack item, int color) {
        item.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(Color.fromRGB(color)));
    }

    private static void enchant(ItemStack item, Enchantment first, int level, Enchantment second, int secondLevel) {
        item.addUnsafeEnchantment(first, level);
        item.addUnsafeEnchantment(second, secondLevel);
    }

    private static void horn(ItemStack item) {
        item.editMeta(MusicInstrumentMeta.class, meta -> meta.setInstrument(MusicInstrument.ADMIRE_GOAT_HORN));
    }

    private static void cocoa(ItemStack item) {
        item.editMeta(PotionMeta.class, meta -> {
            meta.setColor(Color.fromRGB(0x6B3A1E));
            meta.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, 45 * 20, 0), true);
        });
    }
}
