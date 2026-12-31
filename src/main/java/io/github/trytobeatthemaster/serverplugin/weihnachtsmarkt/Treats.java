package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Alles, was man an den Buden und beim Weihnachtsmann bekommt. */
final class Treats {

    private static final long TIPSY_WINDOW_MILLIS = 4 * 60_000;
    private static final int TIPSY_FROM = 3;
    private static final int SECOND = 20;
    private static final String MULLED_WINE = "gluehwein";
    private static final String ROCKET = "Weihnachtsrakete";
    private static final String ROCKET_LORE = "Nicht in der Bude zünden!";

    record Ware(Material material, int amount, String name, String lore) {
    }

    /** Was über den Tresen geht. Stehen mehrere da, entscheidet der Zufall. ResaleTest prüft es gegen die Ankaufspreise. */
    static final Map<Goods, List<Ware>> WARES = new EnumMap<>(Map.of(
        Goods.GLUEHWEIN, List.of(new Ware(Material.POTION, 1, Goods.GLUEHWEIN.title(), "Mit Zimt, Nelken und Orange")),
        Goods.KAKAO, List.of(new Ware(Material.POTION, 1, Goods.KAKAO.title(), "Mit Sahne und Marshmallows")),
        Goods.BRATWURST, List.of(new Ware(Material.COOKED_PORKCHOP, 1, "Bratwurst im Brötchen", "Mit Senf, natürlich")),
        Goods.LEBKUCHEN, List.of(new Ware(Material.COOKIE, 4, "Lebkuchenherz", "„Für den besten Spieler der Welt“")),
        Goods.MANDELN, List.of(new Ware(Material.COOKED_CHICKEN, 1, "Tüte gebrannte Mandeln", "Noch warm und ganz knusprig")),
        Goods.CREPES, List.of(new Ware(Material.PUMPKIN_PIE, 1, "Crêpe mit Zimt und Zucker", "Hauchdünn gebacken")),
        Goods.KERZEN, candles(Material.RED_CANDLE, Material.GREEN_CANDLE, Material.WHITE_CANDLE, Material.YELLOW_CANDLE),
        Goods.WUNDERTUETE, List.of(
            new Ware(Material.FIREWORK_ROCKET, 3, ROCKET, ROCKET_LORE),
            new Ware(Material.SNOWBALL, 16, "Schneeball-Vorrat", "Du weißt, was zu tun ist"),
            new Ware(Material.SPRUCE_SAPLING, 1, "Eigener Weihnachtsbaum", "Muss nur noch wachsen"),
            new Ware(Material.COOKIE, 6, "Zimtsterne", "Omas Rezept"),
            new Ware(Material.LANTERN, 1, "Weihnachtslaterne", "Für dein Zuhause"))));

    private final NamespacedKey drinkKey;
    private final NamespacedKey giftDayKey;
    /** Bezahltes Pfand, am vollen Getränk und danach am leeren Becher. */
    private final NamespacedKey depositKey;
    /** Gekauftes darf man nicht wieder verkaufen können. */
    private final NamespacedKey boughtKey;
    private final Map<UUID, List<Long>> mulledWines = new HashMap<>();

    Treats(Plugin plugin) {
        drinkKey = new NamespacedKey(plugin, "markt_getraenk");
        giftDayKey = new NamespacedKey(plugin, "markt_geschenk_tag");
        depositKey = new NamespacedKey(plugin, "markt_pfand");
        boughtKey = new NamespacedKey(plugin, "gekauft");
    }

    // ------------------------------------------------------------------- Buden

    ItemStack item(Goods goods) {
        ItemStack item = make(goods);
        item.editPersistentDataContainer(data -> {
            data.set(boughtKey, PersistentDataType.BOOLEAN, true);
            if (goods.deposit() > 0) {
                data.set(depositKey, PersistentDataType.INTEGER, goods.deposit());
            }
        });
        return item;
    }

    private ItemStack make(Goods goods) {
        List<Ware> choice = WARES.get(goods);
        Ware ware = choice.get(ThreadLocalRandom.current().nextInt(choice.size()));
        ItemStack item = Items.named(new ItemStack(ware.material(), ware.amount()), ware.name(), ware.lore());
        switch (goods) {
            case GLUEHWEIN -> drink(item, MULLED_WINE, Color.fromRGB(0x7A0C22),
                new PotionEffect(PotionEffectType.REGENERATION, 8 * SECOND, 0),
                new PotionEffect(PotionEffectType.RESISTANCE, 60 * SECOND, 0));
            case KAKAO -> drink(item, "kakao", Color.fromRGB(0x5A3219),
                new PotionEffect(PotionEffectType.SPEED, 60 * SECOND, 0),
                new PotionEffect(PotionEffectType.SATURATION, 5, 0));
            default -> firework(item);
        }
        return item;
    }

    private void drink(ItemStack mug, String id, Color color, PotionEffect... effects) {
        mug.editMeta(PotionMeta.class, meta -> {
            meta.setColor(color);
            for (PotionEffect effect : effects) {
                meta.addCustomEffect(effect, true);
            }
            meta.getPersistentDataContainer().set(drinkKey, PersistentDataType.STRING, id);
        });
    }

