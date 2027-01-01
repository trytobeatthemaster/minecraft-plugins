package io.github.trytobeatthemaster.serverplugin.kreaturen;

import com.destroystokyo.paper.entity.Pathfinder;
import com.destroystokyo.paper.entity.ai.GoalKey;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Villager;

/**
 * Regie: schickt Figuren an einen Platz und lässt sie dort stehen, danach machen sie weiter wie immer.
 * Dorfbewohner werden von ihrem eigenen Gehirn gesteuert, deshalb wird der Weg erneuert, sobald es ihn ersetzt hat.
 * Alles hier wirkt nur vorübergehend und wird nicht mit der Figur gespeichert.
 *
 * <p>Je Figur gilt eine Anweisung, und nur wer sie gegeben hat, nimmt sie zurück. Der Vorrang: Anweisungen aus diesem Paket
 * (Fest, Raub, Alarm, Dank) gelten sofort. Alle anderen (Raucherpause, Förster, Handlungen der Bewohner) bekommen eine
 * Figur nur, wenn sie {@link #available} ist. Bewohner geben dafür ihren Alltag auf, ihre Gespräche und Aufträge nicht.
 */
public final class Director {

    static final int INTERVAL = 5;
    private static final int FOREVER = Integer.MAX_VALUE;
    /** Eine Wegsuche kostet bis zu 1 ms, öfter bringt nichts */
    private static final int RENEW_TICKS = 10;
    private static final double SAME_GOAL_SQUARED = 4;
    private static final Object CREATURES = new Object();

    /**
     * Regieanweisung.
     *
     * @param place wohin, null lässt die Figur dort, wo sie ist
     * @param near  so nah reicht
     * @param look  wohin sie am Platz schaut, null wenn egal
     */
    public record Duty(Supplier<Location> place, double near, double speed, Supplier<Location> look) {

        static Duty watch(Entity target) {
            return new Duty(() -> null, 0, 1, () -> target instanceof LivingEntity living
                ? living.getEyeLocation() : target.getLocation());
        }
    }

    private static final class Task {
        final Object owner;
        final Mob mob;
        final Duty duty;
        final int until;
        final Runnable arrived;
        boolean reached;
        boolean standing;
        int renewAt;

        Task(Object owner, Mob mob, Duty duty, int until, Runnable arrived) {
            this.owner = owner;
            this.mob = mob;
            this.duty = duty;
            this.until = until;
            this.arrived = arrived;
        }
    }

    /** Hält eigene Ziele der Figur vom Laufen ab, solange die Regie das Sagen hat. */
    private final class HoldGoal extends CreatureGoal<Mob> {
        HoldGoal(Mob mob) {
            super(stage.plugin, mob, Mob.class, "regie");
        }

        @Override
        public boolean shouldActivate() {
            return tasks.containsKey(mob.getUniqueId());
        }
    }

    private final Stage stage;
    private final NamespacedKey stillKey;
    private final Map<UUID, Task> tasks = new HashMap<>();
    private final Trapdoors trapdoors;

    Director(Stage stage) {
        this.stage = stage;
        this.stillKey = new NamespacedKey(stage.plugin, "steht");
        trapdoors = new Trapdoors(stage.plugin.getLogger());
    }

    void assign(Mob mob, Duty duty) {
        assign(mob, duty, FOREVER, () -> { });
    }

    /** arrived läuft einmal beim Ankommen. Danach bleibt die Figur bis zum Ende der Zeit am Platz. */
    void assign(Mob mob, Duty duty, int ticks, Runnable arrived) {
        put(new Task(CREATURES, mob, duty, ticks == FOREVER ? FOREVER : Stage.now() + ticks, arrived));
    }

    /** Für andere Pakete, gilt bis {@link #release(Object, Mob)}. false, wenn die Figur gerade nicht {@link #available} ist. */
    public boolean assign(Object owner, Mob mob, Duty duty) {
        if (!available(owner, mob)) {
            return false;
        }
        if (mob instanceof Villager villager && !holds(owner, mob)) {
            stage.dwellers.lend(villager, owner);
        }
        put(new Task(owner, mob, duty, FOREVER, () -> { }));
        return true;
    }

    private void put(Task task) {
        Mob mob = task.mob;
        if (tasks.put(mob.getUniqueId(), task) == null) {
            trapdoors.avoid(mob);
            if (!(mob instanceof Villager)) {
                Bukkit.getMobGoals().addGoal(mob, 0, new HoldGoal(mob));
            }
        }
        if (mob instanceof Villager villager && villager.isSleeping()) {
            villager.wakeup();
        }
        step(task);
    }

    /** Hat eine Anweisung aus diesem Paket. */
    boolean busy(Entity mob) {
        return holds(CREATURES, mob);
    }

    /** Hat irgendeine Anweisung. */
    boolean guided(Entity mob) {
        return tasks.containsKey(mob.getUniqueId());
    }

    private boolean holds(Object owner, Entity mob) {
        Task task = tasks.get(mob.getUniqueId());
        return task != null && task.owner == owner;
    }

