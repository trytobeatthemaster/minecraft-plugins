package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Vector;

/** Aussehen und Sprühnebel einer Schneekanone, für die Show und für aufgestellte. */
abstract class Cannon extends Effect {

    private static final double TILT = 22;
    private static final double MUZZLE_HEIGHT = 2.2;

    protected final Location pivot;
    private final Location base;
    private final BlockDisplay[] barrel = new BlockDisplay[5];

    Cannon(Stage stage, double forward) {
        super(stage);
        base = stage.at(0, 0, forward);
        pivot = stage.at(0, MUZZLE_HEIGHT, forward);
    }

    protected final void build() {
        box(base, Material.POLISHED_DEEPSLATE, 0, 0.12, 0, 1.6, 0.24, 1.6, 0);
        box(base, Material.IRON_BLOCK, 0, 0.9, 0, 0.35, 1.6, 0.35, 0);
        box(base, Material.IRON_BLOCK, 0, 1.6, 0, 1.5, 0.2, 0.3, 0);
        // Das Rohr dreht sich als Ganzes, weil alle Teile am selben Punkt hängen
        barrel[0] = box(pivot, Material.YELLOW_CONCRETE, 0, 0, 0, 1.2, 1.2, 1.5, 3);
        barrel[1] = box(pivot, Material.BLACK_CONCRETE, 0, 0, 0.85, 1.35, 1.35, 0.3, 3);
        barrel[2] = box(pivot, Material.SNOW_BLOCK, 0, 0, 0.98, 1, 1, 0.1, 3);
        barrel[3] = box(pivot, Material.BLACK_CONCRETE, 0, 0, -0.8, 1.3, 1.3, 0.2, 3);
        barrel[4] = box(pivot, Material.SEA_LANTERN, 0, 0.7, 0.3, 0.25, 0.25, 0.25, 3);
    }

    protected final void lamp(boolean on) {
        barrel[4].setBlock((on ? Material.SEA_LANTERN : Material.GRAY_CONCRETE).createBlockData());
    }

    /** Dreht das Rohr um swing Grad zur Seite. */
    protected final Location aim(double swing, boolean move) {
        Location aim = pivot.clone();
        aim.setYaw((float) (stage.yaw() + swing));
        aim.setPitch((float) -TILT);
        if (move) {
            for (BlockDisplay part : barrel) {
                part.teleport(aim);
            }
        }
        return aim;
    }

    protected final void startUp(int tick) {
        if (tick % 6 == 0) {
            sound(pivot, Sound.BLOCK_DISPENSER_DISPENSE, 1, 0.6 + tick * 0.03);
        }
    }

    protected final void spray(Location aim) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector direction = aim.getDirection();
        Location muzzle = pivot.clone().add(direction.clone().multiply(1.2));
        for (int i = 0; i < 16; i++) {
            Vector jitter = new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).multiply(0.09);
            fling(Particle.SNOWFLAKE, muzzle, direction.clone().add(jitter).multiply(random.nextDouble(0.7, 1.5)));
        }
        for (int i = 0; i < 3; i++) {
            Vector jitter = new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).multiply(0.06);
            fling(Particle.CLOUD, muzzle, direction.clone().add(jitter).multiply(0.7));
        }
        // Weiter draußen sinkt der Schnee als breiter Schleier zu Boden
        Location veil = pivot.clone().add(direction.multiply(random.nextDouble(8, 20)));
        puff(Particle.SNOWFLAKE, veil, 6, 2, 0.02);
    }
}
