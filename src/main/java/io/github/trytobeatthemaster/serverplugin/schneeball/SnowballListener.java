package io.github.trytobeatthemaster.serverplugin.schneeball;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Leitet Ereignisse aus der Arena ans Spiel weiter und schützt Arena und Mitspieler. */
final class SnowballListener implements Listener {

    private final SnowballGame game;
    private final Arena arena;
    private final SnapshotStore snapshots;

    SnowballListener(SnowballGame game, Arena arena, SnapshotStore snapshots) {
        this.game = game;
        this.arena = arena;
        this.snapshots = snapshots;
    }

    // ------------------------------------------------------------------ Spiel

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Snowball ball
            && ball.getShooter() instanceof Player player && game.isFighting(player) && !game.onThrow(player, ball)) {
            event.setCancelled(true);
        }
    }

    /** Der Bogen verschießt Schneebälle statt Pfeile. */
    @EventHandler
    public void onBow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && game.isFighting(player)) {
            event.setCancelled(true);
            game.shoot(player, Weapon.BOGEN, event.getForce());
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction().isRightClick() && event.getHand() == EquipmentSlot.HAND
            && event.getMaterial() == Weapon.FLINTE.material && game.isFighting(event.getPlayer())) {
            event.setCancelled(true);
            game.shoot(event.getPlayer(), Weapon.FLINTE, 1);
        }
    }

    /** Die Herzen zeigen die Leben im Spiel, sie dürfen nicht von selbst nachwachsen. */
    @EventHandler
    public void onHeal(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof Player player && game.isFighting(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHit(ProjectileHitEvent event) {
        if (event.getEntity() instanceof Snowball ball
            && ball.getShooter() instanceof Player player && game.isFighting(player)) {
            game.onImpact(player, ball, event.getHitEntity());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && game.isFighting(player)) {
            event.setCancelled(true);
            game.onPickup(player, event.getItem());
        } else if (arena.covers(event.getItem().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedPosition() || !game.isHeld(event.getPlayer())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo().clone();
        if (to.getX() != from.getX() || to.getZ() != from.getZ() || to.getY() > from.getY()) {
            to.setX(from.getX());
            to.setZ(from.getZ());
            to.setY(Math.min(from.getY(), to.getY()));
            event.setTo(to);
        }
    }

    // ------------------------------------------------------- Kommen und Gehen

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (snapshots.exists(player)) {
            player.sendMessage(SnowballGame.info(snapshots.restore(player)
                ? "Du bist aus dem Spiel zurück, dein Inventar ist wieder da."
                : "Dein Inventar ist gesichert, konnte aber nicht zurückgegeben werden. Bitte einem Admin melden."));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        game.disconnected(event.getPlayer());
    }

    /** Wer die Arena anders verlässt, etwa per /tp, bekommt sofort alles zurück. */
    @EventHandler
    public void onChangeWorld(PlayerChangedWorldEvent event) {
        if (game.isFighting(event.getPlayer()) && !event.getPlayer().getWorld().equals(arena.world())) {
            game.release(event.getPlayer());
        }
    }

    /** Im Flug nicht per Zuschauermenü zu anderen Spielern springen. */
    @EventHandler
    public void onSpectate(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE && game.isInFlight(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // ----------------------------------------------------------------- Schutz

    private boolean isProtected(Player player, Block block) {
        return game.isFighting(player) || arena.covers(block.getLocation());
    }

    /** Auf der Insel sollen nachts keine Monster entstehen. */
    @EventHandler
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM && arena.covers(event.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() instanceof Player player && game.isFighting(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player ? game.isFighting(player)
            : arena.covers(event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && game.isFighting(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (isProtected(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (isProtected(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /** Kein liegen bleibender Schnee, sonst wächst die Insel zu. */
    @EventHandler
    public void onSnow(BlockFormEvent event) {
        if (arena.covers(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMelt(BlockFadeEvent event) {
        if (arena.covers(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMerge(ItemMergeEvent event) {
        if (arena.covers(event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (game.isFighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (game.isFighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && game.isFighting(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && game.isFighting(player)) {
            event.setCancelled(true);
        }
    }
}
