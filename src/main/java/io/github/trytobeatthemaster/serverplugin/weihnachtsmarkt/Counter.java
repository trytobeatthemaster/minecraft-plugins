package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt.Prices.Quote;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Der Verkauf an den Buden: erster Klick nennt den Preis, zweiter kauft, jeder weitere kauft noch eins. Schleichen und
 * Klick feilscht, mit leeren Bechern in der Hand gibt es Pfand zurück.
 */
final class Counter {

    /**
     * Wer die Taste gedrückt hält, klickt alle 200 ms und soll nichts kaufen. Hier kommt das bis zu 100 ms ungenau an.
     * Die Ticks zählen, wenn der Server hängt, die Zeit, wenn er danach aufholt.
     */
    private static final long HOLD_MILLIS = 300;
    private static final int HOLD_TICKS = 6;
    private static final long OFFER_MILLIS = 5_000;
    /** So oft erklärt eine Bude höchstens im Chat ihren Preis oder bedankt sich. */
    private static final long REPEAT_MILLIS = 60_000;
    private static final int PAID_PER_FREE = 9;

    /** rushed: wie oft hintereinander zu schnell geklickt wurde. */
    private record Click(long time, int tick, int rushed) {
    }

    /** Der genannte Preis gilt bis zum Kauf, auch wenn er inzwischen steigt. */
    private record Offer(Goods goods, long price, boolean free, boolean haggled, long time) {
        long withDeposit() {
            return price + goods.deposit();
        }
    }

    private final Purse purse;
    private final Predicate<Player> playing;
    private final Treats treats;
    private final Prices prices;
    private final NamespacedKey stampsKey;
    private final NamespacedKey hagglingKey;
    private final Map<UUID, Click> lastClicks = new HashMap<>();
    private final Map<UUID, Offer> offers = new HashMap<>();
    /** Wann welche Bude zuletzt etwas dazu im Chat gesagt hat. */
    private final Map<UUID, Map<Goods, Long>> explained = new HashMap<>();
    private final Map<UUID, Map<Goods, Long>> thanked = new HashMap<>();

    Counter(Plugin plugin, Purse purse, Predicate<Player> playing, Treats treats, Prices prices) {
        this.purse = purse;
        this.playing = playing;
        this.treats = treats;
        this.prices = prices;
        stampsKey = Maps.key(plugin, "markt_stempel");
        hagglingKey = new NamespacedKey(plugin, "markt_feilschen");
    }

    void click(Player player, Goods goods) {
        long now = System.currentTimeMillis();
        Click last = lastClicks.get(player.getUniqueId());
        int tick = Bukkit.getCurrentTick();
        int rushed = last != null && (now - last.time() < HOLD_MILLIS || tick - last.tick() < HOLD_TICKS) ? last.rushed() + 1 : 0;
        lastClicks.put(player.getUniqueId(), new Click(now, tick, rushed));
        if (rushed > 0) {
            if (rushed > 1 && offers.containsKey(player.getUniqueId())) {
                player.sendActionBar(Component.text("Nicht so hastig! Kurz loslassen, dann kauft ein Klick", NamedTextColor.YELLOW));
            }
            return;
        }
        Offer offer = offers.remove(player.getUniqueId());
        if (playing.test(player)) {
            Treats.say(player, goods.stallName(), Sayings.PLAYING);
            return;
        }
        if (Purse.isResting(player)) {
            Treats.say(player, goods.stallName(), Sayings.CREATIVE);
            return;
        }
        if (purse.isClosed()) {
            Treats.say(player, goods.stallName(), Sayings.CLOSED);
            return;
        }
        if (returnMugs(player, goods)) {
            return;
        }
        if (player.isSneaking()) {
            haggle(player, goods, now);
        } else if (offer != null && offer.goods() == goods && now - offer.time() <= OFFER_MILLIS) {
            sell(player, offer, now);
        } else {
            offer(player, goods, now);
        }
    }

    void forget(Player player) {
        lastClicks.remove(player.getUniqueId());
        offers.remove(player.getUniqueId());
        explained.remove(player.getUniqueId());
        thanked.remove(player.getUniqueId());
    }

    // ------------------------------------------------------------------ Verkaufen

