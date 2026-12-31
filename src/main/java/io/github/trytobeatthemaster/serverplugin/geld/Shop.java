package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.weihnachten.PlanStore;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Der Laden: Baupläne, Schmuck, Geschenke und Spaß für alle. Vor jedem Kauf wird einmal nachgefragt. */
public final class Shop implements Listener {

    private static final int MUCH_GOLD = 50;
    private static final String TEXT = "text";
    private static final String RECEIVER = "an";

    private final Purse purse;
    private final PurseMenu account;
    private final PlanStore plans;
    private final Predicate<Player> playing;
    private final GiftPost post;
    private final Fun fun;
    private final Key giftKey;
    private final Key crierKey;

    public Shop(JavaPlugin plugin, GeldModule geld, PlanStore plans, Predicate<Player> playing) {
        purse = geld.purse();
        account = geld.menu();
        this.plans = plans;
        this.playing = playing;
        post = new GiftPost(plugin, purse, playing);
        fun = new Fun(plugin, purse, playing);
        giftKey = new NamespacedKey(plugin, "geschenk_senden");
        crierKey = new NamespacedKey(plugin, "durchsage");
        account.onShop(this::open);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getCommand("laden").setExecutor((sender, command, label, args) -> {
            if (sender instanceof Player player) {
                open(player);
            } else {
                sender.sendMessage(Component.text("Das geht nur im Spiel."));
            }
            return true;
        });
    }

    private void open(Player player) {
        if (playing.test(player)) {
            Purse.tell(player, "Der Laden wartet, bis dein Spiel vorbei ist.");
            return;
        }
        Component refusal = purse.refusal(player);
        if (refusal != null) {
            player.closeInventory();
            player.sendMessage(refusal);
            return;
        }
        Menu menu = menu("Laden", 3);
        balance(menu, player);
        menu.button(10, new ItemStack(Material.FILLED_MAP), Component.text("Baupläne", NamedTextColor.GOLD),
            List.of(PurseMenu.gray("Weihnachtsbauten für jeden Platz,"), PurseMenu.gray("Villager bauen sie vor deinen Augen auf")),
            false, this::openPlans);
        menu.button(11, new ItemStack(Material.RED_BANNER), Component.text("Schmuck und Raketen", NamedTextColor.LIGHT_PURPLE),
            List.of(PurseMenu.gray("Schön, und schön teuer")), false, this::openDecorations);
        offer(menu, 12, player, new ItemStack(Material.RED_BUNDLE), "Geschenk verschicken", GiftPost.PRICE,
            "Büttenpapier, von Hand geschöpft. Leider mit zwei linken.",
            "Nimm es in die Hand. Es kommt auch bei Leuten an, die gerade nicht da sind.", GiftPost.handProblem(player),
            this::chooseReceiver);
        offer(menu, 14, player, new ItemStack(Material.SNOWBALL), "Schneefall", Fun.SNOW_PRICE,
            "Jede Flocke einzeln gefaltet.", Fun.SNOW_MINUTES + " Minuten für alle in deiner Welt, auch in der Wüste",
            fun.snowProblem(player), clicker -> confirm(clicker, new ItemStack(Material.SNOWBALL), "Schneefall", Fun.SNOW_PRICE,
                this::open, buyer -> {
                    buyer.closeInventory();
                    fun.buySnow(buyer);
                }));
        offer(menu, 15, player, new ItemStack(Material.BELL), "Durchsage", Fun.CRIER_PRICE,
            "Seine Stimme ist versichert. Teuer versichert.", "Der Marktschreier ruft deinen Text in den Chat",
            fun.crierProblem(), this::askAnnouncement);
        PurseMenu.back(menu, 22, account::open);
        menu.open(player);
    }

    // ------------------------------------------------------------------- Baupläne

