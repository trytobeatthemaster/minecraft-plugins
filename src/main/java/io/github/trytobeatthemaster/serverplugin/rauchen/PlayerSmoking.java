package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Lightable;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Spieler nehmen Zigaretten aus der Schachtel, zünden sie an und ziehen daran. Bringt nichts außer Husten. */
final class PlayerSmoking implements Listener {

    private static final int HOLD = 8;
    private static final int EXHALE = 26;
    private static final int RING_EVERY = 9;
    private static final int FIRE_RANGE = 3;
    private static final int FRIEND_RANGE = 4;
    private static final int COUGH = 30;
    private static final int DIZZY = 7 * 20;
    /** Ein Klick auf den Boden kommt doppelt an, beim Halten kommt alle 4 Ticks einer. Alles davon ist ein Griff */
    private static final int SAME_GRIP = 8;

    /** Was nach einem Zug noch aus dem Mund kommt. */
    private record Breath(Player player, World world, int from, boolean rings, boolean cough) {
    }

    private final Plugin plugin;
    private final SmokeModule module;
    private final Cigarettes cigarettes;
    private final Predicate<Player> playing;
    private final Map<UUID, Habit> habits = new HashMap<>();
    private final Map<UUID, Cigarette> drawing = new HashMap<>();
    /** Letzter Klick seit dem Griff in die Schachtel */
    private final Map<UUID, Integer> grips = new HashMap<>();
    private final List<Breath> breaths = new ArrayList<>();

    PlayerSmoking(Plugin plugin, SmokeModule module, Cigarettes cigarettes, Predicate<Player> playing) {
        this.plugin = plugin;
        this.module = module;
        this.cigarettes = cigarettes;
        this.playing = playing;
    }

    // --------------------------------------------------- Schachtel und Feuer

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (!event.getAction().isRightClick() || item == null || event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        int packed = cigarettes.packed(item);
        boolean cold = cigarettes.draws(item) > 0 && !cigarettes.lit(item);
        if (packed == 0 && !cold) {
            return;
        }
        Player player = event.getPlayer();
        // Kisten, Türen und Knöpfe gehen vor
        Block block = event.getClickedBlock();
        if (block != null && !player.isSneaking() && block.getType().isInteractable() && !burns(block)
            && event.useInteractedBlock() != Event.Result.DENY) {
            return;
        }
        event.setCancelled(true);
        if (sameGrip(player)) {
            return;
        }
        if (playing.test(player)) {
            hint(player, "Während des Spiels wird nicht geraucht.");
        } else if (packed > 0) {
            open(player, event.getHand(), packed);
        } else {
            light(player, event.getHand(), item, block);
        }
    }

    private boolean sameGrip(Player player) {
        int now = Bukkit.getCurrentTick();
        // Wer weiter hält, verlängert den Griff
        return grips.computeIfPresent(player.getUniqueId(), (id, last) -> now - last > SAME_GRIP ? null : now) != null;
    }

    private void open(Player player, EquipmentSlot hand, int packed) {
        grips.put(player.getUniqueId(), Bukkit.getCurrentTick());
        // Erst die Schachtel, sonst landet die Zigarette in ihrem Platz
        player.getInventory().setItem(hand, packed > 1 ? cigarettes.pack(packed - 1) : ItemStack.empty());
        give(player, cigarettes.cigarette());
        player.swingHand(hand);
        hint(player, packed > 1 ? "Noch " + (packed - 1) + " in der Schachtel." : "Das war die letzte. Die Schachtel ist leer.");
    }

