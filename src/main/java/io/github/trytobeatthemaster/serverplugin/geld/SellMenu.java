package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Treasure;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Verkaufen: Klick auf einen Stapel im eigenen Inventar legt ihn ins Angebot. Er bleibt bis zum Verkauf
 * beim Spieler, im Menü liegt nur ein Abbild. So kann bei Trennung, Neuladen oder Absturz nichts
 * verloren gehen oder doppelt da sein.
 */
public final class SellMenu {

    private static final int ROWS = 5;
    private static final int STORAGE = 36;
    private static final int BACK = 36;
    private static final int PRICES = 38;
    private static final int INFO = 40;
    private static final int SELL = 42;

    /** Ein offenes Menü mit den angebotenen Plätzen im Inventar des Spielers. */
    private static final class Offer {
        final Menu menu = new Menu(Component.text("Verkaufen", NamedTextColor.DARK_RED), ROWS);
        final Set<Integer> slots = new LinkedHashSet<>();
        Tariff.Quote<Material> shown;
    }

    private final Purse purse;
    private final Predicate<Player> playing;
    private final Consumer<Player> back;
    private final SurvivalWorld survival;
    private final JavaPlugin plugin;
    /** Verkaufte Bündel je Ware und der Tag, für den sie gelten. Liegt beim Spieler, wie sein Inventar. */
    private final NamespacedKey soldKey;
    private final NamespacedKey dayKey;
    private Predicate<Player> atMarket;

    SellMenu(JavaPlugin plugin, Purse purse, Predicate<Player> playing, Consumer<Player> back) {
        this.plugin = plugin;
        this.purse = purse;
        this.playing = playing;
        this.back = back;
        survival = SurvivalWorld.load(plugin.getConfig());
        soldKey = new NamespacedKey(plugin, "verkauft");
        dayKey = new NamespacedKey(plugin, "tag");
    }

    /** Wer steht gerade auf dem Weihnachtsmarkt? Dort gibt es 10 % mehr. */
    public void setAtMarket(Predicate<Player> atMarket) {
        this.atMarket = atMarket;
    }

    public void open(Player player) {
        String problem = problem(player);
        if (problem != null) {
            player.closeInventory();
            Purse.tell(player, problem);
            return;
        }
        Offer offer = new Offer();
        offer.menu.onOwnItems(event -> toggle(offer, player, event));
        offer.menu.button(BACK, new ItemStack(Material.ARROW), Component.text("Zurück", NamedTextColor.YELLOW),
            List.of(), false, back);
        offer.menu.button(PRICES, new ItemStack(Material.WRITABLE_BOOK), Component.text("Preisliste", NamedTextColor.AQUA),
            List.of(gray("Was angekauft wird")), false, clicker -> openPrices(offer, clicker));
        show(offer, player, null);
        offer.menu.open(player);
    }

    private String problem(Player player) {
        if (playing.test(player)) {
            return "Verkaufen geht wieder nach dem Spiel.";
        }
        if (!survival.is(player.getWorld())) {
            return "Verkaufen geht nur in der Survival-Welt.";
        }
        return player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR
            ? "Verkaufen geht nur im Überlebensmodus." : null;
    }

    // ------------------------------------------------------------------ Angebot

