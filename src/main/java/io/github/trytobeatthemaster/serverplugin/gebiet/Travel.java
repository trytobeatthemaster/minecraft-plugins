package io.github.trytobeatthemaster.serverplugin.gebiet;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.github.trytobeatthemaster.serverplugin.Distance;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * Wer sich wohin bewegt: Name des Gebiets beim Überqueren der Grenze, niemand in eine Baustelle, und nichts Mitgebrachtes
 * bleibt zurück. Boote und Loren kommen zum Besitzer, Tiere aus einer neuen Baustelle an ihren Rand.
 */
final class Travel implements Listener {

    private static final int CHECK_TICKS = 5;
    /** So lange tut nach dem Zurücksetzen kein Aufprall weh. */
    private static final int SOFT_TICKS = 200;
    /** Wer an einer Grenze entlangläuft, liest den Namen nicht ständig. */
    private static final long NAME_PAUSE_MILLIS = 60_000;
    private static final int VEHICLE_TICKS = 20;
    /** So weit darf der Besitzer von seinem abgestellten Boot weggehen, bevor es zu ihm zurückkommt. */
    private static final int VEHICLE_REACH = 16;
    /** Von einem Spieler mitgebracht, also keine Kulisse. Darin steht, von wem. */
    private static final NamespacedKey BROUGHT = new NamespacedKey("serverplugin", "gebiet-mitgebracht");

    private static final class Trip {
        Region region;
        Location safe;
        int softUntil;
        boolean rescuing;
        final Map<Region, Long> named = new HashMap<>();
    }

    private final Plugin plugin;
    private final Territory land;
    private final LostThings lost;
    private final Map<UUID, Trip> trips = new HashMap<>();
    /** Alle geladenen Boote und Loren der Welt. */
    private final Set<Vehicle> vehicles = new HashSet<>();

