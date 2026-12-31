package io.github.trytobeatthemaster.serverplugin.kreaturen;

import com.destroystokyo.paper.entity.RangedEntity;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Tactics;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.util.Vector;

/** Schütze in der Gruppe: bleibt auf 10 bis 14 Blöcke Abstand und wechselt nach jedem Schuss die Seite. */
final class ArcherGoal extends CreatureGoal<Pillager> {

    private static final double MIN = 10;
    private static final double MAX = 14;
    private static final double RANGE = 32;
    private static final int LOAD_TICKS = 30;
    private static final int AIM_TICKS = 15;
    private static final int DODGE_TICKS = 30;

    private enum Bow { EMPTY, LOADING, READY }

    private final Stage stage;
    private final BooleanSupplier active;
    private int side = Creatures.random(2) == 0 ? 1 : -1;
    private int loadedAt;
    private int dodgeUntil;
    private int nextThought;
    /** Eigener Merker, weil isChargingAttack() außerhalb des Spielziels nicht verlässlich ist */
    private Bow bow = Bow.EMPTY;

    ArcherGoal(Stage stage, Pillager pillager, BooleanSupplier active) {
        super(stage.plugin, pillager, Pillager.class, "schuetze");
        this.stage = stage;
        this.active = active;
    }

    @Override
    public boolean shouldActivate() {
        return active.getAsBoolean() && mob.getTarget() instanceof Player player && stage.vulnerable(player)
            && player.getWorld() == mob.getWorld() && player.getLocation().distance(mob.getLocation()) <= RANGE
            && mob.getEquipment().getItemInMainHand().getType() == Material.CROSSBOW;
    }

    @Override
    public void start() {
        bow = Bow.EMPTY;
        mob.setAggressive(true);
    }

    @Override
    public void stop() {
        mob.setChargingAttack(false);
        load(false);
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        int now = Stage.now();
        boolean sees = mob.hasLineOfSight(target);
        mob.lookAt(target);
        if (now >= nextThought) {
            nextThought = now + 8;
            move(target, sees, now);
        }
        switch (bow) {
            case EMPTY -> {
                bow = Bow.LOADING;
                loadedAt = now + LOAD_TICKS;
                mob.setChargingAttack(true);
                Stage.sound(mob.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 0.5f, 1);
            }
            case LOADING -> {
                if (now >= loadedAt) {
                    bow = Bow.READY;
                    mob.setChargingAttack(false);
                    load(true);
                }
            }
            case READY -> {
                if (now >= loadedAt + AIM_TICKS && sees) {
                    ((RangedEntity) mob).rangedAttack(target, 1);
                    load(false);
                    bow = Bow.EMPTY;
                    side = -side;
                    dodgeUntil = now + DODGE_TICKS;
                }
            }
        }
    }

    private void move(LivingEntity target, boolean sees, int now) {
        Location here = mob.getLocation();
        double distance = target.getLocation().distance(here);
        if (now < dodgeUntil) {
            // Seitlich um das Ziel herum, dabei gleich wieder auf den richtigen Abstand
            Vector around = here.toVector().subtract(target.getLocation().toVector()).setY(0);
            if (around.lengthSquared() > 0.01) {
                around.normalize().multiply((MIN + MAX) / 2).rotateAroundY(Math.toRadians(35 * side));
                Location spot = Stage.ground(here, target.getLocation().getX() + around.getX(),
                    target.getLocation().getZ() + around.getZ(), 6);
                if (spot != null) {
                    mob.getPathfinder().moveTo(spot, 1.1);
                    return;
                }
            }
        }
        switch (sees ? Tactics.keep(distance, MIN, MAX) : Tactics.Move.APPROACH) {
            case APPROACH -> mob.getPathfinder().moveTo(target, 1);
            case HOLD -> mob.getPathfinder().stopPathfinding();
            case BACK_OFF -> {
                Location away = CookieThiefGoal.away(here, target.getLocation(), 8);
                if (away != null) {
                    mob.getPathfinder().moveTo(away, 1.2);
                }
            }
        }
    }

    /** Gespannt ist die Armbrust, sobald ein Bolzen darin liegt. */
    private void load(boolean loaded) {
        ItemStack crossbow = mob.getEquipment().getItemInMainHand();
        if (crossbow.getType() != Material.CROSSBOW) {
            return;
        }
        crossbow.editMeta(CrossbowMeta.class, meta -> meta.setChargedProjectiles(
            loaded ? List.of(new ItemStack(Material.ARROW)) : null));
        mob.getEquipment().setItemInMainHand(crossbow, true);
    }
}
