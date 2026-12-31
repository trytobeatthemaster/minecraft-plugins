package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/** Dorfbewohner und Golems: Schneebälle, Dank, Alarm und ein paar Worte zwischendurch. */
final class VillageLife implements Listener {

    private static final int HELP_RADIUS = 12;
    private static final int THANKS_PAUSE = 10 * 60 * 20;
    private static final int ALARM_RADIUS = 16;
    private static final int GOLEM_RADIUS = 32;
    private static final int ALARM_PAUSE = 12 * 20;
    private static final int KIDS_RADIUS = 8;
    private static final int MAX_THROWS = 3;
    /** Im Schnitt ein Spruch alle anderthalb Minuten, wenn jemand neben Dorfbewohnern steht. */
    private static final int CHAT_CHANCE = 90;

    private final Stage stage;
    private final Bubbles bubbles;
    private final Director director;
    private final Creatures creatures;
    private final Cooldowns<UUID> thanks = new Cooldowns<>();
    private final Cooldowns<UUID> alarmed = new Cooldowns<>();

    VillageLife(Stage stage, Bubbles bubbles, Director director, Creatures creatures) {
        this.stage = stage;
        this.bubbles = bubbles;
        this.director = director;
        this.creatures = creatures;
    }

    // ------------------------------------------------------------- Schneebälle

