package io.github.trytobeatthemaster.serverplugin.rennen;

import java.util.List;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Leitet Eingaben an die Rennen weiter und schützt Strecke und Mitspieler. */
final class RaceListener implements Listener {

    private final RaceWorld world;
    private final List<Race<?>> races;

    RaceListener(RaceWorld world, List<Race<?>> races) {
        this.world = world;
        this.races = races;
    }

    private boolean isRacing(Entity entity) {
        return races.stream().anyMatch(race -> race.isRacing(entity));
    }

    private void protect(Entity entity, Cancellable event) {
        if (isRacing(entity)) {
            event.setCancelled(true);
        }
    }

    // --------------------------------------------------------------- Eingaben

    // Klicks in die Luft gelten von Haus aus als abgebrochen, deshalb ohne ignoreCancelled
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!isRacing(event.getPlayer())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND
            && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            races.forEach(race -> race.use(event.getPlayer()));
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (isRacing(event.getPlayer())) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) {
                races.forEach(race -> race.use(event.getPlayer()));
            }
        }
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (event.isCancellable() && races.stream().anyMatch(race -> !race.mayDismount(event.getEntity()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        races.forEach(race -> race.disconnected(event.getPlayer()));
    }

    // ----------------------------------------------------------------- Schutz

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity().getWorld().equals(world.world())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent event) {
        protect(event.getEntity(), event);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        protect(event.getPlayer(), event);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        protect(event.getPlayer(), event);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        protect(event.getPlayer(), event);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        protect(event.getPlayer(), event);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        protect(event.getWhoClicked(), event);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        protect(event.getWhoClicked(), event);
    }

    @EventHandler
    public void onSnow(BlockFormEvent event) {
        if (event.getBlock().getWorld().equals(world.world())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMelt(BlockFadeEvent event) {
        if (event.getBlock().getWorld().equals(world.world())) {
            event.setCancelled(true);
        }
    }
}