    private void openPlans(Player player) {
        List<PlanStore.Offer> offers = plans.offers();
        if (offers == null) {
            player.closeInventory();
            Purse.tell(player, "Die Pläne werden noch gezeichnet. Schau in ein paar Sekunden noch einmal vorbei.");
            return;
        }
        Menu menu = menu("Baupläne", 3);
        balance(menu, player);
        int slot = 9;
        for (PlanStore.Offer plan : offers.stream().sorted(Comparator.comparingLong(Shop::price)).toList()) {
            long price = price(plan);
            List<UUID> unused = plans.unused(player, plan.id());
            List<Component> lore = new ArrayList<>(List.of(
                PurseMenu.gray(plan.width() + " x " + plan.depth() + " Blöcke Platz, " + plan.height() + " hoch"),
                PurseMenu.gray("rund " + Taler.number(Math.round(plan.blocks() / 50.0) * 50) + " Blöcke, Kisten sind leer"),
                Component.empty()));
            if (plan.id().equals(PlanStore.MARKET)) {
                lore.add(2, PurseMenu.gray("Nur Kulisse, ohne Verkäufer"));
            }
            Consumer<Player> action;
            if (unused.isEmpty()) {
                lore.addAll(price(player, price));
                if (plan.goldBlocks() >= MUCH_GOLD) {
                    lore.add(PurseMenu.gray("Da steckt echtes Gold drin, daher der Preis"));
                }
                action = clicker -> confirm(clicker, new ItemStack(Material.FILLED_MAP), "Bauplan: " + plan.title(), price,
                    this::openPlans, buyer -> buyPlan(buyer, plan, price));
            } else {
                lore.add(Component.text("Schon bezahlt, noch nicht gebaut", NamedTextColor.GREEN));
                lore.add(PurseMenu.gray("Klick: Plan noch einmal bekommen"));
                action = clicker -> handOut(clicker, unused);
            }
            menu.button(slot, new ItemStack(icon(plan.id())), Component.text(plan.title(), NamedTextColor.GOLD), lore,
                !unused.isEmpty(), action);
            slot++;
        }
        PurseMenu.back(menu, 26, this::open);
        menu.open(player);
    }

    private static long price(PlanStore.Offer plan) {
        return ShopRules.planPrice(plan.blocks(), plan.goldBlocks());
    }

    private void buyPlan(Player buyer, PlanStore.Offer plan, long price) {
        buyer.closeInventory();
        if (!purse.pay(buyer, price, "Bauplan: " + plan.title())) {
            return;
        }
        if (!plans.sell(buyer, plan.id())) {
            purse.refund(buyer, price, "Bauplan: " + plan.title());
            Purse.tell(buyer, "Der Verkäufer findet den Plan nicht. Du hast dein Geld zurück.");
            return;
        }
        // Bei vollem Inventar liegt der Plan im Laden bereit
        handOver(buyer, plans.unused(buyer, plan.id()));
    }

    /** Der Plan steht im Laden, bis er gebaut ist. Verlieren kann man also nur das Papier. */
    private void handOut(Player player, List<UUID> unused) {
        player.closeInventory();
        for (UUID serial : unused) {
            if (!plans.carries(player, serial)) {
                plans.give(player, serial);
                break;
            }
        }
        handOver(player, unused);
    }

    private void handOver(Player player, List<UUID> unused) {
        Purse.tell(player, unused.stream().anyMatch(serial -> plans.carries(player, serial))
            ? "Nimm den Plan in die Hand und schau auf den Boden: Der Umriss zeigt den Platz. Rechtsklick, und es geht los."
            : "Dein Inventar ist voll. Der Plan liegt unter Baupläne für dich bereit, sobald du Platz hast.");
    }

    private static Material icon(String id) {
        return switch (id) {
            case PlanStore.MARKET -> Material.LANTERN;
            case "riesenbaum" -> Material.SPRUCE_SAPLING;
            case "werkstatt" -> Material.CRAFTING_TABLE;
            case "lebkuchenhaus" -> Material.COOKIE;
            case "schlitten" -> Material.GOLDEN_CARROT;
            case "riesenschneemann" -> Material.CARVED_PUMPKIN;
            case "schneekugel" -> Material.GLASS;
            case "eisbahn" -> Material.ICE;
            case "eispalast" -> Material.BLUE_ICE;
            case "krippe" -> Material.HAY_BLOCK;
            case "nussknacker" -> Material.IRON_SWORD;
            case "geschenkeberg" -> Material.RED_WOOL;
            default -> Material.FILLED_MAP;
        };
    }

