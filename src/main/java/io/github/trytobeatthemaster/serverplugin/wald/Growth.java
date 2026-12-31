package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Block;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Part;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.BoundingBox;

/** Ein Baum, der gerade wächst: in wenigen Schüben vom Fuß bis in die Zweige. */
final class Growth {

    private static final int SPURT = 6;
    private static final int SHORTEST = 40;
    private static final int LONGEST = 80;
    private static final int BLOCKS_PER_TICK = 20;
    /** Bis zu dieser Höhe kann jemand im Weg stehen. */
    private static final int CROWD = 4;
    private static final int STEP_ASIDE = 9;

    /** Steht so in der Datei, damit der Baum nach einem Absturz fertig wird. */
    record Seedling(World world, int x, int y, int z, TreeKind kind, long seed, boolean square) {

        /** Stellen der Setzlinge, aus denen er wächst. */
        Set<Pos> saplings() {
            return square ? Set.of(new Pos(0, 0, 0), new Pos(1, 0, 0), new Pos(0, 0, 1), new Pos(1, 0, 1)) : Set.of(new Pos(0, 0, 0));
        }

        Material type(Pos pos) {
            return world.getType(x + pos.x(), y + pos.y(), z + pos.z());
        }

        /** Stehen noch alle Setzlinge? */
        boolean isPlanted() {
            return saplings().stream().allMatch(pos -> type(pos).getKey().getKey().equals(kind.wood().sapling()));
        }
    }

    final Seedling seedling;
    private final List<Block> blocks = new ArrayList<>();
    /** Holz, das jemandem im Weg stehen kann. */
    private final Set<Pos> wood;
    /** Alles Holz, in Koordinaten der Welt. */
    private final Set<Pos> timber;
    private final int duration;
    /** Danach kommt kein Holz mehr, das jemandem im Weg stehen kann. */
    private final int crowded;
    private int age;
    private int done;

    /** plan: schon in die Umgebung eingepasst. */
    Growth(Seedling seedling, TreePlan plan) {
        this.seedling = seedling;
        for (Block block : plan.blocks()) {
            if (block.y() == 0 && block.part().isWood()) {
                addFoot(block);
            }
            blocks.add(block);
        }
        wood = blocks.stream().filter(block -> block.part().isWood() && block.y() <= CROWD).map(Block::pos).collect(Collectors.toSet());
        timber = blocks.stream().filter(block -> block.part().isWood())
            .map(block -> block.pos().plus(seedling.x(), seedling.y(), seedling.z())).collect(Collectors.toSet());
        crowded = lastIndex(blocks, wood);
        duration = Math.clamp(blocks.size() / BLOCKS_PER_TICK, SHORTEST, LONGEST);
    }

    private static int lastIndex(List<Block> blocks, Set<Pos> wood) {
        int last = blocks.size() - 1;
        while (last >= 0 && !wood.contains(blocks.get(last).pos())) {
            last--;
        }
        return last;
    }

    private void addFoot(Block block) {
        for (int down = 1; down <= Surroundings.DROP; down++) {
            Block foot = new Block(block.x(), -down, block.z(), Part.ROOT, Planting.foot(block));
            if (!isFree(foot)) {
                return;
            }
            blocks.add(foot);
        }
    }

    /** Wächst ein anderer Baum gerade durch dieselbe Stelle? */
    boolean crosses(Growth other) {
        return seedling.world().equals(other.seedling.world()) && !Collections.disjoint(timber, other.timber);
    }

    /** Räumt die Setzlinge. Ab jetzt gibt es sie nicht mehr, dafür den Baum. */
    void begin() {
        for (Pos pos : seedling.saplings()) {
            if (seedling.type(pos).getKey().getKey().equals(seedling.kind().wood().sapling())) {
                Planting.set(seedling.world(), seedling.x() + pos.x(), seedling.y() + pos.y(), seedling.z() + pos.z(), Planting.data("air"));
            }
        }
        makeRoom();
    }

    /** Setzt höchstens so viele Blöcke und meldet, wie viele es waren. */
    int grow(int budget) {
        boolean spurt = age % SPURT == 0 && !isDone();
        if (spurt) {
            sound();
        }
        int due = (int) Math.min(blocks.size(), Math.ceilDiv((long) blocks.size() * (age / SPURT + 1) * SPURT, duration));
        age++;
        if (spurt || done <= crowded) {
            // Auch wer erst jetzt hineingerät
            makeRoom();
        }
        int placed = 0;
        while (done < due && placed < budget) {
            place(blocks.get(done++));
            placed++;
        }
        return placed;
    }

