package io.github.trytobeatthemaster.serverplugin.koennen;

import static io.github.trytobeatthemaster.serverplugin.koennen.Field.*;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

final class Activity implements Listener {
    private final SkillsModule module;

    Activity(SkillsModule module) {
        this.module = module;
    }

    static Practice.Spot spot(Location at) {
        return new Practice.Spot(at.getWorld().getUID(), at.getBlockX(), at.getBlockY(), at.getBlockZ());
    }

    boolean sample(Player player, Session session) {
        Location here = player.getLocation();
        Location last = session.last;
        session.last = here;
        session.still = false;
        if (last == null || last.getWorld() != here.getWorld() || player.isDead()) {
            return session.practice.tick(false);
        }
        double distance = here.distanceSquared(last);
        session.still = distance < .01;
        boolean turned = Math.abs(last.getYaw() - here.getYaw()) > 3 || Math.abs(last.getPitch() - here.getPitch()) > 3;
        long now = System.currentTimeMillis();
        if (turned) {
            session.turned = now;
        }
        Input input = player.getCurrentInput();
        boolean moving = input.isForward() || input.isBackward() || input.isLeft() || input.isRight();
        if (moving && distance >= 1 && distance < 80 * 80) {
            Entity vehicle = player.getVehicle();
            boolean boat = vehicle instanceof Boat && player.equals(vehicle.getPassengers().stream().findFirst().orElse(null));
            boolean steer = boat ? now - session.turned < 12_000 : vehicle == null && (!player.isInWater() || now - session.turned < 12_000);
            String kind = boat ? "boot" : player.isInWater() ? "wasser" : player.isGliding() ? "luft"
                : here.getBlock().getRelative(0, -1, 0).getType().name();
            session.practice.travel(spot(here), kind, steer);
        }
        return session.practice.tick(turned || moving && distance > .25);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        Session session = module.playing(event.getPlayer());
        if (session != null) {
            session.last = null;
            session.placed = null;
            session.turned = 0;
            session.practice.interruptTrip();
        }
    }

    void conversation(UUID id, String topic) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            act(player, LEUTE, topic);
        }
    }

    private void act(Player player, Field field, String kind) {
        Session session = module.playing(player);
        if (session != null) {
            session.practice.act(field, kind);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void breed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player player) {
            act(player, FELD, event.getEntityType().name());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void shear(PlayerShearEntityEvent event) {
        act(event.getPlayer(), FELD, "scheren");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        if (event.getWhoClicked() instanceof Player player && event.getAction() != InventoryAction.NOTHING) {
            act(player, HANDWERK, event.getRecipe().getResult().getType().name());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void result(InventoryClickEvent event) {
        if (event.getSlotType() != InventoryType.SlotType.RESULT || !(event.getWhoClicked() instanceof Player player)
            || event.getCurrentItem() == null || event.getAction() == InventoryAction.NOTHING) {
            return;
        }
        switch (event.getInventory().getType()) {
            case ANVIL, STONECUTTER, SMITHING, GRINDSTONE, LOOM, CARTOGRAPHY, FURNACE, SMOKER, BLAST_FURNACE ->
                act(player, HANDWERK, event.getCurrentItem().getType().name());
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void fish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH && event.getCaught() instanceof Item item) {
            Session session = module.playing(event.getPlayer());
            if (session != null) {
                session.practice.fish(spot(event.getHook().getLocation()), item.getItemStack().getType().name());
            }
        }
    }

    private Session combat(Player player) {
        Session session = module.playing(player);
        if (session != null) {
            session.combat = System.currentTimeMillis() + 10_000;
        }
        return session;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && event.getEntity() instanceof Enemy) {
            combat(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageByEntityEvent event) {
        Entity source = event.getDamageSource().getCausingEntity();
        if (event.getEntity() instanceof Player victim) {
            combat(victim);
        }
        if (source instanceof Player player && (event.getEntity() instanceof Enemy || event.getEntity() instanceof Player)) {
            Session session = combat(player);
            if (session != null && event.getEntity() instanceof Enemy enemy && event.getFinalDamage() > 0) {
                boolean spawner = switch (enemy.getEntitySpawnReason()) {
                    case SPAWNER, TRIAL_SPAWNER, SPAWNER_EGG, OMINOUS_ITEM_SPAWNER -> true;
                    default -> false;
                };
                session.practice.fight(spot(enemy.getLocation()), enemy.getType().name(), spawner);
            }
        }
    }
}