    // --------------------------------------------------------------------- Schmuck

    private void openDecorations(Player player) {
        Menu menu = menu("Schmuck und Raketen", 3);
        balance(menu, player);
        int slot = 10;
        for (Decoration decoration : Decoration.values()) {
            offer(menu, slot++, player, decoration.items(player).getFirst(), decoration.title(), decoration.price(),
                decoration.excuse(), null, null, clicker -> confirm(clicker, decoration.items(clicker).getFirst(),
                    decoration.title(), decoration.price(), this::openDecorations, buyer -> buyDecoration(buyer, decoration)));
        }
        PurseMenu.back(menu, 22, this::open);
        menu.open(player);
    }

    private void buyDecoration(Player buyer, Decoration decoration) {
        List<ItemStack> items = decoration.items(buyer);
        if (Stream.of(buyer.getInventory().getStorageContents()).filter(Objects::isNull).count() < items.size()) {
            buyer.closeInventory();
            Purse.tell(buyer, "Dein Inventar ist zu voll dafür. Mach erst Platz, du hast nichts bezahlt.");
            return;
        }
        if (purse.pay(buyer, decoration.price(), decoration.title())) {
            items.forEach(item -> Items.give(buyer, item));
            // Das Konto ist gleich auf der Platte, die Ware sonst erst Minuten später
            buyer.saveData();
            openDecorations(buyer);
        }
    }

    // ---------------------------------------------------------- Geschenk und Durchsage

    private void chooseReceiver(Player player) {
        if (!purse.canPay(player, GiftPost.PRICE)) {
            return;
        }
        account.chooseReceiver(player, "Wer bekommt das Geschenk?", this::open, (clicker, receiver) -> {
            clicker.closeInventory();
            String problem = post.prepare(clicker, receiver.getKey(), receiver.getValue());
            if (problem != null) {
                Purse.tell(clicker, problem);
                return;
            }
            ask(clicker, "Geschenk für " + receiver.getValue(),
                List.of(DialogBody.item(clicker.getInventory().getItemInMainHand()).build()), "Nachricht, wenn du magst",
                "Verschicken für " + Taler.format(GiftPost.PRICE), giftKey, "{" + RECEIVER + ":\"" + receiver.getKey() + "\"}");
        });
    }

    private void askAnnouncement(Player player) {
        player.closeInventory();
        String problem = fun.crierProblem();
        if (problem != null) {
            Purse.tell(player, problem);
            return;
        }
        if (!purse.canPay(player, Fun.CRIER_PRICE)) {
            return;
        }
        ask(player, "Durchsage", List.of(DialogBody.plainMessage(Component.text("Der Marktschreier ruft es allen zu und nennt deinen Namen."))),
            "Dein Text", "Ausrufen für " + Taler.format(Fun.CRIER_PRICE), crierKey, "{}");
    }

    private static void ask(Player player, String title, List<? extends DialogBody> body, String label, String confirm, Key key,
                            String payload) {
        ActionButton yes = ActionButton.builder(Component.text(confirm, NamedTextColor.GREEN)).width(200)
            .action(DialogAction.customClick(key, BinaryTagHolder.binaryTagHolder(payload))).build();
        ActionButton no = ActionButton.builder(Component.text("Abbrechen")).width(100).build();
        player.showDialog(Dialog.create(factory -> factory.empty()
            .base(DialogBase.builder(Component.text(title, NamedTextColor.GOLD)).pause(false).body(body)
                .inputs(List.of(DialogInput.text(TEXT, Component.text(label)).maxLength(ShopRules.MAX_TEXT).width(300).build())).build())
            .type(DialogType.confirmation(yes, no))));
    }

