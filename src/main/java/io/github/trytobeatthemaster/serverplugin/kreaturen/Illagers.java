package io.github.trytobeatthemaster.serverplugin.kreaturen;

import com.destroystokyo.paper.entity.ai.GoalKey;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Tactics;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Illager;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Illager außerhalb von Überfällen und Ereignissen: Wer zuerst einen Spieler sieht, bläst ins Horn. Danach kämpft die
 * Gruppe abgestimmt. Wer allein und schwer verletzt ist, läuft davon.
 */
final class Illagers implements Listener {

    private static final int HORN_TICKS = 40;
    private static final int CALL_RADIUS = 24;
    private static final int HESITATE_TICKS = 3 * 20;
    private static final int FLEE_TICKS = 15 * 20;
    private static final int ORDER_PAUSE = 12;
    private static final int CALM_SECONDS = 15;

    private static final class Squad {
        final List<Illager> members = new ArrayList<>();
        Illager leader;
        Player target;
        /** Tick, an dem der Hornstoß endet, 0 wenn er vorbei ist */
        int hornUntil;
        int calm;
        int seconds;
    }

    private final Stage stage;
    private final Bubbles bubbles;
    private final Director director;
    private final Creatures creatures;
    private final GoalKey<Pillager> archerKey;
    private final Map<UUID, Squad> squads = new HashMap<>();
    private final Map<UUID, Integer> fleeing = new HashMap<>();

    Illagers(Stage stage, Bubbles bubbles, Director director, Creatures creatures) {
        this.stage = stage;
        this.bubbles = bubbles;
        this.director = director;
        this.creatures = creatures;
        archerKey = GoalKey.of(Pillager.class, new NamespacedKey(stage.plugin, "schuetze"));
    }

    /** Fremde nur in der Survival-Welt. Überfälle und unsere Ereignisse haben ihre eigenen Regeln. */
    private boolean concerns(Illager illager) {
        Creatures.Creature creature = creatures.get(illager);
        return illager.getRaid() == null && (creature == null ? stage.home(illager.getWorld()) : !creature.event);
    }