    /** Gehört schon diesem Besitzer oder ließe sich jetzt von ihm übernehmen. */
    public boolean available(Object owner, Mob mob) {
        Task task = tasks.get(mob.getUniqueId());
        if (task != null && task.owner == owner) {
            return true;
        }
        Object holder = task == null ? null : task.owner;
        return mob instanceof Villager villager ? stage.dwellers.spares(villager, owner, holder) : holder == null;
    }

    /** Steht auf Anweisung an seinem Platz. */
    boolean standing(Entity mob) {
        Task task = tasks.get(mob.getUniqueId());
        return task != null && task.standing;
    }

    /** Jemand anderes hat gerade das Sagen. */
    public boolean claimed(Object owner, Entity mob) {
        Task task = tasks.get(mob.getUniqueId());
        return task != null && task.owner != owner;
    }

    void release(Mob mob) {
        release(CREATURES, mob);
    }

    public void release(Object owner, Mob mob) {
        Task task = tasks.get(mob.getUniqueId());
        if (task != null && task.owner == owner) {
            tasks.remove(mob.getUniqueId());
            relax(mob);
        }
    }

    void releaseAll() {
        List.copyOf(tasks.values()).forEach(task -> release(task.owner, task.mob));
    }

    private void relax(Mob mob) {
        still(mob, stillKey, false);
        mob.getPathfinder().stopPathfinding();
        GoalKey<Mob> key = GoalKey.of(Mob.class, new NamespacedKey(stage.plugin, "regie"));
        Bukkit.getMobGoals().removeGoal(mob, key);
    }

    /** Jeden Tick, sonst gewinnt beim Schauen das Gehirn. */
    void tick() {
        int now = Stage.now();
        for (Task task : List.copyOf(tasks.values())) {
            // Während des Durchlaufs kann eine Anweisung schon ersetzt worden sein
            if (tasks.get(task.mob.getUniqueId()) != task) {
                continue;
            }
            if (!task.mob.isValid()) {
                tasks.remove(task.mob.getUniqueId());
            } else if (now >= task.until) {
                release(task.owner, task.mob);
            } else {
                try {
                    step(task);
                } catch (RuntimeException e) {
                    // Eine kaputte Anweisung darf die übrigen nicht anhalten
                    release(task.owner, task.mob);
                    stage.plugin.getLogger().log(Level.WARNING, "Regieanweisung abgebrochen", e);
                }
            }
        }
    }

    private void step(Task task) {
        Mob mob = task.mob;
        Location place = task.duty.place().get();
        Location look = task.duty.look() == null ? null : task.duty.look().get();
        if (elsewhere(place, mob) || elsewhere(look, mob)) {
            // Das Gegenüber hat die Welt gewechselt
            release(task.owner, mob);
            return;
        }
        if (place != null && flatDistance(place, mob.getLocation()) > task.duty.near()) {
            task.standing = false;
            still(mob, stillKey, false);
            if (Stage.now() >= task.renewAt && !heading(mob, place)) {
                task.renewAt = Stage.now() + RENEW_TICKS;
                mob.getPathfinder().moveTo(place, task.duty.speed());
            }
            return;
        }
        if (!task.standing) {
            // Nur einmal: Das Gehirn eines Dorfbewohners sucht sofort einen neuen Weg. Den darf er behalten, er kommt ja
            // nicht von der Stelle. In jedem Tick abzubrechen hieße, in jedem Tick neu suchen zu lassen
            task.standing = true;
            mob.getPathfinder().stopPathfinding();
        }
        still(mob, stillKey, true);
        if (look != null) {
            mob.lookAt(look, 30, 40);
        }
        if (!task.reached) {
            task.reached = true;
            task.arrived.run();
        }
    }

    /** Ist schon dorthin unterwegs. */
    private static boolean heading(Mob mob, Location place) {
        Pathfinder.PathResult path = mob.getPathfinder().getCurrentPath();
        Location end = path == null ? null : path.getFinalPoint();
        return end != null && end.distanceSquared(place) < SAME_GOAL_SQUARED;
    }

    private static boolean elsewhere(Location spot, Mob mob) {
        return spot != null && spot.getWorld() != mob.getWorld();
    }

    public static double flatDistance(Location a, Location b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()) + Math.max(0, Math.abs(a.getY() - b.getY()) - 3);
    }

    /**
     * Nimmt der Figur die Geschwindigkeit und die Sprungkraft, sonst hüpft sie vor jeder Stufe, über die ihr eigener Weg
     * führt. Beides ist flüchtig und übersteht kein Speichern.
     */
    static void still(LivingEntity figure, NamespacedKey key, boolean on) {
        paralyse(figure.getAttribute(Attribute.MOVEMENT_SPEED), key, on);
        paralyse(figure.getAttribute(Attribute.JUMP_STRENGTH), key, on);
    }

    private static void paralyse(AttributeInstance strength, NamespacedKey key, boolean on) {
        if (strength == null || on == (strength.getModifier(key) != null)) {
            return;
        }
        if (on) {
            strength.addTransientModifier(new AttributeModifier(key, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        } else {
            strength.removeModifier(key);
        }
    }
}
