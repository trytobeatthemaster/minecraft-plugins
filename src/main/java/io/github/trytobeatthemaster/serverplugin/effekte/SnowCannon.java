package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Schneekanone wie auf der Skipiste. Schwenkt hin und her und legt nach und nach eine Schneedecke.
 * Die Decke sehen nur die Clients, in der Welt ändert sich nichts. Am Ende verschwindet sie wieder.
 */
final class SnowCannon extends Cannon {

    private static final int DURATION = 700;
    private static final double SWING = 35;
    private static final double MAX_RANGE = 24;
    private static final double VIEW_DISTANCE = 96;

    private final Set<Block> covered = new HashSet<>();

    SnowCannon(Stage stage) {
        super(stage, 3);
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            build();
            sound(pivot, Sound.BLOCK_PISTON_EXTEND, 1.5, 0.6);
        }
        Location aim = aim(Math.sin(tick * 0.025) * SWING, tick % 2 == 0);
        if (tick < 30) {
            startUp(tick);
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