    private void light(Player player, EquipmentSlot hand, ItemStack item, Block clicked) {
        if (wet(player)) {
            hint(player, "Zu nass zum Anzünden.");
            return;
        }
        String fire = fire(player, clicked);
        if (fire == null) {
            hint(player, "Haste mal Feuer? Feuerzeug, Fackel, Lagerfeuer oder ein Raucher in der Nähe hilft.");
            return;
        }
        int draws = cigarettes.draws(item);
        ItemStack rest = item.clone();
        rest.subtract();
        player.getInventory().setItem(hand, cigarettes.cigarette(draws, true));
        if (!rest.isEmpty()) {
            give(player, rest);
        }
        player.swingHand(hand);
        Head head = Head.of(player);
        Smoke.strike(player.getWorld(), head);
        Smoke.flame(player.getWorld(), head.point(0, 0.05f, 0.5f));
        hint(player, fire);
    }

    private static void give(Player player, ItemStack item) {
        player.getInventory().addItem(item).values()
            .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
    }

    /** Woher das Feuer kommt, als Satz für den Spieler. Null, wenn keins da ist. */
    private String fire(Player player, Block clicked) {
        if (player.getInventory().contains(Material.FLINT_AND_STEEL) || player.getInventory().contains(Material.FIRE_CHARGE)
            || player.getInventory().getItemInOffHand().getType() == Material.FLINT_AND_STEEL) {
            return "Feuer aus der Tasche.";
        }
        Location here = player.getLocation();
        for (Player friend : here.getNearbyPlayers(FRIEND_RANGE, other -> !other.equals(player) && player.canSee(other)
            && other.getGameMode() != GameMode.SPECTATOR)) {
            if (cigarettes.lit(friend.getInventory().getItemInMainHand())
                || cigarettes.lit(friend.getInventory().getItemInOffHand())) {
                hint(friend, "Du gibst jemandem Feuer.");
                return friend.getName() + " gibt dir Feuer.";
            }
        }
        if (module.smokerNear(here, FRIEND_RANGE)) {
            return "Der Dorfbewohner gibt dir Feuer.";
        }
        if (torch(player.getInventory().getItemInMainHand()) || torch(player.getInventory().getItemInOffHand())
            || clicked != null && burns(clicked) || burnsNear(here)) {
            return "Vorsichtig an der Flamme angezündet.";
        }
        return null;
    }

    private static boolean torch(ItemStack item) {
        return item.getType() == Material.TORCH || item.getType() == Material.SOUL_TORCH;
    }

