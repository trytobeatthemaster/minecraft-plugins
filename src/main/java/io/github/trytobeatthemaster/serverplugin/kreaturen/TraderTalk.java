package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.ChristmasModule.Place;
import io.papermc.paper.event.player.PlayerTradeEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Fahrender Händler "Balduin Beutel": grüßt, feilscht und kennt Gerüchte. */
final class TraderTalk implements Listener {

    private static final String NAME = "Balduin Beutel";
    private static final int GREET_RADIUS = 10;
    private static final int RUMOR_RANGE = 1500;
    /** So viele erzählte Orte merkt sich das Plugin je Spieler. */
    private static final int MAX_KNOWN = 200;

    private final Stage stage;
    private final Bubbles bubbles;
    private final Director director;
    private final Supplier<List<Place>> places;
    private final NamespacedKey knownKey;
    private final NamespacedKey haggledKey;
    private final Map<UUID, Set<UUID>> greeted = new HashMap<>();
    private final Map<UUID, Set<UUID>> customers = new HashMap<>();
    private final Set<UUID> thinking = new HashSet<>();

    TraderTalk(Stage stage, Bubbles bubbles, Director director, Supplier<List<Place>> places) {
        this.stage = stage;
        this.bubbles = bubbles;
        this.director = director;
        this.places = places;
        knownKey = new NamespacedKey(stage.plugin, "geruechte");
        haggledKey = new NamespacedKey(stage.plugin, "gefeilscht");
    }