    private void toggle(Offer offer, Player player, InventoryClickEvent event) {
        int slot = event.getSlot();
        ItemStack item = slot < STORAGE ? player.getInventory().getItem(slot) : null;
        // Ein Doppelklick kommt zusätzlich zu seinen zwei einzelnen Klicks an
        if (item == null || item.isEmpty() || event.getClick() == ClickType.DOUBLE_CLICK || event.getClick().isKeyboardClick()) {
            return;
        }
        String refusal = offer.slots.contains(slot) ? null : refusal(player, item);
        if (refusal != null) {
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.5f, 0.8f);
            show(offer, player, refusal);
            return;
        }
        List<Integer> chosen = event.isShiftClick() ? IntStream.range(0, STORAGE).boxed()
            .filter(other -> item.isSimilar(player.getInventory().getItem(other))).toList() : List.of(slot);
        if (offer.slots.contains(slot)) {
            chosen.forEach(offer.slots::remove);
        } else {
            offer.slots.addAll(chosen);
        }
        click(player);
        show(offer, player, null);
    }

    /** Warum das nicht angekauft wird, sonst null. */
    private String refusal(Player player, ItemStack item) {
        if (Treasure.of(item) != null) {
            return "Fundstücke behältst du besser selbst";
        }
        Tariff tariff = PriceList.TARIFFS.get(item.getType());
        if (tariff == null) {
            return "Das wird nicht angekauft";
        }
        // Beschriftetes, Verzaubertes, Gefülltes und am Markt Gekauftes hat immer eigene Daten
        if (item.hasItemMeta()) {
            return "Besondere Stücke werden nicht angekauft";
        }
        return tariff.sizeAfter(soldToday(player, item.getType())) == 0 ? "Davon reicht es für heute" : null;
    }

    private void show(Offer offer, Player player, String note) {
        // Das Inventar kann sich geändert haben, etwa durch Aufheben
        offer.slots.removeIf(slot -> {
            ItemStack item = player.getInventory().getItem(slot);
            return item == null || refusal(player, item) != null;
        });
        offer.shown = quote(offer, player);
        List<Integer> slots = List.copyOf(offer.slots);
        for (int i = 0; i < STORAGE; i++) {
            if (i >= slots.size()) {
                offer.menu.clear(i);
                continue;
            }
            int slot = slots.get(i);
            ItemStack item = player.getInventory().getItem(slot);
            offer.menu.button(i, item.clone(), name(item.getType()), List.of(price(player, item.getType()),
                gray("Klick nimmt es zurück")), false, clicker -> {
                    offer.slots.remove(slot);
                    click(clicker);
                    show(offer, clicker, null);
                });
        }
        long left = purse.leftToday(player, Source.SALES);
        List<Component> help = new ArrayList<>(List.of(
            gray("Klick unten auf etwas, um es anzubieten"),
            gray("Mit Umschalt: alles davon"),
            gray("Bis zum Verkauf bleibt alles bei dir"),
            gray("Heute gibt es noch bis zu " + Taler.format(left))));
        if (atMarket != null && !atMarket.test(player)) {
            help.add(gray("Auf dem Weihnachtsmarkt gibt es 10 % mehr"));
        }
        offer.menu.button(INFO, new ItemStack(note == null ? Material.OAK_SIGN : Material.BARRIER),
            note == null ? Component.text("So geht es", NamedTextColor.WHITE) : Component.text(note, NamedTextColor.RED),
            help, false, clicker -> { });
        long total = offer.shown.total();
        offer.menu.button(SELL, new ItemStack(total > 0 ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE),
            total > 0 ? Component.text("Für " + Taler.format(total) + " verkaufen", NamedTextColor.GREEN)
                : Component.text(left == 0 ? "Für heute ist Schluss, morgen wieder" : "Noch nichts zu verkaufen",
                    NamedTextColor.GRAY),
            bill(offer, player), total > 0, clicker -> sell(offer, clicker));
    }

    private Tariff.Quote<Material> quote(Offer offer, Player player) {
        Map<Material, Integer> amounts = new LinkedHashMap<>();
        for (int slot : offer.slots) {
            ItemStack item = player.getInventory().getItem(slot);
            amounts.merge(item.getType(), item.getAmount(), Integer::sum);
        }
        return Tariff.quote(amounts, PriceList.TARIFFS::get, ware -> soldToday(player, ware),
            purse.leftToday(player, Source.SALES), atMarket != null && atMarket.test(player));
    }

    private List<Component> bill(Offer offer, Player player) {
        List<Component> bill = new ArrayList<>();
        offer.shown.lines().forEach((ware, line) -> {
            if (line.bundles() > 0) {
                bill.add(gray(line.items() + " x ").append(name(ware)).append(gray(": " + Taler.format(line.taler()))));
                int size = PriceList.TARIFFS.get(ware).sizeAfter(soldToday(player, ware));
                if (line.items() > line.bundles() * size) {
                    bill.add(gray("   So viel auf einmal drückt den Preis"));
                }
            } else if (!line.capped()) {
                bill.add(name(ware).append(gray(": zu wenig, ")).append(price(player, ware)));
            }
        });
        if (offer.shown.lines().values().stream().anyMatch(Tariff.Line::capped)) {
            bill.add(gray("Mehr bezahlt heute niemand, morgen geht es weiter"));
        }
        if (offer.shown.bonus() > 0) {
            bill.add(Component.text("Marktzuschlag: " + Taler.format(offer.shown.bonus()), NamedTextColor.GOLD));
        }
        if (offer.shown.total() > 0) {
            bill.add(gray("Was übrig bleibt, behältst du"));
        }
        return bill;
    }

    private void sell(Offer offer, Player player) {
        String problem = problem(player);
        if (problem != null) {
            player.closeInventory();
            Purse.tell(player, problem);
            return;
        }
        Tariff.Quote<Material> seen = offer.shown;
        show(offer, player, null);
        if (!offer.shown.equals(seen)) {
            show(offer, player, "Dein Inventar hat sich geändert, schau noch einmal");
            return;
        }
        if (seen.total() == 0) {
            return;
        }
        seen.lines().forEach((ware, line) -> {
            take(offer, player, ware, line.items());
            addSold(player, ware, line.bundles());
        });
        // Taler sind gleich auf der Platte. Das Inventar auch, sonst wäre nach einem Absturz beides da
        player.saveData();
        purse.earn(player, Source.SALES, seen.total(), "Verkauft");
        offer.slots.clear();
        show(offer, player, null);
    }

    private static void take(Offer offer, Player player, Material ware, int items) {
        int missing = items;
        for (int slot : offer.slots) {
            ItemStack item = player.getInventory().getItem(slot);
            if (missing > 0 && item != null && item.getType() == ware) {
                int taken = Math.min(missing, item.getAmount());
                missing -= taken;
                item.setAmount(item.getAmount() - taken);
                player.getInventory().setItem(slot, item);
            }
        }
    }

    // --------------------------------------------------------------- Preisliste

    private void openPrices(Offer offer, Player player) {
        Menu menu = new Menu(Component.text("Preisliste", NamedTextColor.DARK_RED), ROWS);
        int slot = 0;
        for (Material ware : PriceList.TARIFFS.keySet()) {
            Tariff tariff = PriceList.TARIFFS.get(ware);
            int size = tariff.sizeAfter(soldToday(player, ware));
            List<Component> lore = new ArrayList<>(List.of(price(player, ware)));
            if (size != tariff.size()) {
                lore.add(gray("Morgen wieder " + tariff.size() + " Stück für " + Taler.format(tariff.price())));
            }
            menu.button(slot++, new ItemStack(ware), name(ware), lore, false, clicker -> { });
        }
        menu.button(BACK, new ItemStack(Material.ARROW), Component.text("Zurück", NamedTextColor.YELLOW), List.of(), false,
            clicker -> {
                show(offer, clicker, null);
                offer.menu.open(clicker);
            });
        menu.open(player);
    }

    private Component price(Player player, Material ware) {
        Tariff tariff = PriceList.TARIFFS.get(ware);
        int size = tariff.sizeAfter(soldToday(player, ware));
        return size == 0 ? Component.text("Davon reicht es für heute", NamedTextColor.RED)
            : Component.text("Heute " + size + " Stück für " + Taler.format(tariff.price()), NamedTextColor.GOLD);
    }

    // --------------------------------------------------------- Heute verkauft

    private int soldToday(Player player, Material ware) {
        PersistentDataContainer sold = sold(player);
        return sold.getOrDefault(key(ware), PersistentDataType.INTEGER, 0);
    }

    private void addSold(Player player, Material ware, int bundles) {
        PersistentDataContainer sold = sold(player);
        sold.set(dayKey, PersistentDataType.LONG, today());
        sold.set(key(ware), PersistentDataType.INTEGER, sold.getOrDefault(key(ware), PersistentDataType.INTEGER, 0) + bundles);
        player.getPersistentDataContainer().set(soldKey, PersistentDataType.TAG_CONTAINER, sold);
    }

    /** Leer, wenn der Spieler heute noch nichts verkauft hat. */
    private PersistentDataContainer sold(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        PersistentDataContainer sold = data.get(soldKey, PersistentDataType.TAG_CONTAINER);
        return sold != null && sold.getOrDefault(dayKey, PersistentDataType.LONG, 0L) == today() ? sold
            : data.getAdapterContext().newPersistentDataContainer();
    }

    private NamespacedKey key(Material ware) {
        return new NamespacedKey(plugin, ware.getKey().getKey());
    }

    private static long today() {
        return LocalDate.now().toEpochDay();
    }

    // ------------------------------------------------------------------ Anzeige

    private static void click(Player player) {
        player.playSound(player, Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.3f, 1.4f);
    }

    /** Heißt dann so, wie der Gegenstand auch im eigenen Inventar heißt. */
    private static Component name(Material ware) {
        return Component.translatable(ware.translationKey(), NamedTextColor.WHITE);
    }

    private static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }
}
