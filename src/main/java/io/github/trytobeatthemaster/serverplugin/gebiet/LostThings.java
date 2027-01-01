package io.github.trytobeatthemaster.serverplugin.gebiet;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import io.github.trytobeatthemaster.serverplugin.Distance;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Wer in einem gesperrten Gebiet stirbt, findet seine Sachen am nächsten Punkt der Grenze wieder. Dort liegen sie nicht
 * herum, sondern warten gespeichert: Nichts verschwindet nach fünf Minuten, und niemand anderes nimmt sie mit.
 */
final class LostThings implements Listener {

    private static final int CHECK_TICKS = 20;
    private static final int REACH = 8;
    private static final int SIGHT = 64;
    /** Bis zu dieser Entfernung steht der Weg in der Aktionsleiste, alle paar Sekunden. */
    private static final int HINT_SIGHT = 400;
    private static final int HINT_CHECKS = 8;

    private final Plugin plugin;
    private final Territory land;
    private final LostStore store;
    private int checks;

    LostThings(Plugin plugin, Territory land) {
        this.plugin = plugin;
        this.land = land;
        store = new LostStore(plugin.getDataFolder().toPath().resolve("fundsachen"), plugin.getLogger());
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, CHECK_TICKS, CHECK_TICKS);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        if (event.getKeepInventory() || !land.isLocked(player)) {
            return;
        }
        List<ItemStack> things = event.getDrops().stream().filter(item -> item != null && !item.isEmpty()).toList();
        int experience = event.getKeepLevel() ? 0 : event.getDroppedExp();
        if (things.isEmpty() && experience == 0) {
            return;
        }
        // Geht das Speichern schief, fallen die Sachen wie üblich zu Boden
        Location spot = keep(player.getUniqueId(), player.getLocation(), things, experience);
        if (spot != null) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            settle(player, spot);
        }
    }

    /** Legt etwas an der Grenze ab und liefert die Stelle, null wenn es nicht ging. */
    private Location keep(UUID owner, Location from, List<ItemStack> things, int experience) {
        Location edge = land.nearest(from, true);
        Location spot = edge != null ? edge : land.world.getSpawnLocation();
        return store.add(new LostStore.Bundle(owner, spot.getBlockX(), spot.getBlockZ(), experience,
            things.isEmpty() ? new byte[0] : ItemStack.serializeItemsAsBytes(things))) ? spot : null;
    }

    /** Ins Inventar, und was nicht passt, wartet an der Grenze. Dort wartet auch alles, wenn der Besitzer gerade nicht da ist. */
    void handBack(UUID owner, Location from, List<ItemStack> things) {
        Player player = Bukkit.getPlayer(owner);
        boolean here = player != null && !player.isDead() && player.getWorld().equals(land.world);
        List<ItemStack> rest = here ? new ArrayList<>(player.getInventory().addItem(things.toArray(ItemStack[]::new)).values()) : things;
        if (rest.isEmpty()) {
            land.notices.tell(player, "Das nimmst du wieder mit. Hier bleibt noch nichts stehen.");
        } else if (keep(owner, from, rest, 0) == null) {
            rest.forEach(item -> land.world.dropItem(from, item).setOwner(owner));
        } else if (here) {
            tellWay(player, "Dein Inventar ist voll. Was nicht gepasst hat, wartet");
        }
        if (here) {
            player.saveData();
        }
    }

    @EventHandler
    public void onRespawned(PlayerPostRespawnEvent event) {
        tellWay(event.getPlayer(), "Deine Sachen warten");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!event.getPlayer().isDead()) {
            tellWay(event.getPlayer(), "Deine Sachen warten noch");
        }
    }

    private void tellWay(Player player, String start) {
        LostStore.Bundle next = nearest(player);
        if (next != null) {
            player.sendMessage(Component.text(start + " an der Grenze, " + Distance.text(player.getLocation(), next.x(), next.z())
                + " von hier.", NamedTextColor.AQUA));
        }
    }

    private LostStore.Bundle nearest(Player player) {
        if (!player.getWorld().equals(land.world)) {
            return null;
        }
        return store.of(player.getUniqueId()).values().stream()
            .min((a, b) -> Double.compare(distance(player, a), distance(player, b))).orElse(null);
    }

    private static double distance(Player player, LostStore.Bundle bundle) {
        return Math.hypot(player.getX() - bundle.x(), player.getZ() - bundle.z());
    }

    private void check() {
        checks++;
        if (store.isEmpty()) {
            return;
        }
        for (Player player : land.world.getPlayers()) {
            if (player.isDead()) {
                continue;
            }
            store.of(player.getUniqueId()).forEach((file, bundle) -> {
                double distance = distance(player, bundle);
                if (distance <= REACH) {
                    give(player, file, bundle);
                } else if (distance <= SIGHT) {
                    player.spawnParticle(Particle.END_ROD, bundle.x() + 0.5, player.getY() + 3, bundle.z() + 0.5, 12, 0.2, 3, 0.2, 0);
                }
            });
            LostStore.Bundle next = checks % HINT_CHECKS == 0 ? nearest(player) : null;
            if (next != null && distance(player, next) <= HINT_SIGHT) {
                land.notices.tell(player, "Deine Sachen: " + Distance.text(player.getLocation(), next.x(), next.z()));
            }
        }
    }

    private void give(Player player, Path file, LostStore.Bundle bundle) {
        List<ItemStack> things;
        try {
            things = bundle.items().length == 0 ? List.of() : List.of(ItemStack.deserializeItemsFromBytes(bundle.items()));
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Fundsache nicht lesbar, sie bleibt liegen: " + file, e);
            return;
        }
        int before = things.stream().mapToInt(ItemStack::getAmount).sum();
        if (!things.isEmpty() && !hasRoom(player, things)) {
            land.notices.tell(player, "Hier warten deine Sachen. Mach etwas Platz im Inventar.");
            return;
        }
        // Erst weg von der Platte, dann ins Inventar, sonst gäbe es nach einem Absturz alles doppelt
        if (!store.remove(file)) {
            return;
        }
        List<ItemStack> rest = new ArrayList<>(player.getInventory().addItem(things.stream().map(ItemStack::clone).toArray(ItemStack[]::new)).values());
        player.giveExp(bundle.experience());
        int after = rest.stream().mapToInt(ItemStack::getAmount).sum();
        if (!rest.isEmpty() && !store.replace(file, new LostStore.Bundle(bundle.owner(), bundle.x(), bundle.z(), 0, ItemStack.serializeItemsAsBytes(rest)))) {
            rest.forEach(item -> player.getWorld().dropItem(player.getLocation(), item).setOwner(player.getUniqueId()));
        }
        player.playSound(player, Sound.ENTITY_ITEM_PICKUP, 0.6f, 1f);
        player.sendMessage(Component.text(rest.isEmpty() ? "Da sind deine Sachen wieder, nichts fehlt."
            : "Da ist ein Teil deiner Sachen, " + (before - after) + " Stück. Der Rest wartet hier, bis du Platz hast.", NamedTextColor.AQUA));
        player.saveData();
    }

    /** Ob wenigstens etwas hineinpasst. */
    private static boolean hasRoom(Player player, List<ItemStack> things) {
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getAmount() < slot.getMaxStackSize() && things.stream().anyMatch(slot::isSimilar)) {
                return true;
            }
        }
        return false;
    }

    /** Sofort sichern, damit die Sachen nach einem Absturz nicht doppelt da sind. Das Spiel merkt sich den Todesort erst nach dem Ereignis. */
    private void settle(Player player, Location spot) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.setLastDeathLocation(spot);
            player.saveData();
        });
    }
}
