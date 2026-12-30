package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Schneekanone wie auf der Skipiste. Schwenkt hin und her und legt nach und nach eine Schneedecke.
 * Die Decke sehen nur die Clients, in der Welt ändert sich nichts. Am Ende verschwindet sie wieder.
 */
final class SnowCannon extends Effect {

    private static final int DURATION = 700;
    private static final double SWING = 35;
    private static final double TILT = 22;
    private static final double MUZZLE_HEIGHT = 2.2;
    private static final double MAX_RANGE = 24;
    private static final double VIEW_DISTANCE = 96;

    private final Location pivot;
    private final Set<Block> covered = new HashSet<>();
    private final BlockDisplay[] barrel = new BlockDisplay[5];

    SnowCannon(Stage stage) {
        super(stage);
        pivot = stage.at(0, MUZZLE_HEIGHT, 3);
    }

    private void build() {
        Location base = stage.at(0, 0, 3);
        box(base, Material.POLISHED_DEEPSLATE, 0, 0.12, 0, 1.6, 0.24, 1.6, 0);
        box(base, Material.IRON_BLOCK, 0, 0.9, 0, 0.35, 1.6, 0.35, 0);
        box(base, Material.IRON_BLOCK, 0, 1.6, 0, 1.5, 0.2, 0.3, 0);
        // Das Rohr dreht sich als Ganzes, weil alle Teile am selben Punkt hängen
        barrel[0] = box(pivot, Material.YELLOW_CONCRETE, 0, 0, 0, 1.2, 1.2, 1.5, 3);
        barrel[1] = box(pivot, Material.BLACK_CONCRETE, 0, 0, 0.85, 1.35, 1.35, 0.3, 3);
        barrel[2] = box(pivot, Material.SNOW_BLOCK, 0, 0, 0.98, 1, 1, 0.1, 3);
        barrel[3] = box(pivot, Material.BLACK_CONCRETE, 0, 0, -0.8, 1.3, 1.3, 0.2, 3);
        barrel[4] = box(pivot, Material.SEA_LANTERN, 0, 0.7, 0.3, 0.25, 0.25, 0.25, 3);
        sound(pivot, Sound.BLOCK_PISTON_EXTEND, 1.5, 0.6);
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            build();
        }
        double swing = Math.sin(tick * 0.025) * SWING;
        Location aim = pivot.clone();
        aim.setYaw((float) (stage.yaw() + swing));
        aim.setPitch((float) -TILT);
        if (tick % 2 == 0) {
            for (BlockDisplay part : barrel) {
                part.teleport(aim);
            }
        }
        if (tick < 30) {
            if (tick % 6 == 0) {
                sound(pivot, Sound.BLOCK_DISPENSER_DISPENSE, 1, 0.6 + tick * 0.03); // läuft an
            }
            return true;
        }
        spray(aim);
        if (tick % 8 == 0) {
            sound(pivot, Sound.ENTITY_BREEZE_IDLE_AIR, 0.8, 0.7);
        }
        if (tick > 50) {
            cover(aim.getYaw());
        }
        return tick < DURATION;
    }

    private void spray(Location aim) {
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

    private void cover(float yaw) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 4; i++) {
            double angle = Math.toRadians(yaw + random.nextGaussian() * 9);
            double distance = random.nextDouble(4, MAX_RANGE);
            Block block = surface(pivot.getX() - Math.sin(angle) * distance, pivot.getZ() + Math.cos(angle) * distance);
            if (block != null && covered.add(block)) {
                for (Player player : block.getLocation().getNearbyPlayers(VIEW_DISTANCE)) {
                    player.sendBlockChange(block.getLocation(), Material.SNOW.createBlockData());
                }
            }
        }
    }

    /** Oberster freier Block, auf dem Schnee liegen könnte. */
    private Block surface(double x, double z) {
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        if (!stage.world().isChunkLoaded(blockX >> 4, blockZ >> 4)) {
            return null;
        }
        int top = (int) Math.floor(stage.y()) + 5;
        for (int y = top; y > top - 14; y--) {
            Block block = stage.world().getBlockAt(blockX, y, blockZ);
            if (!block.isEmpty()) {
                Block above = stage.world().getBlockAt(blockX, y + 1, blockZ);
                return y < top && block.getType().isOccluding() ? above : null;
            }
        }
        return null;
    }

    @Override
    void end() {
        super.end();
        for (Block block : covered) {
            if (stage.world().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
                stage.world().getPlayers().forEach(player ->
                    player.sendBlockChange(block.getLocation(), block.getBlockData()));
            }
        }
        covered.clear();
        puff(Particle.CLOUD, pivot, 30, 0.6, 0.05);
    }
}