    private static List<Ware> candles(Material... colors) {
        return Stream.of(colors).map(color -> new Ware(color, 2, "Bienenwachskerze", "Handgezogen auf dem Weihnachtsmarkt")).toList();
    }

    /** Gibt Raketen Sterne, alles andere bleibt, wie es ist. */
    private static ItemStack firework(ItemStack item) {
        item.editMeta(FireworkMeta.class, meta -> {
            meta.setPower(1);
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR)
                .withColor(Color.RED, Color.GREEN).withFade(Color.WHITE).withFlicker().build());
        });
        return item;
    }

    // ----------------------------------------------------------- Weihnachtsmann

    /** Einmal am Tag gibt es ein Geschenk. */
    void giveGift(Player player) {
        long today = LocalDate.now().toEpochDay();
        var data = player.getPersistentDataContainer();
        if (data.getOrDefault(giftDayKey, PersistentDataType.LONG, 0L) == today) {
            say(player, "Weihnachtsmann", "Ho ho ho! Du hattest heute schon ein Geschenk. Komm morgen wieder!");
            return;
        }
        data.set(giftDayKey, PersistentDataType.LONG, today);
        ItemStack gift = switch (ThreadLocalRandom.current().nextInt(4)) {
            case 0 -> Items.named(new ItemStack(Material.GOLDEN_APPLE), "Weihnachtsapfel", "Vom Weihnachtsmann persönlich");
            case 1 -> firework(Items.named(new ItemStack(Material.FIREWORK_ROCKET, 8), ROCKET, ROCKET_LORE));
            case 2 -> Items.named(new ItemStack(Material.GOLDEN_CARROT, 6), "Rentier-Leckerli", "Nummer Acht teilt gern");
            default -> boots();
        };
        Items.give(player, gift);
        say(player, "Weihnachtsmann", "Ho ho ho! Frohe Weihnachten, " + player.getName() + "!");
        player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.NEUTRAL, 0.7f, 1.4f);
    }

    private static ItemStack boots() {
        ItemStack boots = Items.named(new ItemStack(Material.LEATHER_BOOTS), "Nikolausstiefel", "Heute Nacht vor die Tür stellen");
        boots.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(Color.fromRGB(0xC01020)));
        return boots;
    }

    // ----------------------------------------------------------------- Trinken

    boolean isDrink(ItemStack item) {
        return item.getPersistentDataContainer().has(drinkKey);
    }

    /** Was nach dem Trinken in der Hand bleibt: der Becher, falls dafür Pfand bezahlt wurde. */
    ItemStack emptyMug(ItemStack drink) {
        Integer deposit = drink.getPersistentDataContainer().get(depositKey, PersistentDataType.INTEGER);
        if (deposit == null) {
            return ItemStack.empty();
        }
        // Die Muschel lässt sich weder füllen noch aufstellen, eine Flasche oder ein Topf wäre schnell verloren
        ItemStack mug = Items.named(new ItemStack(Material.NAUTILUS_SHELL), "Leerer Becher",
            Taler.format(deposit) + " Pfand: in die Hand nehmen und an einer Bude klicken");
        mug.editMeta(meta -> {
            meta.setItemModel(NamespacedKey.minecraft("flower_pot"));
            meta.getPersistentDataContainer().set(depositKey, PersistentDataType.INTEGER, deposit);
        });
        return mug;
    }

    /** Pfand für den ganzen Stapel, 0 wenn es keine leeren Becher sind. */
    long deposit(ItemStack mugs) {
        return isDrink(mugs) ? 0
            : (long) mugs.getPersistentDataContainer().getOrDefault(depositKey, PersistentDataType.INTEGER, 0) * mugs.getAmount();
    }

    /** Ab dem dritten Glühwein in kurzer Zeit dreht sich alles ein wenig. */
    void drunk(Player player, ItemStack item) {
        if (!MULLED_WINE.equals(item.getPersistentDataContainer().get(drinkKey, PersistentDataType.STRING))) {
            return;
        }
        long now = System.currentTimeMillis();
        List<Long> recent = mulledWines.computeIfAbsent(player.getUniqueId(), id -> new ArrayList<>());
        recent.removeIf(time -> now - time > TIPSY_WINDOW_MILLIS);
        recent.add(now);
        if (recent.size() >= TIPSY_FROM) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 12 * SECOND, 0));
            player.sendActionBar(Component.text("Hicks! Das war Glühwein Nummer " + recent.size() + " ...", NamedTextColor.LIGHT_PURPLE));
        } else {
            player.sendActionBar(Component.text("Mmh, schön warm!", NamedTextColor.GOLD));
        }
    }

    void forget(Player player) {
        mulledWines.remove(player.getUniqueId());
    }

    // ------------------------------------------------------------------ Helfer

    static void say(Player player, String who, String text) {
        player.sendMessage(Component.text(who + ": ", NamedTextColor.GOLD).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