    /** Jede Sekunde. */
    void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (stage.present(player) && stage.home(player.getWorld())) {
                player.getWorld().getNearbyEntitiesByType(WanderingTrader.class, player.getLocation(), GREET_RADIUS, Stage::real)
                    .forEach(trader -> greet(trader, player));
            }
        }
        if (Stage.now() % (60 * 20) < 20) {
            greeted.keySet().removeIf(id -> Bukkit.getEntity(id) == null);
            customers.keySet().removeIf(id -> Bukkit.getEntity(id) == null);
        }
    }

    private void greet(WanderingTrader trader, Player player) {
        if (trader.isTrading() || trader.isInvisible() || !trader.hasLineOfSight(player)
            || !greeted.computeIfAbsent(trader.getUniqueId(), id -> new HashSet<>()).add(player.getUniqueId())) {
            return;
        }
        director.assign(trader, Director.Duty.watch(player), 4 * 20, () -> { });
        for (int delay : new int[] {5, 15, 25}) {
            Bukkit.getScheduler().runTaskLater(stage.plugin, trader::swingMainHand, delay);
        }
        Stage.sound(trader.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.6f);
        bubbles.answer(trader, NAME, Line.TRADER_HELLO, player);
    }

    // --------------------------------------------------------------- Feilschen

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof WanderingTrader trader) || !Stage.real(trader)
            || !stage.home(trader.getWorld())) {
            return;
        }
        Player player = event.getPlayer();
        // Im Kreativmodus wird nicht gefeilscht, der Preis bliebe sonst gespeichert
        if (!player.isSneaking() || !stage.plays(player)) {
            applyPrice(trader, agreed(trader, player));
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND || trader.isTrading()) {
            return;
        }
        if (agreed(trader, player) != null) {
            bubbles.answer(trader, NAME, Line.TRADER_AGAIN, player);
            return;
        }
        if (!thinking.add(trader.getUniqueId())) {
            return;
        }
        director.assign(trader, Director.Duty.watch(player), 3 * 20, () -> { });
        Stage.particles(trader.getEyeLocation().add(0, 0.6, 0), Particle.SMOKE, 6, 0.15);
        Stage.sound(trader.getLocation(), Sound.ENTITY_WANDERING_TRADER_AMBIENT, 0.6f, 0.8f);
        Bukkit.getScheduler().runTaskLater(stage.plugin, () -> {
            thinking.remove(trader.getUniqueId());
            if (trader.isValid() && stage.plays(player) && player.getWorld() == trader.getWorld()) {
                settle(trader, player, Haggle.outcome(ThreadLocalRandom.current().nextDouble()));
            }
        }, 40);
    }

    private void settle(WanderingTrader trader, Player player, int outcome) {
        // Kostet ohnehin alles nur einen Smaragd, gibt es stattdessen einen zurück
        boolean refund = outcome < 0 && trader.getRecipes().stream().map(recipe -> recipe.getIngredients().getFirst())
            .noneMatch(price -> price.getType() == Material.EMERALD && price.getAmount() > 1);
        int change = refund ? 0 : outcome;
        List<String> deals = new ArrayList<>(deals(trader));
        deals.add(player.getUniqueId() + "=" + change);
        trader.getPersistentDataContainer().set(haggledKey, PersistentDataType.LIST.strings(), deals);
        bubbles.answer(trader, NAME, outcome < 0 ? Line.TRADER_CHEAPER : outcome == 0 ? Line.TRADER_SAME
            : Line.TRADER_DEARER, player);
        Stage.sound(trader.getLocation(), outcome < 0 ? Sound.ENTITY_WANDERING_TRADER_YES
            : Sound.ENTITY_WANDERING_TRADER_NO, 0.6f, 1);
        if (refund) {
            Presents.toss(trader.getEyeLocation(), player.getLocation(), new ItemStack(Material.EMERALD));
        }
        player.sendActionBar(refund ? Component.text("Balduin legt einen Smaragd drauf", NamedTextColor.GREEN)
            : change < 0 ? Component.text("Alles ab 2 Smaragden kostet dich 1 weniger", NamedTextColor.GREEN)
            : change == 0 ? Component.text("Der Preis bleibt, wie er ist", NamedTextColor.GRAY)
            : Component.text("Oh. Jetzt kostet alles 1 Smaragd mehr", NamedTextColor.RED));
    }

    private List<String> deals(WanderingTrader trader) {
        return trader.getPersistentDataContainer().getOrDefault(haggledKey, PersistentDataType.LIST.strings(), List.of());
    }

    /** Ausgehandelte Änderung, null wenn der Spieler hier noch nicht gefeilscht hat. */
    private Integer agreed(WanderingTrader trader, Player player) {
        String prefix = player.getUniqueId() + "=";
        return deals(trader).stream().filter(deal -> deal.startsWith(prefix))
            .map(deal -> Integer.valueOf(deal.substring(prefix.length()))).findFirst().orElse(null);
    }

    /** Vor jedem Öffnen neu, denn die Angebote teilen sich alle Spieler. */
    private static void applyPrice(WanderingTrader trader, Integer change) {
        if (trader.isTrading()) {
            return;
        }
        for (int i = 0; i < trader.getRecipeCount(); i++) {
            MerchantRecipe recipe = trader.getRecipe(i);
            if (recipe.getIngredients().getFirst().getType() == Material.EMERALD) {
                int wanted = change == null ? 0 : change;
                if (recipe.getSpecialPrice() != wanted) {
                    recipe.setSpecialPrice(wanted);
                    trader.setRecipe(i, recipe);
                }
            }
        }
    }

    // ---------------------------------------------------------------- Gerüchte

    @EventHandler(ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        if (!(event.getVillager() instanceof WanderingTrader trader) || !stage.plays(event.getPlayer())
            || !customers.computeIfAbsent(trader.getUniqueId(), id -> new HashSet<>()).add(event.getPlayer().getUniqueId())) {
            return;
        }
        gossip(trader, event.getPlayer());
    }

    private void gossip(WanderingTrader trader, Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        List<String> known = new ArrayList<>(data.getOrDefault(knownKey, PersistentDataType.LIST.strings(), List.of()));
        Location here = player.getLocation();
        Place place = Rumors.next(places.get(), Set.copyOf(known), here.getWorld().getName(), here.getX(), here.getZ(),
            RUMOR_RANGE).orElse(null);
        if (place == null) {
            bubbles.answer(trader, NAME, Line.TRADER_NO_RUMOR, player);
            return;
        }
        known.add(Rumors.key(place));
        data.set(knownKey, PersistentDataType.LIST.strings(),
            known.subList(Math.max(0, known.size() - MAX_KNOWN), known.size()));
        bubbles.answer(trader, NAME, Line.TRADER_RUMOR, player);
        Component tip = Layer.EVERYDAY.text(Rumors.describe(place, here.getX(), here.getZ()));
        player.sendActionBar(tip);
        // Beim Handeln verdeckt das Fenster die Zeile, deshalb auch zum Nachlesen
        player.sendMessage(Layer.EVERYDAY.title(NAME + ": ").append(tip));
    }
}