    private Offer price(Player player, Goods goods, Quote quote, long now) {
        Haggling haggling = haggling(player);
        boolean free = isFree(player, goods);
        boolean haggled = !free && haggling.isOpen(goods);
        long price = free ? 0 : haggled
            ? prices.haggle(player.getUniqueId(), goods).apply(quote.total(), prices.highest(goods)) : quote.total();
        return new Offer(goods, price, free, haggled, now);
    }

    private void offer(Player player, Goods goods, long now) {
        Quote quote = prices.quote(goods);
        Offer offer = price(player, goods, quote, now);
        offers.put(player.getUniqueId(), offer);

        boolean poor = purse.balance(player) < offer.withDeposit();
        if (isDue(explained, player, goods, now)) {
            Treats.say(player, goods.stallName(), Taler.format(offer.withDeposit()) + parts(offer, quote) + ". "
                + (poor ? Sayings.TOO_POOR : offer.haggled() ? "Wie besprochen." : Sayings.excuse(goods)));
        }
        if (poor) {
            purse.explainEarning(player, offer.withDeposit());
        }
        player.sendActionBar(Component.text(goods.title() + ": " + Taler.format(offer.withDeposit()), NamedTextColor.GOLD)
            .append(Component.text(poor ? "   Du hast " + Taler.format(purse.balance(player))
                : player.isSneaking() ? "   Klick ohne Schleichen kauft" : "   Nochmal klicken kauft",
                poor ? NamedTextColor.YELLOW : NamedTextColor.GREEN)));
        player.playSound(player, Sound.ENTITY_VILLAGER_TRADE, SoundCategory.NEUTRAL, 0.6f, 1);
    }

    /** Merkt sich nebenbei, dass jetzt etwas gesagt wird. */
    private static boolean isDue(Map<UUID, Map<Goods, Long>> said, Player player, Goods goods, long now) {
        Map<Goods, Long> times = said.computeIfAbsent(player.getUniqueId(), id -> new EnumMap<>(Goods.class));
        if (now - times.getOrDefault(goods, 0L) <= REPEAT_MILLIS) {
            return false;
        }
        times.put(goods, now);
        return true;
    }

    /** Etwa ", davon 3 Pfand und 2 Standmiete". */
    private static String parts(Offer offer, Quote quote) {
        if (offer.free()) {
            return ", nur das Pfand. Der hier geht auf die Stempelkarte";
        }
        List<String> parts = new ArrayList<>();
        if (offer.goods().deposit() > 0) {
            parts.add(offer.goods().deposit() + " Pfand");
        }
        if (!offer.haggled() && quote.rent() > 0) {
            parts.add(quote.rent() + " Standmiete");
        }
        if (!offer.haggled() && quote.crowd() > 0) {
            parts.add(quote.crowd() + " wegen Andrang");
        }
        if (parts.isEmpty()) {
            return "";
        }
        String last = parts.removeLast();
        return ", davon " + (parts.isEmpty() ? "" : String.join(", ", parts) + " und ") + last;
    }

    private void sell(Player player, Offer offer, long now) {
        Goods goods = offer.goods();
        if (!purse.pay(player, offer.withDeposit(), goods.title())) {
            return;
        }
        prices.sold(goods);
        if (offer.haggled()) {
            save(player, haggling(player).redeem(goods));
        }
        boolean stamped = goods == Goods.GLUEHWEIN && !offer.free();
        if (goods == Goods.GLUEHWEIN) {
            setStamps(player, offer.free() ? 0 : stamps(player) + 1);
        }
        boolean fits = Items.give(player, treats.item(goods));
        // Das Konto ist gleich auf der Platte, die Ware sonst erst Minuten später
        player.saveData();
        boolean due = isDue(thanked, player, goods, now);
        if (!fits) {
            Treats.say(player, goods.stallName(), Sayings.POCKETS_FULL);
        } else if (stamped && isFree(player, goods)) {
            Treats.say(player, goods.stallName(), Sayings.CARD_FULL);
        } else if (due) {
            Treats.say(player, goods.stallName(), Sayings.thanks(goods));
        }
        player.playSound(player, Sound.ENTITY_VILLAGER_YES, SoundCategory.NEUTRAL, 0.8f, 1);

        // Wer noch eins will, soll dafür nicht wieder zweimal klicken
        Offer next = price(player, goods, prices.quote(goods), now);
        boolean affordable = purse.balance(player) >= next.withDeposit();
        if (affordable) {
            offers.put(player.getUniqueId(), next);
        }
        player.sendActionBar(Component.text(Taler.signed(-offer.withDeposit()), NamedTextColor.GOLD)
            .append(Component.text("   Stand: " + Taler.format(purse.balance(player))
                + (stamped ? "   Stempel " + stamps(player) + " von " + PAID_PER_FREE : ""), NamedTextColor.GRAY))
            .append(Component.text(affordable ? "   Noch eins: Klick, " + Taler.format(next.withDeposit()) : "", NamedTextColor.GREEN)));
    }

