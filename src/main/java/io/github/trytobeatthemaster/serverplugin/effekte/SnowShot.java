package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** Ein Riesenschneeball aus der Schneebazooka. Platzt beim Aufprall, tut aber niemandem weh. */
final class SnowShot extends Effect {

    private static final int MAX_TICKS = 80;
    private static final double SPEED = 1.5;
    private static final double GRAVITY = 0.035;

    private final Player shooter;
    private final Location now;
    private final Vector velocity;
    private BlockDisplay ball;

    SnowShot(Player shooter) {
        super(Stage.of(shooter.getEyeLocation()));
        this.shooter = shooter;
        velocity = shooter.getEyeLocation().getDirection().multiply(SPEED);
        now = shooter.getEyeLocation().add(velocity.clone().multiply(0.8)).subtract(0, 0.25, 0);
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            // Nicht durch die Wand schießen, wenn man direkt davor steht
            Location eye = shooter.getEyeLocation();
            if (hit(eye, now.toVector().subtract(eye.toVector())) != null) {
                burst(eye);
                return false;
            }
            ball = cube(now, Material.SNOW_BLOCK, 0.6, 1);
            puff(Particle.CLOUD, now, 12, 0.15, 0.08);
            sound(now, Sound.ENTITY_BREEZE_SHOOT, 1.2, 1.3);
            sound(now, Sound.ENTITY_SNOWBALL_THROW, 1.5, 0.5);
        }
        RayTraceResult hit = hit(now, velocity);
        if (hit != null) {
            burst(hit.getHitPosition().toLocation(now.getWorld()));
            return false;
        }
        now.add(velocity);
        velocity.setY(velocity.getY() - GRAVITY);
        now.setYaw(tick * 30 % 360 - 180);
        now.setPitch(tick * 17 % 180 - 90);
        ball.teleport(now);
        puff(Particle.SNOWFLAKE, now, 6, 0.2, 0.02);
        puff(Particle.ITEM_SNOWBALL, now, 2, 0.2, 0);
        if (tick >= MAX_TICKS) {
            burst(now);
            return false;
        }
        return true;
    }

    private RayTraceResult hit(Location from, Vector step) {
        return from.getWorld().rayTrace(from, step, step.length(), FluidCollisionMode.ALWAYS, true, 0.4,
            entity -> entity instanceof LivingEntity && !entity.equals(shooter)
                && !(entity instanceof Player player && !shooter.canSee(player)));
    }

    /** Schneebälle, Glitzer und eine kleine Schneeflocke, die nach oben auseinanderfliegt. */
    private void burst(Location at) {
        puff(Particle.ITEM_SNOWBALL, at, 50, 0.6, 0);
        puff(Particle.SNOWFLAKE, at, 90, 0.3, 0.25);
        puff(Particle.CLOUD, at, 20, 0.3, 0.12);
        for (Shapes.Point point : Shapes.FLAKE) {
            fling(Particle.FIREWORK, at.clone().add(0, 0.5, 0), stage.direction(point.x(), point.y(), 0).multiply(0.3));
        }
        sound(at, Sound.BLOCK_SNOW_BREAK, 2, 0.6);
        sound(at, Sound.BLOCK_GLASS_BREAK, 0.6, 1.5 + ThreadLocalRandom.current().nextDouble(0.4));
    }
}
