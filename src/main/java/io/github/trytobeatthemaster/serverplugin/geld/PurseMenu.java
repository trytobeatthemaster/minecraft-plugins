package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/** Das Konto als Kistenmenü: Stand, Verkaufen, Laden, Senden und Verlauf. */
public final class PurseMenu {

    private static final int MAX_HEADS = 45;
    private static final int PREVIEW = 8;
    private static final long FIRST_AMOUNT = 10;

    private final Purse purse;
    private final Predicate<Player> playing;
    private Consumer<Player> sell;
    private Consumer<Player> shop;
    private Function<Player, String> wayToMarket = player -> null;

    PurseMenu(Purse purse, Predicate<Player> playing) {
        this.purse = purse;
        this.playing = playing;
    }

    /** Füllt den Platz "Verkaufen". Solange nichts gesetzt ist, fehlt der Knopf. */
    public void onSell(Consumer<Player> open) {
        sell = open;
    }

    /** Füllt den Platz "Laden". Solange nichts gesetzt ist, fehlt der Knopf. */
    public void onShop(Consumer<Player> open) {
        shop = open;
    }

    void setWayToMarket(Function<Player, String> way) {
        wayToMarket = way;
    }

    public void open(Player player) {
        if (purse.isClosed()) {
            player.sendMessage(Purse.CLOSED);
            return;
        }
        if (playing.test(player)) {
            Purse.tell(player, "Du hast " + Taler.format(purse.balance(player)) + ". Alles Weitere nach dem Spiel.");
            return;
        }
        Menu menu = new Menu(Component.text("Dein Konto", NamedTextColor.DARK_RED), 3);
        List<Component> earned = new ArrayList<>();
        boolean resting = Purse.isResting(player);
        if (resting) {
            earned.add(Component.text("Dein Konto ruht, bis du in Survival spielst", NamedTextColor.RED));
        }
        earned.add(Component.text("So kommst du an Taler, heute bisher:", NamedTextColor.WHITE));
        for (Source source : Source.values()) {
            long today = source.perDay() - purse.leftToday(player, source);
            // Geschichte, Ereignisse und Orte zum Helfen gibt es nicht jeden Tag, da wäre "0 von 150" ein leeres Versprechen
            if (today > 0 || source != Source.STORY && source != Source.EVENTS && source != Source.HELP) {
                earned.add(Component.text(source.title() + ": " + Taler.number(today) + " von " + Taler.number(source.perDay()),
                    NamedTextColor.YELLOW));
                earned.add(gray("  " + source.how()));
            }
        }
        earned.add(gray("Minispiele bringen keine, sie laufen in der Kreativwelt"));
        menu.button(4, new ItemStack(Material.SUNFLOWER), Component.text(Taler.format(purse.balance(player)), NamedTextColor.GOLD),
            earned, true, clicker -> { });
        if (resting) {
            if (Mode.of(player.getWorld()) != Mode.SURVIVAL) {
                menu.button(12, new ItemStack(Material.GRASS_BLOCK), Component.text("Nach Survival", NamedTextColor.GREEN),
                    List.of(gray("Dort kannst du verkaufen, einkaufen und senden")), false, clicker -> {
                        clicker.closeInventory();
                        clicker.performCommand("survival");
                    });
            }
        } else {
            tradeButtons(menu);
        }
        List<Component> latest = new ArrayList<>(history(player).stream().limit(PREVIEW).toList());
        latest.add(Component.text("Klick zeigt alle im Chat", NamedTextColor.DARK_GRAY));
        menu.button(16, new ItemStack(Material.BOOK), Component.text("Verlauf", NamedTextColor.YELLOW), latest, false,
            clicker -> {
                clicker.closeInventory();
                sendHistory(clicker);
            });
        String way = wayToMarket.apply(player);
        menu.button(22, new ItemStack(Material.LANTERN), Component.text("Weihnachtsmarkt", NamedTextColor.RED),
            way == null ? List.of(gray("Es steht noch keiner. Admins können ihn bauen lassen"))
                : Stream.concat(lines(way, NamedTextColor.WHITE).stream(),
                    Stream.of(gray("Naschen, feilschen und teurer verkaufen"))).toList(),
            false, clicker -> {
                if (way != null) {
                    clicker.closeInventory();
                    Purse.tell(clicker, way);
                }
            });
        menu.open(player);
    }

    private void tradeButtons(Menu menu) {
        if (sell != null) {
            menu.button(10, new ItemStack(Material.CHEST), Component.text("Verkaufen", NamedTextColor.GREEN),
                List.of(gray("Mach Rohstoffe und Weihnachtliches zu Talern")), false, sell);
        }
        if (shop != null) {
            menu.button(12, new ItemStack(Material.CAKE), Component.text("Laden", NamedTextColor.LIGHT_PURPLE),
                List.of(gray("Baupläne, Schmuck und anderes Überflüssige")), false, shop);
        }
        menu.button(14, new ItemStack(Material.PAPER), Component.text("Senden", NamedTextColor.AQUA),
            List.of(gray("Schick jemandem Taler, auch wenn er nicht da ist")), false, this::openReceivers);
    }

