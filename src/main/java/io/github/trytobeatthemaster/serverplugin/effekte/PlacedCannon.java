package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Vehicle;
import org.bukkit.util.BoundingBox;

/**
 * Aufgestellte Schneekanone. Anders als die Shows legt sie echten Schnee. Gespeichert ist nur ihr Körper, eine
 * unsichtbare Interaction in der Welt, das Sichtbare entsteht jedes Mal neu.
 */
final class PlacedCannon extends Cannon {

    private static final double SWING = 35;
    private static final int WARM_UP = 30;
    /** So lange fliegt der erste Schnee, bevor etwas liegen bleibt. */
    private static final int FIRST_SNOW = 50;
    private static final double MIN_RANGE = 4;
    private static final double MAX_RANGE = 22;
    /** Der meiste Schnee landet in dieser Entfernung, dort wachsen die Haufen. */
    private static final double HEAP_RANGE = 12;
    private static final double HEAP_SPREAD = 3.5;
    /** Ohne Zuschauer in dieser Nähe ruht sie. */
    private static final double AUDIENCE = 96;
    private static final int LOOK_AROUND = 20;

    final Interaction body;
    private final SnowBed bed;
    private boolean on;
    private boolean watched;
    private int running;
    private Set<SnowPile.Spot> occupied = Set.of();

    PlacedCannon(Interaction body, float yaw, boolean on, SnowBed.Limit limit) {
        super(new Stage(body.getWorld(), body.getX(), body.getY(), body.getZ(), yaw), 0);
        this.body = body;
        this.on = on;
        bed = new SnowBed(body.getWorld(), (int) Math.floor(body.getY()),
            (x, z) -> occupied.contains(new SnowPile.Spot(x, z)) || limit.forbids(x, z));
    }

    boolean isOn() {
        return on;
    }

    void turn(boolean on) {
        if (this.on != on) {
            this.on = on;
            running = 0;
            lamp(on);
            sound(pivot, on ? Sound.BLOCK_PISTON_EXTEND : Sound.BLOCK_PISTON_CONTRACT, 1.2, 0.6);
        }
    }

    /** Der Server verteilt, wie viel Schnee in diesem Tick noch fallen darf. */
    private int allowance;

    /** Liefert, wie viele Schichten gefallen sind. */
    int advance(int allowance) {
        this.allowance = allowance;
        advance();
        return allowance - this.allowance;
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            build();
            lamp(on);
            aim(0, true);
        }
        if (tick % LOOK_AROUND == 0) {
            watched = on && !pivot.getNearbyPlayers(AUDIENCE).isEmpty();
            occupied = watched ? occupied() : Set.of();
        }
        if (!on || !watched) {
            return true;
        }
        int time = running++;
        Location aim = aim(Math.sin(time * 0.012) * SWING, time % 2 == 0);
        if (time < WARM_UP) {
            startUp(time);
            return true;
        }
        if (time % 2 == 0) {
            spray(aim);
        }
        if (time % 8 == 0) {
            sound(pivot, Sound.ENTITY_BREEZE_IDLE_AIR, 0.6, 0.7);
        }
        if (time > FIRST_SNOW) {
            for (int i = time % 2; i < 2 && allowance > 0; i++) {
                allowance--;
                snow(aim.getYaw());
            }
        }
        return true;
    }

    private void snow(float yaw) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = Math.toRadians(yaw + random.nextGaussian() * 8);
        double distance = HEAP_RANGE + random.nextGaussian() * HEAP_SPREAD;
        if (distance >= MIN_RANGE && distance <= MAX_RANGE) {
            bed.drop((int) Math.floor(pivot.getX() - Math.sin(angle) * distance), (int) Math.floor(pivot.getZ() + Math.cos(angle) * distance));
        }
    }

    /** Spalten, in denen jemand steht. Niemand soll eingeschneit werden, auch keine andere Kanone. */
    private Set<SnowPile.Spot> occupied() {
        Set<SnowPile.Spot> spots = new HashSet<>();
        double reach = MAX_RANGE + 2;
        for (Entity entity : body.getWorld().getNearbyEntities(body.getLocation(), reach, reach, reach,
            entity -> entity instanceof LivingEntity || entity instanceof Interaction || entity instanceof Vehicle)) {
            BoundingBox box = entity.getBoundingBox();
            for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    spots.add(new SnowPile.Spot(x, z));
                }
            }
        }
        return spots;
    }
}