    // -------------------------------------------------------------------- Horn

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof Illager illager) || !(event.getTarget() instanceof Player player)
            || !concerns(illager)) {
            return;
        }
        if (fleeing.containsKey(illager.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        Squad squad = squads.get(illager.getUniqueId());
        if (squad == null) {
            squad = nearbySquad(illager);
            if (squad != null && squad.hornUntil == 0) {
                // Der Kampf läuft schon, also ohne weiteres Horn mitmachen
                join(squad, illager);
                arm(illager);
                return;
            }
        }
        if (squad == null) {
            squad = new Squad();
            squad.target = player;
            squad.hornUntil = Stage.now() + HORN_TICKS;
            join(squad, illager);
            blowHorn(illager, player);
        }
        if (squad.hornUntil > 0) {
            event.setCancelled(true);
        }
    }

    /** Gruppe in Rufweite, die schon alarmiert ist oder gerade gerufen wird. */
    private Squad nearbySquad(Illager illager) {
        return squads.values().stream().filter(squad -> squad.members.stream().anyMatch(member -> member.isValid()
            && member.getWorld() == illager.getWorld()
            && member.getLocation().distance(illager.getLocation()) <= CALL_RADIUS)).findFirst().orElse(null);
    }

    private void blowHorn(Illager illager, Player player) {
        director.assign(illager, Director.Duty.watch(player), HORN_TICKS, () -> { });
        bubbles.alert(illager, HORN_TICKS);
        Stage.sound(illager.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_2, 0.6f, 0.9f);
    }

    private void join(Squad squad, Illager illager) {
        squad.members.add(illager);
        squads.put(illager.getUniqueId(), squad);
        if (squad.leader == null || illager.isPatrolLeader() && !squad.leader.isPatrolLeader()) {
            squad.leader = illager;
        }
    }

    /** Das Horn hat gerufen: Alle in der Nähe greifen gemeinsam an. */
    private void muster(Squad squad) {
        squad.hornUntil = 0;
        Illager caller = squad.members.getFirst();
        Location spot = caller.getLocation();
        Collection<Illager> near = spot.getWorld().getNearbyEntitiesByType(Illager.class, spot, CALL_RADIUS,
            illager -> concerns(illager) && !fleeing.containsKey(illager.getUniqueId()));
        for (Illager illager : near) {
            if (!squads.containsKey(illager.getUniqueId())) {
                join(squad, illager);
            }
        }
        for (Illager illager : squad.members) {
            illager.setTarget(squad.target);
            arm(illager);
        }
        bubbles.say(squad.leader, Line.GANG);
    }

    /** Schützen halten Abstand, solange die Gruppe groß genug ist. */
    private void arm(Illager illager) {
        if (illager instanceof Pillager archer && !Bukkit.getMobGoals().hasGoal(archer, archerKey)) {
            Bukkit.getMobGoals().addGoal(archer, 1, new ArcherGoal(stage, archer, new Spacing(archer),
                () -> inSquad(archer) && !director.busy(archer)));
        }
    }

    private boolean inSquad(Illager illager) {
        Squad squad = squads.get(illager.getUniqueId());
        return squad != null && squad.members.size() >= Tactics.SQUAD_SIZE;
    }

    /** Alle paar Ticks: Hornstöße beenden, Flüchtende verfolgen. */
    void fastTick() {
        int now = Stage.now();
        for (Squad squad : List.copyOf(new HashSet<>(squads.values()))) {
            if (squad.hornUntil > 0 && now >= squad.hornUntil && squad.members.getFirst().isValid()) {
                if (stage.vulnerable(squad.target)
                    && squad.target.getWorld() == squad.members.getFirst().getWorld()) {
                    muster(squad);
                } else {
                    dissolve(squad);
                }
            }
        }
        for (UUID id : List.copyOf(fleeing.keySet())) {
            Entity entity = Bukkit.getEntity(id);
            if (!(entity instanceof Illager illager)) {
                fleeing.remove(id);
            } else {
                Stage.particles(illager.getEyeLocation().add(0, 0.3, 0), Particle.SPLASH, 3, 0.2);
                if (now >= fleeing.get(id)) {
                    escape(illager);
                }
            }
        }
    }

    /** Jede Sekunde. */
    void tick() {
        for (Squad squad : List.copyOf(new HashSet<>(squads.values()))) {
            tick(squad);
        }
        // Unseren eigenen fehlt die Zielsuche, damit sie Dorfbewohner in Ruhe lassen
        for (Creatures.Creature creature : creatures.all()) {
            if (!creature.event && creature.mob instanceof Illager illager && illager.getTarget() == null
                && !director.busy(illager)) {
                stage.playersNear(illager.getLocation(), 18).stream()
                    .filter(stage::vulnerable).filter(illager::hasLineOfSight)
                    .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(illager.getLocation())))
                    .ifPresent(illager::setTarget);
            }
        }
    }

    private void tick(Squad squad) {
        squad.seconds++;
        for (Illager member : List.copyOf(squad.members)) {
            if (!member.isValid() || member.getRaid() != null) {
                squad.members.remove(member);
                squads.remove(member.getUniqueId());
            }
        }
        if (squad.members.isEmpty()) {
            return;
        }
        if (!squad.leader.isValid()) {
            squad.leader = squad.members.getFirst();
            squad.members.forEach(this::hesitate);
            bubbles.say(squad.leader, Line.GANG_RETREAT);
            return;
        }
        if (squad.hornUntil > 0) {
            return;
        }
        boolean fighting = squad.members.stream().anyMatch(member -> member.getTarget() instanceof Player);
        squad.calm = fighting ? 0 : squad.calm + 1;
        if (squad.calm >= CALM_SECONDS) {
            dissolve(squad);
        } else if (fighting && squad.members.size() >= Tactics.SQUAD_SIZE && squad.seconds % ORDER_PAUSE == 0) {
            bubbles.say(squad.leader, Line.GANG);
        }
    }

    /** Ohne Anführung wissen sie kurz nicht weiter. */
    private void hesitate(Illager member) {
        director.assign(member, new Director.Duty(() -> null, 0, 1, null), HESITATE_TICKS, () -> { });
        Stage.particles(member.getEyeLocation().add(0, 0.4, 0), Particle.SPLASH, 8, 0.2);
    }

    private void dissolve(Squad squad) {
        for (Illager member : squad.members) {
            squads.remove(member.getUniqueId());
            Creatures.Creature own = creatures.get(member);
            if (member instanceof Pillager archer && own == null) {
                Bukkit.getMobGoals().removeGoal(archer, archerKey);
            }
        }
    }

    // ------------------------------------------------------------------ Flucht

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Illager illager) || !concerns(illager)) {
            return;
        }
        Squad squad = squads.get(illager.getUniqueId());
        if (squad != null && squad.hornUntil > 0) {
            // Mitten im Hornstoß getroffen: Niemand kommt, er kämpft allein weiter
            squad.hornUntil = 0;
            director.release(illager);
            Player target = squad.target;
            Bukkit.getScheduler().runTask(stage.plugin, () -> {
                if (illager.isValid() && stage.vulnerable(target) && target.getWorld() == illager.getWorld()) {
                    illager.setTarget(target);
                }
            });
            return;
        }
        double health = illager.getHealth() - event.getFinalDamage();
        if (!fleeing.containsKey(illager.getUniqueId()) && replaceable(illager) && nearbyPlayer(illager) != null
            && Tactics.givesUp(health, illager.getAttribute(Attribute.MAX_HEALTH).getValue(), comrades(illager))) {
            flee(illager);
        }
    }

    /**
     * Nur gewöhnliche Pillager geben auf und verschwinden. Magier, Diener und Anführer nähmen seltene Beute mit, und wer
     * einen Namen trägt, gehört jemandem.
     */
    private boolean replaceable(Illager illager) {
        return creatures.get(illager) != null
            || illager instanceof Pillager && !illager.isPatrolLeader() && illager.customName() == null;
    }

    private int comrades(Illager illager) {
        return illager.getWorld().getNearbyEntitiesByType(Illager.class, illager.getLocation(), CALL_RADIUS,
            other -> other != illager && other.isValid()).size();
    }

    private Player nearbyPlayer(Mob mob) {
        return stage.playersNear(mob.getLocation(), 32).stream()
            .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(mob.getLocation()))).orElse(null);
    }

    private void flee(Illager illager) {
        fleeing.put(illager.getUniqueId(), Stage.now() + FLEE_TICKS);
        Squad squad = squads.remove(illager.getUniqueId());
        if (squad != null) {
            squad.members.remove(illager);
        }
        illager.setTarget(null);
        bubbles.announce(illager, Layer.EVERYDAY, null, Line.GANG_RETREAT);
        illager.getWorld().dropItemNaturally(illager.getLocation(), new ItemStack(Material.EMERALD, 1 + Creatures.random(2)));
        illager.getWorld().dropItemNaturally(illager.getLocation(), new ItemStack(Material.COOKIE, 1 + Creatures.random(3)));
        director.assign(illager, new Director.Duty(() -> {
            Player player = nearbyPlayer(illager);
            return player == null ? null : CookieThiefGoal.away(illager.getLocation(), player.getLocation(), 10);
        }, 1, 1.25, null));
    }

    private void escape(Illager illager) {
        fleeing.remove(illager.getUniqueId());
        director.release(illager);
        Stage.particles(illager.getLocation().add(0, 1, 0), Particle.CLOUD, 15, 0.3);
        creatures.remove(illager);
    }

    /** Fremde Illager bekommen beim Abschalten ihr normales Verhalten zurück. */
    void disable() {
        List.copyOf(new HashSet<>(squads.values())).forEach(this::dissolve);
        fleeing.clear();
    }
}