    // ------------------------------------------------------------------ Verlauf

    void sendHistory(Player player) {
        Component text = Purse.info("Dein Verlauf, Stand " + Taler.format(purse.balance(player)));
        for (Component line : history(player)) {
            text = text.appendNewline().append(line);
        }
        player.sendMessage(text);
    }

    private List<Component> history(Player player) {
        long now = System.currentTimeMillis();
        return purse.bank().history(player.getUniqueId()).stream().<Component>map(entry ->
            Component.text(Taler.signed(entry.amount()), entry.amount() > 0 ? NamedTextColor.GREEN : NamedTextColor.GOLD)
                .append(Component.text("  " + entry.text(), NamedTextColor.WHITE))
                .append(gray("  " + Taler.ago(now - entry.time())))).toList();
    }

    // ------------------------------------------------------------------- Senden

    /** Alle außer dem Spieler selbst: zuerst, wer online ist, dann alle anderen mit Konto. */
    Map<UUID, String> receivers(Player player) {
        Map<UUID, String> receivers = new LinkedHashMap<>();
        Bukkit.getOnlinePlayers().forEach(online -> receivers.put(online.getUniqueId(), online.getName()));
        purse.bank().owners().forEach(receivers::putIfAbsent);
        receivers.remove(player.getUniqueId());
        return receivers;
    }

    private void openReceivers(Player player) {
        chooseReceiver(player, "Wer bekommt Taler?", this::open, (clicker, receiver) -> {
            Menu amounts = new Menu(Component.text("Wie viele Taler?", NamedTextColor.DARK_RED), 3);
            showAmount(amounts, clicker, receiver.getKey(), receiver.getValue(), head(receiver.getKey()), FIRST_AMOUNT);
            amounts.open(clicker);
        });
    }

    /** Zeigt die Köpfe aller, die ein Konto haben, auch wenn sie offline sind. */
    void chooseReceiver(Player player, String title, Consumer<Player> back, BiConsumer<Player, Map.Entry<UUID, String>> chosen) {
        Map<UUID, String> receivers = receivers(player);
        if (receivers.isEmpty()) {
            player.closeInventory();
            Purse.tell(player, "Außer dir hat noch niemand ein Konto.");
            return;
        }
        int rows = Math.min(MAX_HEADS, receivers.size() + 8) / 9 + 1;
        Menu menu = new Menu(Component.text(title, NamedTextColor.DARK_RED), rows);
        int slot = 0;
        for (var receiver : receivers.entrySet()) {
            if (slot == MAX_HEADS) {
                break;
            }
            boolean online = Bukkit.getPlayer(receiver.getKey()) != null;
            menu.button(slot++, head(receiver.getKey()), Component.text(receiver.getValue(), NamedTextColor.GOLD),
                List.of(online ? Component.text("Ist gerade da", NamedTextColor.GREEN)
                    : gray("Nicht da, bekommt sie trotzdem")), false, clicker -> chosen.accept(clicker, receiver));
        }
        back(menu, rows * 9 - 5, back);
        menu.open(player);
    }

    private void showAmount(Menu menu, Player player, UUID to, String name, ItemStack head,
                            long wanted) {
        long balance = purse.balance(player);
        long amount = Math.clamp(wanted, 1, Math.max(1, balance));
        menu.button(4, head.clone(), Component.text(Taler.format(amount) + " an " + name, NamedTextColor.GOLD),
            List.of(gray("Du hast " + Taler.format(balance))), false, clicker -> { });
        int[] steps = {-100, -10, -1, 1, 10, 100};
        int[] slots = {9, 10, 11, 15, 16, 17};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            menu.button(slots[i], new ItemStack(step > 0 ? Material.LIME_DYE : Material.RED_DYE, step % 100 == 0 ? 3 : step % 10 == 0 ? 2 : 1),
                Component.text(step > 0 ? "+" + step : "" + step, step > 0 ? NamedTextColor.GREEN : NamedTextColor.RED),
                List.of(), false, clicker -> showAmount(menu, clicker, to, name, head, amount + step));
        }
        menu.button(13, new ItemStack(Material.LIME_CONCRETE), Component.text(Taler.format(amount) + " senden", NamedTextColor.GREEN),
            List.of(gray(balance < amount ? "So viel hast du gerade nicht" : "Danach hast du noch " + Taler.format(balance - amount))),
            true, clicker -> {
                clicker.closeInventory();
                purse.send(clicker, to, name, amount);
            });
        back(menu, 22, this::openReceivers);
    }

    static void back(Menu menu, int slot, Consumer<Player> action) {
        menu.button(slot, new ItemStack(Material.ARROW), Component.text("Zurück", NamedTextColor.YELLOW), List.of(), false, action);
    }

    static ItemStack head(UUID id) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        head.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(Bukkit.getOfflinePlayer(id).getPlayerProfile()));
        return head;
    }

    /** Bricht lange Texte um. */
    static List<Component> lines(String text, NamedTextColor color) {
        return ShopRules.wrap(text).stream().<Component>map(line -> Component.text(line, color)).toList();
    }

    static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }
}