    /**
     * Antwort aus einem Dialog. Der feste Schlüssel gilt auch nach dem Neuladen noch. Was hier ankommt, schickt der
     * Client, deshalb zählt für Preis, Gegenstand und Empfänger nur, was der Server selbst weiß.
     */
    @EventHandler
    public void onAnswer(PlayerCustomClickEvent event) {
        boolean gift = event.getIdentifier().equals(giftKey);
        if (!gift && !event.getIdentifier().equals(crierKey)
            || !(event.getCommonConnection() instanceof PlayerGameConnection connection) || event.getDialogResponseView() == null) {
            return;
        }
        Player player = connection.getPlayer();
        if (playing.test(player) || player.isDead()) {
            Purse.tell(player, "Das geht gerade nicht. Du hast nichts bezahlt.");
            return;
        }
        String typed = event.getDialogResponseView().getText(TEXT);
        String text = ShopRules.clean(typed == null ? "" : typed);
        if (!gift) {
            fun.buyAnnouncement(player, text);
            return;
        }
        String receiver = event.getDialogResponseView().getText(RECEIVER);
        account.receivers(player).entrySet().stream().filter(entry -> entry.getKey().toString().equals(receiver)).findFirst()
            .ifPresent(entry -> post.send(player, entry.getKey(), entry.getValue(), text));
    }

    // ---------------------------------------------------------------------- Helfer

    private static Menu menu(String title, int rows) {
        return new Menu(Component.text(title, NamedTextColor.DARK_RED), rows);
    }

    private void balance(Menu menu, Player player) {
        menu.button(4, new ItemStack(Material.SUNFLOWER), Component.text(Taler.format(purse.balance(player)), NamedTextColor.GOLD),
            List.of(PurseMenu.gray("So viel hast du")), true, clicker -> { });
    }

    private List<Component> price(Player player, long price) {
        List<Component> lines = new ArrayList<>(List.of(Component.text("Preis: " + Taler.format(price), NamedTextColor.GOLD)));
        long missing = price - purse.balance(player);
        if (missing > 0) {
            lines.add(Component.text("Dir fehlen noch " + Taler.format(missing), NamedTextColor.RED));
        }
        return lines;
    }

    /** note und problem dürfen fehlen. problem: warum es das gerade nicht gibt. */
    private void offer(Menu menu, int slot, Player player, ItemStack icon, String title, long price, String excuse, String note,
                       String problem, Consumer<Player> action) {
        List<Component> lore = new ArrayList<>();
        if (note != null) {
            lore.addAll(PurseMenu.lines(note, NamedTextColor.GRAY));
        }
        lore.addAll(PurseMenu.lines("„" + excuse + "“", NamedTextColor.DARK_AQUA));
        lore.add(Component.empty());
        lore.addAll(price(player, price));
        if (problem != null) {
            lore.addAll(PurseMenu.lines(problem, NamedTextColor.RED));
        }
        // Solange etwas dagegen spricht, sieht der Klick nur nach, ob es inzwischen geht
        menu.button(slot, icon, Component.text(title, NamedTextColor.GOLD), lore, false, problem == null ? action : this::open);
    }

    /** Die Antworten liegen, wo in keinem Menü davor ein Angebot liegt. */
    private void confirm(Player player, ItemStack icon, String title, long price, Consumer<Player> back, Consumer<Player> buy) {
        if (!purse.canPay(player, price)) {
            return;
        }
        Menu menu = menu("Wirklich kaufen?", 3);
        menu.button(4, icon, Component.text(title, NamedTextColor.GOLD), price(player, price), false, clicker -> { });
        menu.button(21, new ItemStack(Material.LIME_CONCRETE), Component.text("Kaufen für " + Taler.format(price), NamedTextColor.GREEN),
            List.of(PurseMenu.gray("Danach hast du noch " + Taler.format(purse.balance(player) - price))), true, buy);
        menu.button(23, new ItemStack(Material.RED_CONCRETE), Component.text("Lieber nicht", NamedTextColor.RED), List.of(), false, back);
        menu.open(player);
    }
}