    @EventHandler(ignoreCancelled = true)
    public void onSnowball(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball ball) || !(ball.getShooter() instanceof Player player)
            || !stage.present(player) || !stage.home(player.getWorld())) {
            return;
        }
        Entity hit = event.getHitEntity();
        if (hit instanceof Villager villager && Stage.real(villager) && stage.settings.villagers()
            && !stage.dwellers.untouched(villager)) {
            // Abbrechen, sonst zählt der Ball als Angriff und schadet dem Ruf
            catchBall(event);
            String own = stage.dwellers.reply(villager, Dwellers.Occasion.SCHNEEBALL, player);
            if (own == null) {
                bubbles.answer(villager, null, Line.SNOWBALL, player);
            } else {
                bubbles.answer(villager, null, own, player);
            }
            Stage.sound(villager.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.6f, 1.2f);
            throwBack(villager, player, 20, false);
            villagers(villager.getLocation(), KIDS_RADIUS).stream()
                .filter(child -> !child.isAdult() && child != villager && !child.isSleeping())
                .limit(MAX_THROWS - 1).forEach(child -> throwBack(child, player, 25 + Creatures.random(15), false));
        } else if (hit instanceof IronGolem golem && Stage.real(golem) && stage.settings.golems()) {
            catchBall(event);
            bubbles.answer(golem, null, Line.GOLEM, player);
            throwBack(golem, player, 20, true);
        }
    }

    private static void catchBall(ProjectileHitEvent event) {
        event.setCancelled(true);
        Stage.particles(event.getEntity().getLocation(), Particle.ITEM_SNOWBALL, 12, 0.2);
        event.getEntity().remove();
    }

    private void throwBack(Mob thrower, Player player, int delay, boolean big) {
        if (!director.busy(thrower) && !(thrower instanceof Villager villager && villager.isTrading())) {
            director.assign(thrower, Director.Duty.watch(player), delay + 10, () -> { });
        }
        Bukkit.getScheduler().runTaskLater(stage.plugin, () -> {
            if (thrower.isValid() && player.isValid() && stage.present(player) && player.getWorld() == thrower.getWorld()
                && player.getLocation().distance(thrower.getLocation()) < 24) {
                lob(stage, thrower, player.getEyeLocation(), big);
            }
        }, delay);
    }

    /** Wirft einen harmlosen Schneeball im Bogen. */
    static void lob(Stage stage, LivingEntity thrower, Location target, boolean big) {
        Vector way = target.toVector().subtract(thrower.getEyeLocation().toVector());
        double distance = way.length();
        way.normalize().multiply(big ? 1.2 : 0.9).setY(way.getY() + distance * (big ? 0.015 : 0.025));
        Snowball ball = thrower.launchProjectile(Snowball.class, way);
        ball.setPersistent(false);
        ball.getPersistentDataContainer().set(stage.funBallKey, PersistentDataType.BOOLEAN, big);
        if (big) {
            ball.setItem(new ItemStack(Material.SNOW_BLOCK));
        }
        thrower.swingMainHand();
        Stage.sound(thrower.getLocation(), big ? Sound.ENTITY_IRON_GOLEM_ATTACK : Sound.ENTITY_SNOWBALL_THROW, 0.6f,
            big ? 0.6f : 1);
    }

    /**
     * Unsere Bälle sind kein Angriff, sonst ginge ein getroffener Hund auf den Werfer los. Der große vom Golem schubst
     * Spieler ein wenig.
     */
    @EventHandler(ignoreCancelled = true)
    public void onFunBall(ProjectileHitEvent event) {
        Boolean big = event.getEntity().getPersistentDataContainer().get(stage.funBallKey, PersistentDataType.BOOLEAN);
        if (big == null || event.getHitEntity() == null) {
            return;
        }
        catchBall(event);
        if (big && event.getHitEntity() instanceof Player player
            && event.getEntity().getShooter() instanceof IronGolem golem) {
            Stage.particles(player.getLocation().add(0, 1, 0), Particle.ITEM_SNOWBALL, 60, 0.5);
            Stage.sound(player.getLocation(), Sound.BLOCK_SNOW_BREAK, 0.6f, 0.5f);
            Vector push = player.getLocation().toVector().subtract(golem.getLocation().toVector()).setY(0);
            if (push.lengthSquared() > 0.01) {
                player.setVelocity(player.getVelocity().add(push.normalize().multiply(0.5).setY(0.25)));
            }
        }
    }

    // -------------------------------------------------------------------- Dank

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player player = event.getEntity().getKiller();
        if (!stage.settings.villagers() || player == null || !stage.plays(player)
            || !(event.getEntity() instanceof Enemy)) {
            return;
        }
        int now = Stage.now();
        if (!thanks.ready(player.getUniqueId(), now)) {
            return;
        }
        nearestFree(event.getEntity().getLocation(), HELP_RADIUS).ifPresent(villager -> {
            thanks.block(player.getUniqueId(), now, THANKS_PAUSE);
            director.assign(villager, new Director.Duty(player::getLocation, 3, 0.8, player::getEyeLocation), 10 * 20,
                () -> thank(villager, player));
        });
    }

    private void thank(Villager villager, Player player) {
        if (!stage.plays(player) || player.getWorld() != villager.getWorld()) {
            director.release(villager);
            return;
        }
        String own = stage.dwellers.reply(villager, Dwellers.Occasion.DANK, player);
        if (own == null) {
            bubbles.announce(villager, Layer.EVERYDAY, null, Line.THANKS);
        } else {
            bubbles.announce(villager, Layer.EVERYDAY, null, own);
        }
        Stage.particles(villager.getLocation().add(0, 2, 0), Particle.HEART, 5, 0.4);
        Stage.sound(villager.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 0.6f, 1.1f);
        Presents.toss(villager.getEyeLocation(), player.getLocation(), Presents.thanks());
        Bukkit.getScheduler().runTaskLater(stage.plugin, () -> director.release(villager), 40);
    }

    private List<Villager> villagers(Location spot, double radius) {
        return Stage.villagers(spot, radius).stream().filter(villager -> !stage.dwellers.untouched(villager)).toList();
    }

    private Optional<Villager> nearestFree(Location spot, double radius) {
        return villagers(spot, radius).stream()
            .filter(villager -> villager.isAdult() && !villager.isSleeping() && !villager.isTrading()
                && !director.busy(villager))
            .min(Comparator.comparingDouble(villager -> villager.getLocation().distanceSquared(spot)));
    }

    // ------------------------------------------------------------------- Alarm

    /** Jede Sekunde. */
    void tick() {
        int now = Stage.now();
        if (now % (60 * 20) < 20) {
            thanks.prune(now);
            alarmed.prune(now);
        }
        for (Creatures.Creature creature : creatures.all()) {
            if (creature.kind.gang() && stage.home(creature.mob.getWorld())
                && !stage.playersNear(creature.mob.getLocation(), 48).isEmpty()) {
                raiseAlarm(creature.mob, now);
            }
        }
        if (stage.settings.villagers()) {
            chat();
        }
    }

    private void raiseAlarm(Mob foe, int now) {
        Location spot = foe.getLocation();
        List<Villager> villagers = villagers(spot, ALARM_RADIUS);
        if (villagers.isEmpty()) {
            return;
        }
        IronGolem golem = Stage.golems(spot, GOLEM_RADIUS).stream()
            .min(Comparator.comparingDouble(candidate -> candidate.getLocation().distanceSquared(spot))).orElse(null);
        if (golem != null && stage.settings.golems() && golem.getTarget() == null) {
            golem.setTarget(foe);
        }
        if (!stage.settings.villagers()) {
            return;
        }
        for (Villager villager : villagers) {
            if (villager.isSleeping() || !alarmed.use(villager.getUniqueId(), now, ALARM_PAUSE)) {
                continue;
            }
            Stage.particles(villager.getEyeLocation().add(0, 0.4, 0), Particle.SPLASH, 12, 0.2);
            String own = stage.dwellers.reply(villager, Dwellers.Occasion.ALARM, null);
            if (own == null) {
                bubbles.say(villager, Line.ALARM);
            } else {
                bubbles.speak(villager, Layer.EVERYDAY, null, own, bubbles.audience(villager));
            }
            // In einem Ereignis sagt schon die Gruppe, wohin
            if (director.busy(villager)) {
                continue;
            }
            Location home = villager.getMemory(MemoryKey.HOME);
            if (golem != null) {
                director.assign(villager, new Director.Duty(golem::getLocation, 3, 0.9, foe::getLocation), 8 * 20, () -> { });
            } else if (home != null && home.getWorld() == villager.getWorld()) {
                director.assign(villager, new Director.Duty(() -> home, 2, 0.9, null), 10 * 20, () -> { });
            }
        }
    }

    // ----------------------------------------------------------------- Gerede

    private void chat() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (stage.present(player) && stage.home(player.getWorld()) && bubbles.quiet(player)
                && ThreadLocalRandom.current().nextInt(CHAT_CHANCE) == 0) {
                nearestFree(player.getLocation(), 8).filter(villager -> !stage.dwellers.lively(villager)).ifPresent(villager -> {
                    bubbles.say(villager, Line.EVERYDAY);
                    Stage.sound(villager.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 0.4f, 1);
                });
            }
        }
    }

    /** Aufgestellte Wichtel und Weihnachtsmänner antworten, erkannt am Namen. */
    @EventHandler(ignoreCancelled = true)
    public void onTalk(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !stage.settings.villagers() || !stage.home(event.getPlayer().getWorld())
            || !(event.getRightClicked() instanceof Mannequin figure) || figure.customName() == null) {
            return;
        }
        String name = PlainTextComponentSerializer.plainText().serialize(figure.customName());
        switch (name) {
            case "Wichtel" -> bubbles.answer(figure, null, Line.ELF, event.getPlayer());
            case "Weihnachtsmann" -> bubbles.answer(figure, null, Line.SANTA, event.getPlayer());
            default -> { }
        }
    }
}