    Travel(Plugin plugin, Territory land, LostThings lost) {
        this.plugin = plugin;
        this.land = land;
        this.lost = lost;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> land.world.getPlayers().forEach(this::check), CHECK_TICKS, CHECK_TICKS);
        land.world.getEntitiesByClass(Vehicle.class).stream().filter(Travel::isCraft).forEach(vehicles::add);
        Bukkit.getScheduler().runTaskTimer(plugin, this::collectVehicles, VEHICLE_TICKS, VEHICLE_TICKS);
    }

    static boolean isBrought(Entity entity) {
        return entity.getPersistentDataContainer().has(BROUGHT, PersistentDataType.STRING);
    }

    private static void markBrought(Entity entity, Player owner) {
        entity.getPersistentDataContainer().set(BROUGHT, PersistentDataType.STRING, owner.getUniqueId().toString());
    }

    /** Wem ein Tier oder Boot gehört, null wenn niemandem. */
    static UUID owner(Entity entity) {
        if (entity instanceof Tameable pet && pet.getOwnerUniqueId() != null) {
            return pet.getOwnerUniqueId();
        }
        String mark = entity.getPersistentDataContainer().get(BROUGHT, PersistentDataType.STRING);
        return mark == null ? null : UUID.fromString(mark);
    }

    /** Boot oder Lore, im Gegensatz zu Reittieren. */
    private static boolean isCraft(Entity entity) {
        return entity instanceof Boat || entity instanceof Minecart;
    }

    private static Entity mover(Entity rider) {
        Entity mover = rider;
        while (mover.getVehicle() != null) {
            mover = mover.getVehicle();
        }
        return mover;
    }

    // ------------------------------------------------------------------- Grenze

    private void check(Player player) {
        if (player.isDead()) {
            return;
        }
        Trip trip = trips.computeIfAbsent(player.getUniqueId(), id -> new Trip());
        Location here = player.getLocation();
        Region region = land.at(here);
        if (land.regions.access(region) == Access.SITE && !isFree(player)) {
            turnBack(player, trip);
            return;
        }
        trip.safe = here;
        if (region != trip.region) {
            if (trip.region != null) {
                name(player, trip, region);
            }
            trip.region = region;
        }
    }

    private boolean isFree(Player player) {
        return land.mayBuild(player) || player.getGameMode() == GameMode.SPECTATOR;
    }

    private void name(Player player, Trip trip, Region region) {
        long now = System.currentTimeMillis();
        Long before = trip.named.put(region, now);
        if (before == null || now - before > NAME_PAUSE_MILLIS) {
            player.showTitle(Title.title(Component.empty(), Component.text(region.name(), NamedTextColor.GOLD),
                Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(1800), Duration.ofMillis(600))));
        }
    }

    /** Zurück dorthin, wo er vor einem Augenblick noch war, samt Boot oder Pferd. */
    private void turnBack(Player player, Trip trip) {
        land.refuse(player, player.getLocation(), Notices.SITE);
        if (trip.safe == null || land.isSite(trip.safe)) {
            rescue(player, trip);
            return;
        }
        trip.softUntil = Bukkit.getCurrentTick() + SOFT_TICKS;
        Location target = trip.safe.clone();
        Entity mover = mover(player);
        Vector away = target.toVector().subtract(player.getLocation().toVector()).setY(0);
        if (player.isGliding() && away.lengthSquared() > 0) {
            // Umdrehen, sonst fliegt er gleich wieder hinein
            target.setDirection(away);
        }
        mover.teleport(target);
        mover.setVelocity(away.lengthSquared() > 0 ? away.normalize().multiply(0.3) : new Vector());
        mover.setFallDistance(0);
        player.setFallDistance(0);
    }

    /** Für alle, die schon drin sind: angemeldet, aufgewacht, aus einer anderen Welt gekommen oder gerade erst zur Baustelle geworden. */
    private void rescue(Player player, Trip trip) {
        if (trip.rescuing) {
            return;
        }
        trip.rescuing = true;
        toRim(player.getLocation(), target -> {
            trip.rescuing = false;
            if (!player.isOnline() || player.isDead() || !land.isSite(player.getLocation())) {
                return;
            }
            trip.softUntil = Bukkit.getCurrentTick() + SOFT_TICKS;
            target.setYaw(player.getYaw());
            Entity mover = mover(player);
            if (isCraft(mover)) {
                // Das Boot kommt gleich darauf ins Inventar, an Land nützt es nichts
                player.leaveVehicle();
                mover = player;
            }
            mover.teleport(target);
            mover.setFallDistance(0);
            player.setFallDistance(0);
        });
    }

    /** Sucht den nächsten Platz, den man betreten darf, und lädt ihn vorher. */
    private void toRim(Location from, Consumer<Location> then) {
        Location near = land.nearest(from, false);
        Location target = near == null ? land.world.getSpawnLocation().add(0.5, 0, 0.5) : near;
        land.world.getChunkAtAsync(target).thenAccept(chunk -> {
            if (near != null) {
                target.setY(land.world.getHighestBlockYAt(target, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1);
            }
            then.accept(target);
        });
    }

    /** Holt alle Tiere heraus, die Spielern gehören, wenn ihr Gebiet zur Baustelle wird. Boote holt {@link #collectVehicles}. */
    void clearSites() {
        bringOut(land.world.getLivingEntities());
    }

    private void bringOut(Collection<? extends Entity> entities) {
        // Dieselbe Suche für alle Tiere eines Chunks
        Map<Long, List<Entity>> herds = new HashMap<>();
        for (Entity entity : entities) {
            if (isStray(entity)) {
                herds.computeIfAbsent(entity.getChunk().getChunkKey(), key -> new ArrayList<>()).add(entity);
            }
        }
        Set<UUID> told = new HashSet<>();
        herds.values().forEach(herd -> toRim(herd.getFirst().getLocation(), target -> herd.stream().filter(this::isStray).forEach(animal -> {
            Entity mover = mover(animal);
            if (isCraft(mover)) {
                animal.leaveVehicle();
                mover = animal;
            }
            mover.teleport(target);
            mover.setFallDistance(0);
            Player owner = Bukkit.getPlayer(owner(animal));
            if (owner != null && told.add(owner.getUniqueId())) {
                owner.sendMessage(Component.text("Deine Tiere warten am Rand der Baustelle"
                    + (owner.getWorld().equals(land.world) ? ", " + Distance.text(owner.getLocation(), target.getBlockX(), target.getBlockZ())
                    + " von hier." : "."), NamedTextColor.AQUA));
            }
        })));
    }

    /** Das Tier eines Spielers auf einer Baustelle, und niemand reitet es. Mit Reiter bringt {@link #rescue} es heraus. */
    private boolean isStray(Entity entity) {
        return entity instanceof LivingEntity && !(entity instanceof Player) && entity.isValid() && land.isSite(entity.getLocation())
            && owner(entity) != null && mover(entity).getPassengers().stream().noneMatch(Player.class::isInstance);
    }

    /**
     * Für Teleports zu Freunden, eigenen Punkten und Enderperlen. Wer schon drin ist, darf überallhin. Wer aus einer anderen
     * Welt zurückkommt, darf durch, sonst säße er dort fest, und steht gleich darauf am Rand.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getFrom().getWorld().equals(event.getTo().getWorld()) && land.isSite(event.getTo()) && !land.isSite(event.getFrom())
            && !isFree(event.getPlayer())) {
            event.setCancelled(true);
            land.refuse(event.getPlayer(), event.getTo(), Notices.SITE);
        }
    }

    /** Der letzte erlaubte Platz von vor der Reise kann weit weg sein, der Rand hier ist näher. */
    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Trip trip = trips.get(event.getPlayer().getUniqueId());
        if (trip != null) {
            trip.safe = null;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        if (land.isSite(event.getRespawnLocation()) && !isFree(event.getPlayer())) {
            event.setRespawnLocation(land.world.getSpawnLocation().add(0.5, 0, 0.5));
        }
    }

    /** Auch bis zum Heraussetzen geschieht niemandem etwas: Wo er abgemeldet war, kann jetzt eine Wand stehen. */
    @EventHandler(ignoreCancelled = true)
    public void onImpact(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getCause() == EntityDamageEvent.DamageCause.KILL) {
            return;
        }
        if (land.isSite(player.getLocation()) && !isFree(player)) {
            event.setCancelled(true);
        } else if ((event.getCause() == EntityDamageEvent.DamageCause.FALL || event.getCause() == EntityDamageEvent.DamageCause.FLY_INTO_WALL)) {
            Trip trip = trips.get(player.getUniqueId());
            if (trip != null && Bukkit.getCurrentTick() < trip.softUntil) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        trips.remove(event.getPlayer().getUniqueId());
        land.builders.remove(event.getPlayer().getUniqueId());
        land.notices.forget(event.getPlayer());
    }

    // ------------------------------------------------------- Boote, Loren, Reittiere

    @EventHandler
    public void onLoad(EntityAddToWorldEvent event) {
        Entity entity = event.getEntity();
        if (!event.getWorld().equals(land.world)) {
            return;
        }
        if (isCraft(entity)) {
            vehicles.add((Vehicle) entity);
        } else if (entity instanceof LivingEntity && land.isSite(entity.getLocation()) && owner(entity) != null) {
            // War noch nicht geladen, als hier zur Baustelle wurde. Einen Reiter setzt das Spiel erst danach auf
            Bukkit.getScheduler().runTask(plugin, () -> bringOut(List.of(entity)));
        }
    }

    @EventHandler
    public void onUnload(EntityRemoveFromWorldEvent event) {
        vehicles.remove(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(EntityPlaceEvent event) {
        // Was ein Admin im gesperrten Gebiet hinstellt, ist Kulisse
        if (event.getPlayer() != null && isCraft(event.getEntity()) && event.getEntity().getWorld().equals(land.world)
            && !(land.isLocked(event.getEntity()) && land.mayBuild(event.getPlayer()))) {
            markBrought(event.getEntity(), event.getPlayer());
        }
    }

    /** An der Leine aus einem offenen Gebiet mitgeführt: Reißt sie unterwegs, darf man das Tier wieder anleinen. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent event) {
        if (event.getEntity().getWorld().equals(land.world) && !land.isLocked(event.getEntity())) {
            markBrought(event.getEntity(), event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEnter(VehicleEnterEvent event) {
        Vehicle vehicle = event.getVehicle();
        if (!vehicle.getWorld().equals(land.world)) {
            return;
        }
        boolean locked = land.isLocked(vehicle);
        if (!(event.getEntered() instanceof Player player)) {
            // Tiere und Dorfbewohner sollen nicht im Boot mitfahren
            if (locked && isCraft(vehicle) && !BuildRules.isOwned(event.getEntered())) {
                event.setCancelled(true);
            }
        } else if (!locked) {
            if (vehicle.getPassengers().isEmpty()) {
                markBrought(vehicle, player);
            }
        } else if (!(isCraft(vehicle) ? isBrought(vehicle) : BuildRules.isOwned(vehicle)) && !land.mayBuild(player)) {
            event.setCancelled(true);
            land.refuse(player, vehicle.getLocation(), isCraft(vehicle) ? Notices.VEHICLE : Notices.ANIMAL);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(VehicleDamageEvent event) {
        if (isScenery(event.getVehicle(), event.getAttacker())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDestroy(VehicleDestroyEvent event) {
        if (isScenery(event.getVehicle(), event.getAttacker())) {
            event.setCancelled(true);
        }
    }

    private boolean isScenery(Vehicle vehicle, Entity attacker) {
        if (isBrought(vehicle) || !land.isLocked(vehicle) || attacker instanceof Player player && land.mayBuild(player)) {
            return false;
        }
        if (attacker instanceof Player player) {
            land.refuse(player, vehicle.getLocation(), Notices.VEHICLE);
        }
        return true;
    }

    /** Wer im gesperrten Gebiet aussteigt, bekommt sein Boot gleich wieder in die Hand. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExit(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player player && event.getDismounted() instanceof Vehicle vehicle && isCraft(vehicle) && isBrought(vehicle)
            && land.isLocked(vehicle)) {
            // Beim Abmelden steckt das Boot im Spielstand und ist gleich weg, dann gibt es nichts zurückzugeben
            Bukkit.getScheduler().runTask(plugin, () -> takeAlong(player.getUniqueId(), vehicle));
        }
    }

    /** Boote und Loren, von denen ihr Besitzer weggegangen ist oder zu denen er nicht mehr darf. */
    private void collectVehicles() {
        for (Vehicle vehicle : List.copyOf(vehicles)) {
            if (!land.isLocked(vehicle) || !isBrought(vehicle)) {
                continue;
            }
            Player owner = Bukkit.getPlayer(owner(vehicle));
            boolean near = owner != null && !owner.isDead() && owner.getWorld().equals(land.world)
                && owner.getLocation().distanceSquared(vehicle.getLocation()) < VEHICLE_REACH * VEHICLE_REACH
                && (!land.isSite(vehicle.getLocation()) || isFree(owner));
            if (!near) {
                takeAlong(owner(vehicle), vehicle);
            }
        }
    }

    private void takeAlong(UUID owner, Vehicle vehicle) {
        if (!vehicle.isValid() || !land.isLocked(vehicle) || vehicle.getPassengers().stream().anyMatch(Player.class::isInstance)) {
            return;
        }
        List<ItemStack> things = new ArrayList<>();
        ItemStack self = new ItemStack(vehicle instanceof Boat boat ? boat.getBoatMaterial() : ((Minecart) vehicle).getMinecartMaterial());
        if (vehicle.customName() != null) {
            self.editMeta(meta -> meta.customName(vehicle.customName()));
        }
        things.add(self);
        if (vehicle instanceof InventoryHolder chest) {
            for (ItemStack item : chest.getInventory().getContents()) {
                if (item != null) {
                    things.add(item.clone());
                }
            }
            chest.getInventory().clear();
        }
        Location spot = vehicle.getLocation();
        List<Entity> passengers = vehicle.getPassengers();
        vehicle.eject();
        vehicle.remove();
        bringOut(passengers);
        lost.handBack(owner, spot, things);
    }
}
