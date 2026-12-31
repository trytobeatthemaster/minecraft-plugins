package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.SlimeSplitEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Regeln für eigene Mobs: Treffer, Beute und was sie nicht dürfen. */
final class CreatureRules implements Listener {

    private static final double ICE_DAMAGE = 3;
    private static final int ICE_SLOW_TICKS = 40;
    /** Tiefer bringt die Bande einen Golem nicht. */
    private static final double ARROW_DAMAGE = 0.6;
    private static final double GOLEM_MIN_HEALTH = 10;

    private final Stage stage;
    private final Creatures creatures;
    private final Director director;
    private final SnowedIn snowedIn;

    CreatureRules(Stage stage, Creatures creatures, Director director, SnowedIn snowedIn) {
        this.stage = stage;
        this.creatures = creatures;
        this.director = director;
        this.snowedIn = snowedIn;
    }

    // ----------------------------------------------------------------- Treffer

    @EventHandler(ignoreCancelled = true)
    public void onBall(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball ball)) {
            return;
        }
        Entity hit = event.getHitEntity();
        if (ball.getPersistentDataContainer().has(stage.iceBallKey)) {
            if (hit != null) {
                event.setCancelled(true);
                iceHit(ball, hit);
                ball.remove();
            }
        } else if (ball.getShooter() instanceof Player player && creatures.get(hit) instanceof Creatures.Creature creature
            && creature.thief != null) {
            creature.thief.startle(player);
        }
    }

    private void iceHit(Snowball ball, Entity hit) {
        Stage.particles(ball.getLocation(), Particle.SNOWFLAKE, 15, 0.2);
        Stage.sound(ball.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.4f, 1.6f);
        if (hit instanceof Player player && stage.present(player)) {
            player.damage(ICE_DAMAGE, ball.getShooter() instanceof LivingEntity shooter ? shooter : ball);
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ICE_SLOW_TICKS, 0));
        } else if (hit instanceof Villager villager && Stage.real(villager)) {
            snowedIn.cover(villager);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (stage.isHelper(event.getDamager())) {
            // Unser Feuerwerk ist nur zum Anschauen
            event.setCancelled(true);
            return;
        }
        Creatures.Creature attacker = creatures.get(source(event.getDamageSource()));
        if (attacker != null) {
            if (event.getEntity() instanceof AbstractVillager victim) {
                event.setCancelled(true);
                if (victim instanceof Villager villager && Stage.real(villager)) {
                    snowedIn.cover(villager);
                }
            } else if (event.getEntity() instanceof IronGolem golem) {
                event.setDamage(Math.clamp(golem.getHealth() - GOLEM_MIN_HEALTH, 0, event.getDamage()));
            } else if (!(event.getEntity() instanceof Player player)) {
                // Haustiere, Rahmen und Rüstungsständer gehören jemandem
                event.setCancelled(true);
            } else if (attacker.gift != null) {
                if (!attacker.gift.bites(player)) {
                    event.setCancelled(true);
                } else {
                    attacker.gift.bitten(player);
                }
            }
        }
        Creatures.Creature victim = creatures.get(event.getEntity());
        if (victim != null && victim.gift != null && !event.isCancelled()) {
            victim.gift.struck(event.getDamageSource().getCausingEntity());
        }
    }

    /** Zusammen mit den Eisbällen wären ganze Pfeile für ein Dorffest zu viel. */
    @EventHandler(ignoreCancelled = true)
    public void onArrow(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof AbstractArrow arrow && ours(arrow)) {
            arrow.setDamage(arrow.getDamage() * ARROW_DAMAGE);
        }
    }

    private static Entity source(DamageSource source) {
        return source.getCausingEntity() != null ? source.getCausingEntity() : source.getDirectEntity();
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onFire(EntityDamageEvent event) {
        Creatures.Creature creature = creatures.get(event.getEntity());
        if (creature == null || creature.kind != Kind.FROSTLING) {
            return;
        }
        switch (event.getCause()) {
            case FIRE, FIRE_TICK, LAVA, HOT_FLOOR, CAMPFIRE -> event.setDamage(event.getDamage() * 2);
            default -> { }
        }
    }

    // --------------------------------------------------------------- Anklicken

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        Entity target = event.getRightClicked();
        if (target instanceof Villager villager && snowedIn.covered(villager)) {
            event.setCancelled(true);
            snowedIn.free(villager);
            return;
        }
        Creatures.Creature creature = creatures.get(target);
        if (creature == null || !(creature.gift != null || creature.thief != null)) {
            return;
        }
        // Kein Anleinen, Füttern oder Benennen
        event.setCancelled(true);
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItem(event.getHand());
        if (creature.gift != null && held.getType() == Material.SHEARS) {
            Stage.sound(target.getLocation(), Sound.ITEM_SHEARS_SNIP, 0.6f, 1);
            player.swingHand(event.getHand());
            open(creature.mob, 2);
            creatures.vanish(creature.mob);
        } else if (creature.thief != null && held.getType() == Material.SWEET_BERRIES && creature.thief.befriend(player)) {
            player.swingHand(event.getHand());
            held.subtract();
            player.getInventory().setItem(event.getHand(), held);
        }
    }

    private static void open(Mob gift, int count) {
        for (int i = 0; i < count; i++) {
            gift.getWorld().dropItemNaturally(gift.getLocation(), Presents.gift());
        }
    }

    // ------------------------------------------------------------------- Beute

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onDeath(EntityDeathEvent event) {
        Creatures.Creature creature = creatures.get(event.getEntity());
        if (creature == null) {
            return;
        }
        List<ItemStack> drops = event.getDrops();
        drops.clear();
        switch (creature.kind) {
            case BITING_GIFT -> drops.add(Presents.gift());
            case COOKIE_THIEF -> {
                if (creature.thief.carrying()) {
                    drops.add(new ItemStack(Material.COOKIE));
                }
            }
            case FROSTLING -> {
                drops.add(new ItemStack(Material.SNOWBALL, 1 + Creatures.random(4)));
                if (Creatures.random(2) == 0) {
                    drops.add(new ItemStack(Material.PACKED_ICE, 1 + Creatures.random(2)));
                }
                if (Creatures.random(12) == 0) {
                    drops.add(new ItemStack(Material.BLUE_ICE));
                }
            }
            case SEASONAL -> drops.add(new ItemStack(Material.COOKIE, 1 + Creatures.random(3)));
            case CAPTAIN -> {
                drops.add(new ItemStack(Material.EMERALD, 2 + Creatures.random(3)));
                drops.add(Presents.coal());
            }
        }
        creatures.forget(creature);
    }

    @EventHandler
    public void onSplit(SlimeSplitEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(stage.kindKey)) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------- Leitplanken

    /** Eigene Mobs verändern keine Blöcke, auch nicht mit einem verirrten Pfeil. */
    @EventHandler(ignoreCancelled = true)
    public void onChangeBlock(EntityChangeBlockEvent event) {
        if (ours(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHanging(HangingBreakByEntityEvent event) {
        if (event.getRemover() != null && ours(event.getRemover())) {
            event.setCancelled(true);
        }
    }

    /** Boote und Loren melden sich nicht über den gewöhnlichen Schaden. */
    @EventHandler(ignoreCancelled = true)
    public void onVehicle(VehicleDamageEvent event) {
        if (event.getAttacker() != null && ours(event.getAttacker())) {
            event.setCancelled(true);
        }
    }

    /**
     * Beim Tanzen, Fliehen und Kämpfen zertritt niemand Äcker oder Schildkröteneier, ein Bewohner auch dann nicht, wenn er
     * erst nach einem Hüpfer landet.
     */
    @EventHandler(ignoreCancelled = true)
    public void onTrample(EntityInteractEvent event) {
        Material block = event.getBlock().getType();
        if ((block == Material.FARMLAND || block == Material.TURTLE_EGG)
            && (ours(event.getEntity()) || director.guided(event.getEntity())
                || event.getEntity() instanceof Villager villager && stage.dwellers.lively(villager))) {
            event.setCancelled(true);
        }
    }

    /** Wer auf Anweisung steht, hält nicht die Tür auf, durch die ihn sein eigener Weg führen würde. */
    @EventHandler(ignoreCancelled = true)
    public void onDoor(EntityInteractEvent event) {
        if (director.standing(event.getEntity()) && Tag.MOB_INTERACTABLE_DOORS.isTagged(event.getBlock().getType())) {
            event.setCancelled(true);
        }
    }

    private boolean ours(Entity entity) {
        return creatures.get(entity) != null || entity.getPersistentDataContainer().has(stage.funBallKey)
            || entity instanceof Projectile shot && shot.getShooter() instanceof Entity shooter
            && creatures.get(shooter) != null;
    }

    /** Eigene Mobs steigen nicht in Boote oder Loren. */
    @EventHandler(ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (creatures.get(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    /** Nichts davon wird gespeichert. Taucht doch einmal ein Rest auf, verschwindet er beim Laden. */
    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (stage.isHelper(entity) || entity.getPersistentDataContainer().has(stage.kindKey)
                && creatures.get(entity) == null) {
                entity.remove();
            }
        }
    }
}
