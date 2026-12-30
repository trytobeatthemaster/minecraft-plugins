package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Tactics;
import java.util.Comparator;
import java.util.function.BooleanSupplier;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Stray;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/** Frostling: hält Abstand, wirft Eisbälle und fürchtet Fackeln. */
final class FrostlingGoal extends CreatureGoal<Stray> {

    private static final double SIGHT = 16;
    private static final double LOSE_SIGHT = 28;
    private static final double TORCH_DISTANCE = 5;
    private static final int THROW_PAUSE = 45;

    private final Stage stage;
    private final boolean hunts;
    private final BooleanSupplier directed;
    private int nextThrow;
    private int nextThought;

    /** hunts: sucht sich selbst Ziele. directed: folgt gerade der Regie, dann hält er sich zurück. */
    FrostlingGoal(Stage stage, Stray frostling, boolean hunts, BooleanSupplier directed) {
        super(stage.plugin, frostling, Stray.class, "frostling");
        this.stage = stage;
        this.hunts = hunts;
        this.directed = directed;
    }

    @Override
    public boolean shouldActivate() {
        if (directed.getAsBoolean()) {
            return false;
        }
        LivingEntity target = mob.getTarget();
        if (target != null && (!target.isValid() || target.getWorld() != mob.getWorld()
            || target.getLocation().distance(mob.getLocation()) > LOSE_SIGHT
            || target instanceof Player player && !stage.vulnerable(player))) {
            mob.setTarget(null);
            target = null;
        }
        if (target == null && hunts && Stage.now() >= nextThought) {
            nextThought = Stage.now() + 20;
            target = stage.playersNear(mob.getLocation(), SIGHT).stream()
                .filter(stage::vulnerable).filter(mob::hasLineOfSight)
                .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(mob.getLocation())))
                .orElse(null);
            if (target != null) {
                mob.setTarget(target);
            }
        }
        return mob.getTarget() != null;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        int now = Stage.now();
        double distance = target.getLocation().distance(mob.getLocation());
        boolean torch = target instanceof Player player && holdsTorch(player);
        boolean sees = mob.hasLineOfSight(target);
        mob.lookAt(target);
        if (now >= nextThought) {
            nextThought = now + 8;
            Tactics.Move move = !sees && !torch ? Tactics.Move.APPROACH
                : Tactics.keep(distance, torch ? TORCH_DISTANCE + 2 : 6, torch ? TORCH_DISTANCE + 7 : 10);
            switch (move) {
                case APPROACH -> mob.getPathfinder().moveTo(target, 1.1);
                case HOLD -> mob.getPathfinder().stopPathfinding();
                case BACK_OFF -> {
                    Location away = CookieThiefGoal.away(mob.getLocation(), target.getLocation(), 7);
                    if (away != null) {
                        mob.getPathfinder().moveTo(away, torch ? 1.5 : 1.25);
                    }
                }
            }
        }
        if (sees && now >= nextThrow && distance <= SIGHT) {
            nextThrow = now + THROW_PAUSE + Creatures.random(15);
            throwIce(target, distance);
        }
    }

    private void throwIce(LivingEntity target, double distance) {
        Vector way = target.getEyeLocation().toVector().subtract(mob.getEyeLocation().toVector());
        way.normalize().multiply(1.1).setY(way.getY() + distance * 0.018);
        Snowball ball = mob.launchProjectile(Snowball.class, way);
        ball.setItem(new ItemStack(Material.PACKED_ICE));
        ball.setPersistent(false);
        ball.getPersistentDataContainer().set(stage.iceBallKey, PersistentDataType.BOOLEAN, true);
        mob.swingMainHand();
        Stage.sound(mob.getLocation(), Sound.ENTITY_SNOW_GOLEM_SHOOT, 0.5f, 1.3f);
    }

    static boolean holdsTorch(Player player) {
        return torch(player.getInventory().getItemInMainHand().getType())
            || torch(player.getInventory().getItemInOffHand().getType());
    }

    private static boolean torch(Material material) {
        return material.name().endsWith("TORCH") && material != Material.REDSTONE_TORCH;
    }
}