    boolean isDone() {
        return done == blocks.size();
    }

    void finish() {
        while (!isDone()) {
            place(blocks.get(done++));
        }
    }

    /** In den paar Sekunden kann jemand dort etwas hingestellt haben, das bleibt stehen. */
    private void place(Block block) {
        if (isFree(block)) {
            Planting.set(seedling.world(), seedling.x() + block.x(), seedling.y() + block.y(), seedling.z() + block.z(), Planting.data(block.block()));
        }
    }

    private boolean isFree(Block block) {
        World world = seedling.world();
        int x = seedling.x() + block.x();
        int y = seedling.y() + block.y();
        int z = seedling.z() + block.z();
        if (block.part().isWood()) {
            return Surroundings.isSoft(world, x, y, z) || seedling.kind().wood() == Wood.MANGROVE && world.getType(x, y, z) == Material.WATER;
        }
        // Laub der Nachbarn und eigenes, das schon steht, bleibt
        return Surroundings.isSoft(world, x, y, z) && !Tag.LEAVES.isTagged(world.getType(x, y, z));
    }

    private void sound() {
        double share = (double) done / blocks.size();
        Location at = new Location(seedling.world(), seedling.x() + 0.5, seedling.y() + 2 + 6 * share, seedling.z() + 0.5);
        seedling.world().playSound(at, share < 0.3 ? Sound.BLOCK_ROOTED_DIRT_PLACE : Sound.BLOCK_AZALEA_LEAVES_PLACE, SoundCategory.BLOCKS,
            0.6f, 0.7f + (float) share * 0.3f);
    }

    /** Wer dort steht, wo gleich Holz ist, tritt einen Schritt beiseite. */
    private void makeRoom() {
        if (wood.isEmpty()) {
            return;
        }
        BoundingBox foot = new BoundingBox();
        boolean first = true;
        for (Pos pos : wood) {
            BoundingBox cube = BoundingBox.of(new Location(null, seedling.x() + pos.x() + 0.5, seedling.y() + pos.y() + 0.5,
                seedling.z() + pos.z() + 0.5), 0.5, 0.5, 0.5);
            foot = first ? cube : foot.union(cube);
            first = false;
        }
        Collection<LivingEntity> standing = seedling.world().getNearbyLivingEntities(foot.getCenter().toLocation(seedling.world()),
            foot.getWidthX() / 2 + 1, foot.getHeight() / 2 + 1, foot.getWidthZ() / 2 + 1,
            entity -> !(entity instanceof ArmorStand) && !entity.isInsideVehicle() && isInWood(entity.getBoundingBox()));
        standing.forEach(this::stepAside);
    }

    private boolean isInWood(BoundingBox body) {
        return wood.stream().anyMatch(pos -> body.overlaps(BoundingBox.of(new Location(null, seedling.x() + pos.x() + 0.5,
            seedling.y() + pos.y() + 0.5, seedling.z() + pos.z() + 0.5), 0.5, 0.5, 0.5)));
    }

    private void stepAside(LivingEntity entity) {
        Location from = entity.getLocation();
        Location best = null;
        for (int dx = -STEP_ASIDE; dx <= STEP_ASIDE; dx++) {
            for (int dz = -STEP_ASIDE; dz <= STEP_ASIDE; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    Location to = new Location(from.getWorld(), from.getBlockX() + dx + 0.5, from.getBlockY() + dy, from.getBlockZ() + dz + 0.5,
                        from.getYaw(), from.getPitch());
                    if ((best == null || to.distanceSquared(from) < best.distanceSquared(from)) && canStand(entity, to)) {
                        best = to;
                    }
                }
            }
        }
        if (best != null) {
            entity.teleport(best, PlayerTeleportEvent.TeleportCause.PLUGIN);
        }
    }

    private boolean canStand(LivingEntity entity, Location to) {
        BoundingBox body = entity.getBoundingBox().shift(to.clone().subtract(entity.getLocation()));
        return to.clone().subtract(0, 1, 0).getBlock().getType().isSolid() && !isInWood(body)
            && !to.getWorld().hasCollisionsIn(body.expand(-0.01)) && !to.getBlock().isLiquid();
    }
}