    // --------------------------------------------------------------- Stempelkarte

    private boolean isFree(Player player, Goods goods) {
        return goods == Goods.GLUEHWEIN && stamps(player) >= PAID_PER_FREE;
    }

    private int stamps(Player player) {
        return player.getPersistentDataContainer().getOrDefault(stampsKey, PersistentDataType.INTEGER, 0);
    }

    private void setStamps(Player player, int stamps) {
        player.getPersistentDataContainer().set(stampsKey, PersistentDataType.INTEGER, stamps);
    }

    // ----------------------------------------------------------------------- Pfand

    /** Ein leerer Becher in der Hand genügt, dann nimmt der Verkäufer gleich alle aus dem Inventar. */
    private boolean returnMugs(Player player, Goods goods) {
        PlayerInventory inventory = player.getInventory();
        if (treats.deposit(inventory.getItemInMainHand()) == 0) {
            return false;
        }
        long deposit = 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            long worth = item == null ? 0 : treats.deposit(item);
            if (worth > 0) {
                inventory.setItem(slot, null);
                deposit += worth;
            }
        }
        // Das Pfand ist gleich auf der Platte. Die Becher auch, sonst gäbe es sie nach einem Absturz noch einmal
        player.saveData();
        purse.refund(player, deposit, "Becherpfand");
        Treats.say(player, goods.stallName(), Sayings.deposit(Taler.format(deposit)));
        return true;
    }

    // -------------------------------------------------------------------- Feilschen

    private void haggle(Player player, Goods goods, long now) {
        Haggling haggling = haggling(player);
        if (isFree(player, goods)) {
            Treats.say(player, goods.stallName(), Sayings.CHEAPER_THAN_FREE);
        } else if (haggling.isDone(goods)) {
            Treats.say(player, goods.stallName(), Sayings.HAGGLED_TODAY);
        } else {
            save(player, haggling.begin(goods));
            Treats.say(player, goods.stallName(), Sayings.haggled(prices.haggle(player.getUniqueId(), goods)));
            // Der neue Preis wird gleich wieder erklärt
            explained.remove(player.getUniqueId());
        }
        offer(player, goods, now);
    }

    /** Wo der Spieler an diesem Tag gefeilscht hat und wo er damit schon gekauft hat, je Bude ein Bit. */
    private record Haggling(long day, long done, long redeemed) {

        boolean isDone(Goods goods) {
            return (done & bit(goods)) != 0;
        }

        /** Das Ergebnis gilt nur für den nächsten Kauf an dieser Bude. */
        boolean isOpen(Goods goods) {
            return isDone(goods) && (redeemed & bit(goods)) == 0;
        }

        Haggling begin(Goods goods) {
            return new Haggling(day, done | bit(goods), redeemed);
        }

        Haggling redeem(Goods goods) {
            return new Haggling(day, done, redeemed | bit(goods));
        }

        private static long bit(Goods goods) {
            return 1L << goods.ordinal();
        }
    }

    private Haggling haggling(Player player) {
        long[] saved = player.getPersistentDataContainer().get(hagglingKey, PersistentDataType.LONG_ARRAY);
        return saved != null && saved.length == 3 && saved[0] == prices.today()
            ? new Haggling(saved[0], saved[1], saved[2]) : new Haggling(prices.today(), 0, 0);
    }

    private void save(Player player, Haggling haggling) {
        player.getPersistentDataContainer().set(hagglingKey, PersistentDataType.LONG_ARRAY,
            new long[] {haggling.day(), haggling.done(), haggling.redeemed()});
    }
}