    private static boolean burnsNear(Location here) {
        for (int x = -FIRE_RANGE; x <= FIRE_RANGE; x++) {
            for (int y = -1; y <= 2; y++) {
                for (int z = -FIRE_RANGE; z <= FIRE_RANGE; z++) {
                    if (burns(here.getBlock().getRelative(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean burns(Block block) {
        Material type = block.getType();
        return switch (type) {
            case TORCH, WALL_TORCH, SOUL_TORCH, SOUL_WALL_TORCH, LAVA, MAGMA_BLOCK -> true;
            default -> Tag.FIRE.isTagged(type) || (Tag.CAMPFIRES.isTagged(type) || Tag.CANDLES.isTagged(type)
                || Tag.CANDLE_CAKES.isTagged(type) || type == Material.FURNACE)
                && block.getBlockData() instanceof Lightable fire && fire.isLit();
        };
    }

    private static boolean wet(Player player) {
        return player.isInRain() || player.isUnderWater();
    }

    // ------------------------------------------------------------------ Ziehen

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDraw(PlayerItemConsumeEvent event) {
        if (!cigarettes.lit(event.getItem())) {
            return;
        }
        // Abbrechen, sonst wäre die ganze Zigarette nach einem Zug weg
        event.setCancelled(true);
        Player player = event.getPlayer();
        EquipmentSlot hand = event.getHand();
        Bukkit.getScheduler().runTask(plugin, () -> drawn(player, hand));
    }

    private void drawn(Player player, EquipmentSlot hand) {
        ItemStack item = player.getInventory().getItem(hand);
        if (!player.isValid() || !cigarettes.lit(item)) {
            return;
        }
        int left = cigarettes.draws(item) - 1;
        if (wet(player)) {
            player.getInventory().setItem(hand, cigarettes.cigarette(left + 1, false));
            hint(player, "Zisch. Nass geworden und ausgegangen.");
            Smoke.stamp(player, Head.of(player).mouth());
            return;
        }
        player.getInventory().setItem(hand, left > 0 ? cigarettes.cigarette(left, true) : ItemStack.empty());
        if (left > 0) {
            // Erst ausatmen, dann wieder ziehen
            player.setCooldown(player.getInventory().getItem(hand), HOLD + EXHALE);
        } else {
            Smoke.stamp(player, player.getLocation().toVector());
            hint(player, "Aufgeraucht und ausgetreten.");
        }
        int now = Bukkit.getCurrentTick();
        Habit.Effect effect = habits.computeIfAbsent(player.getUniqueId(), id -> new Habit()).draw(now);
        breaths.add(new Breath(player, player.getWorld(), now + HOLD, player.isSneaking(), effect != Habit.Effect.NONE));
        if (effect == Habit.Effect.DIZZY) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, DIZZY, 0));
            hint(player, "Das war eine zu viel. Alles dreht sich.");
        } else if (effect == Habit.Effect.COUGH) {
            hint(player, "Hust! Vielleicht mal eine Pause von der Pause?");
        }
        // Einmal je Zigarette, beim zweiten Zug
        if (left == Cigarettes.DRAWS - 2) {
            module.smelled(player);
        }
    }

    /** Jeden Tick: Glut beim Ziehen, danach Rauch. */
    void tick() {
        int now = Bukkit.getCurrentTick();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Cigarette shown = drawing.get(player.getUniqueId());
            boolean draws = player.hasActiveItem() && cigarettes.lit(player.getActiveItem()) && !player.isDead();
            if (!draws) {
                if (shown != null) {
                    drawing.remove(player.getUniqueId()).remove();
                }
                continue;
            }
            Head head = Head.of(player);
            if (shown == null) {
                shown = new Cigarette(player.getWorld(), head, module.helperKey(), Cigarette.Pose.MOUTH,
                    (float) cigarettes.draws(player.getActiveItem()) / Cigarettes.DRAWS);
                drawing.put(player.getUniqueId(), shown);
                Smoke.inhale(player.getWorld(), head);
            }
            shown.follow(player.getWorld(), head);
            shown.glow(Act.DRAW.glow((float) player.getActiveItemUsedTime()
                / Math.max(1, player.getActiveItemUsedTime() + player.getActiveItemRemainingTime())));
        }
        breaths.removeIf(breath -> now > breath.from + (breath.cough ? COUGH : EXHALE) || !breath.player.isValid()
            || breath.player.getWorld() != breath.world);
        for (Breath breath : breaths) {
            int ticks = now - breath.from;
            if (ticks >= 0) {
                breathe(breath, ticks);
            }
        }
    }

    private static void breathe(Breath breath, int ticks) {
        Head head = Head.of(breath.player);
        if (breath.cough) {
            Smoke.cough(breath.world, head, ticks);
        } else if (breath.rings) {
            if (ticks % RING_EVERY == 0) {
                Smoke.ring(breath.world, head);
            }
        } else {
            if (ticks == 0) {
                Smoke.blow(breath.world, head);
            }
            Smoke.exhale(breath.world, head, (float) ticks / EXHALE);
        }
    }

    // ---------------------------------------------------------------- Aufräumen

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        cigarettes.discover(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        habits.remove(id);
        grips.remove(id);
        breaths.removeIf(breath -> breath.player.getUniqueId().equals(id));
        Cigarette shown = drawing.remove(id);
        if (shown != null) {
            shown.remove();
        }
        module.voice().pack(event.getPlayer(), false);
    }

    void disable() {
        drawing.values().forEach(Cigarette::remove);
        drawing.clear();
        breaths.clear();
    }

    private static void hint(Player player, String text) {
        player.sendActionBar(Component.text(text, NamedTextColor.GRAY));
    }
}
