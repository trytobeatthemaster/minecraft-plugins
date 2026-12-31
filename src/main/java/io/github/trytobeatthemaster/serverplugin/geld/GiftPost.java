package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.geld.GiftStore.Parcel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** Verpackt den Gegenstand in der Hand und bringt ihn einem Mitspieler, sobald der da ist und Platz hat. */
final class GiftPost implements Listener {

    static final long PRICE = 20;
    private static final String ELSEWHERE = "Geschenke gehen nur in der Survival-Welt auf die Reise.";
    private static final int MOST = 27;
    private static final int ROUND_TICKS = 60;
    private static final List<Material> WRAPPINGS = List.of(Material.RED_BUNDLE, Material.GREEN_BUNDLE, Material.WHITE_BUNDLE);

    private final JavaPlugin plugin;
    private final Purse purse;
    private final Predicate<Player> playing;
    /** Sonst ließen sich Sachen aus anderen Welten herüberschicken. */
    private final SurvivalWorld survival;
    private final GiftStore store;
    /** Was die Spieler in der Vorschau gesehen haben. Nur genau das wird verschickt. */
    private final Map<UUID, ItemStack> shown = new HashMap<>();
    /** Wer schon weiß, dass sein Inventar voll ist. */
    private final Set<UUID> reminded = new HashSet<>();

    GiftPost(JavaPlugin plugin, Purse purse, Predicate<Player> playing) {
        this.plugin = plugin;
        this.purse = purse;
        this.playing = playing;
        survival = SurvivalWorld.load(plugin.getConfig());
        store = new GiftStore(plugin.getDataFolder().toPath().resolve("geschenke"), plugin.getLogger());
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> List.copyOf(Bukkit.getOnlinePlayers()).forEach(this::deliver),
            ROUND_TICKS, ROUND_TICKS);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        shown.remove(event.getPlayer().getUniqueId());
        reminded.remove(event.getPlayer().getUniqueId());
    }

    // --------------------------------------------------------------- Verschicken

    /** Warum das nicht geht, oder null. Merkt sich sonst den Gegenstand für {@link #send}. */
    String prepare(Player from, UUID to, String name) {
        if (!survival.isRealPlay(from)) {
            return Purse.isResting(from) ? Purse.RESTING : ELSEWHERE;
        }
        ItemStack item = from.getInventory().getItemInMainHand();
        if (item.isEmpty()) {
            return "Nimm zuerst in die Hand, was du verschenken willst.";
        }
        if (store.of(to).size() >= MOST) {
            return name + " hat schon so viele ungeöffnete Geschenke. Warte, bis welche ausgepackt sind.";
        }
        shown.put(from.getUniqueId(), item.clone());
        return null;
    }

    void send(Player from, UUID to, String name, String text) {
        ItemStack item = shown.remove(from.getUniqueId());
        if (!survival.isRealPlay(from)) {
            Purse.tell(from, Purse.isResting(from) ? Purse.RESTING : ELSEWHERE);
            return;
        }
        if (item == null || !item.equals(from.getInventory().getItemInMainHand())) {
            Purse.tell(from, "Du hast inzwischen etwas anderes in der Hand. Es wurde nichts verschickt.");
            return;
        }
        Parcel parcel = new Parcel(to, from.getName(), text, item.serializeAsBytes());
        if (!purse.pay(from, PRICE, "Geschenk an " + name)) {
            return;
        }
        if (!store.add(parcel)) {
            purse.refund(from, PRICE, "Geschenk an " + name);
            Purse.tell(from, "Die Post streikt gerade. Du behältst alles.");
            return;
        }
        from.getInventory().setItemInMainHand(null);
        // Sonst wäre der Gegenstand nach einem Absturz wieder da und trotzdem verschenkt
        from.saveData();
        Player receiver = Bukkit.getPlayer(to);
        Purse.tell(from, receiver != null ? "Dein Geschenk ist unterwegs zu " + name + "."
            : name + " ist nicht da und bekommt dein Geschenk beim nächsten Besuch.");
    }

    // ----------------------------------------------------------------- Zustellen

    private void deliver(Player player) {
        Map<Path, Parcel> waiting = store.of(player.getUniqueId());
        if (waiting.isEmpty() || playing.test(player) || player.isDead() || !survival.isRealPlay(player)) {
            return;
        }
        List<Path> delivered = new ArrayList<>();
        for (var entry : waiting.entrySet()) {
            if (player.getInventory().firstEmpty() < 0) {
                if (reminded.add(player.getUniqueId())) {
                    Purse.tell(player, "Für dich liegt ein Geschenk von " + entry.getValue().from()
                        + " bereit. Es kommt, sobald ein Platz im Inventar frei ist.");
                }
                break;
            }
            try {
                player.getInventory().addItem(wrap(entry.getValue()));
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Geschenk nicht zustellbar, es bleibt liegen: " + entry.getKey(), e);
                store.setAside(entry.getKey());
                continue;
            }
            delivered.add(entry.getKey());
            String text = entry.getValue().text();
            player.sendMessage(Purse.info("Ein Geschenk von " + entry.getValue().from() + "! ")
                .append(Component.text(text.isEmpty() ? "" : "„" + text + "“ ", NamedTextColor.YELLOW))
                .append(PurseMenu.gray("Zum Auspacken in die Hand nehmen und Rechtsklick.")));
        }
        if (delivered.isEmpty()) {
            return;
        }
        // Erst die Spielerdaten, dann das Geschenk löschen: Nach einem Absturz lieber doppelt als weg
        player.saveData();
        delivered.forEach(store::remove);
        reminded.remove(player.getUniqueId());
        player.playSound(player, Sound.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, 0.6f, 1.6f);
        player.spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.2, 0), 20, 0.5, 0.6, 0.5);
    }

    /** Ein Bündel lässt sich ohne unser Zutun auspacken, auch wenn das Plugin einmal fehlt. */
    private static ItemStack wrap(Parcel parcel) {
        ItemStack gift = new ItemStack(WRAPPINGS.get(Math.floorMod(parcel.from().hashCode(), WRAPPINGS.size())));
        gift.editMeta(BundleMeta.class, meta -> {
            meta.displayName(Component.text("Geschenk von " + parcel.from(), NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            if (!parcel.text().isEmpty()) {
                lore.add(Component.text("„" + parcel.text() + "“", NamedTextColor.YELLOW));
            }
            lore.add(PurseMenu.gray("Rechtsklick zum Auspacken"));
            meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
            meta.setItems(List.of(ItemStack.deserializeBytes(parcel.item())));
        });
        return gift;
    }
}
