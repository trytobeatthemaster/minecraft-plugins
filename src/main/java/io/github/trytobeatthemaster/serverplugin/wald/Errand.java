package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import io.github.trytobeatthemaster.serverplugin.wald.ForestFloor.State;
import io.github.trytobeatthemaster.serverplugin.wald.ForestFloor.Verdict;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Chest;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Ein Gang eines Dorfbewohners im Wald. Gehen und Stehen übernimmt der {@link Director}, hier steht nur, was wann dran ist. */
abstract class Errand {

    /** So oft wird {@link #step()} aufgerufen. */
    static final int INTERVAL = 10;
    private static final double SPEED = 0.55;
    /** Kommt er so lange nicht näher, geht es dort nicht weiter. */
    private static final int STUCK_TICKS = 300;
    /** So nah genügt, wenn er nicht weiterkommt, etwa an einer Böschung. */
    private static final double REACHABLE = 4.5;

    enum Result { GOING, DONE, FAILED }

    private enum Way { WALKING, THERE, STUCK }

    final Villager villager;
    private final Director director;
    private Location goal;
    private double near;
    private Location look;
    private boolean assigned;
    private double best;
    private int idle;

    Errand(Director director, Villager villager) {
        this.director = director;
        this.villager = villager;
    }

    /** Alle {@link #INTERVAL} Ticks. */
    abstract Result step();

    void send(Location to, double distance, Location facing) {
        goal = to;
        near = distance;
        look = facing;
        assigned = false;
        best = Double.MAX_VALUE;
        idle = 0;
    }

    private Way walk() {
        if (!assigned || director.claimed(this, villager)) {
            assigned = director.assign(this, villager, new Director.Duty(() -> goal, near, SPEED, () -> look));
            if (!assigned) {
                // Ein Schneeball, ein Fest oder ein Gespräch geht vor, danach macht er weiter
                return Way.WALKING;
            }
        }
        double distance = Director.flatDistance(goal, villager.getLocation());
        if (distance <= near + 0.3) {
            return Way.THERE;
        }
        if (distance < best - 0.7) {
            best = distance;
            idle = 0;
        } else if ((idle += INTERVAL) >= STUCK_TICKS) {
            return distance <= REACHABLE ? Way.THERE : Way.STUCK;
        }
        return Way.WALKING;
    }

    void end() {
        director.release(this, villager);
        hold(null);
    }

    void hold(Material item) {
        if (villager.isValid()) {
            villager.getEquipment().setItemInMainHand(item == null ? null : new ItemStack(item), true);
            villager.getEquipment().setItemInMainHandDropChance(0);
        }
    }

    static void sound(Location at, Sound sound, float volume, float pitch) {
        at.getWorld().playSound(at, sound, SoundCategory.NEUTRAL, volume, pitch);
    }

    /** Geht zu einem Ort und fertig. */
    static final class Go extends Errand {

        Go(Director director, Villager villager, Location to, double near, Location facing) {
            super(director, villager);
            send(to, near, facing);
        }

        @Override
        Result step() {
            return switch (super.walk()) {
                case WALKING -> Result.GOING;
                case THERE -> Result.DONE;
                case STUCK -> Result.FAILED;
            };
        }
    }

    /** Räumt einen Stumpf und setzt dort nach. */
    static final class Plant extends Errand {

        private static final int CARE_STEPS = 5;

        private enum Phase { CHEST, WAY, CLEAR, PLANT, CARE }

        /** Ändert sich, wenn dort noch jemand schlägt, während er unterwegs ist. */
        Stump stump;
        /** Was er an der Stelle vorgefunden hat. */
        Verdict verdict;
        /** Hat Setzlinge aus der Kiste genommen. */
        boolean fromChest;
        private final ForestFloor floor;
        private final Chest chest;
        private final boolean watering = ThreadLocalRandom.current().nextBoolean();
        private Phase phase;
        private int count;
        private int taken;
        private boolean planted;

        /** @param chest Kiste an der Försterstelle, aus der er sich dieses Mal bedient, oder null */
        Plant(Director director, Villager villager, ForestFloor floor, Stump stump, Verdict verdict, Chest chest) {
            super(director, villager);
            this.floor = floor;
            this.stump = stump;
            this.verdict = verdict;
            this.chest = chest;
            if (chest != null) {
                phase = Phase.CHEST;
                Location at = chest.getLocation().add(0.5, 0, 0.5);
                send(at, 2, at);
            } else {
                setOut();
            }
        }

        private void setOut() {
            phase = Phase.WAY;
            hold(sapling());
            Location hole = hole();
            Location stand = floor.standing(verdict, villager.getLocation());
            send(stand == null ? hole : stand, stand == null ? 2.5 : 0.8, hole);
        }

        private Material sapling() {
            return Material.matchMaterial(stump.wood().sapling());
        }

        private Location hole() {
            Pos cell = verdict.cells().getFirst();
            double middle = verdict.cells().size() == 4 ? 1 : 0.5;
            return new Location(villager.getWorld(), cell.x() + middle, cell.y() + 0.2, cell.z() + middle);
        }

        @Override
        Result step() {
            if (phase == Phase.CHEST || phase == Phase.WAY) {
                Way way = super.walk();
                if (way == Way.WALKING) {
                    return Result.GOING;
                }
                if (phase == Phase.CHEST) {
                    if (way == Way.THERE && count++ == 0) {
                        take();
                        return Result.GOING;
                    }
                    if (chest.getBlock().getState(false) instanceof Chest open) {
                        open.close();
                    }
                    count = 0;
                    setOut();
                    return Result.GOING;
                }
                if (way == Way.STUCK) {
                    return Result.FAILED;
                }
                // In der Zwischenzeit kann jemand gebaut haben
                verdict = floor.judge(stump);
                if (verdict.state() != State.READY) {
                    return Result.FAILED;
                }
                phase = verdict.remove().isEmpty() ? Phase.PLANT : Phase.CLEAR;
                hold(phase == Phase.CLEAR ? Material.IRON_AXE : sapling());
                return Result.GOING;
            }
            return switch (phase) {
                case CLEAR -> clear();
                case PLANT -> plant();
                default -> care();
            };
        }

        /** Aus der Kiste geht nichts verloren, wenn aus dem Pflanzen nichts wird. */
        @Override
        void end() {
            super.end();
            if (!planted && taken > 0 && chest.getWorld().isChunkLoaded(chest.getX() >> 4, chest.getZ() >> 4)
                && chest.getBlock().getState(false) instanceof Chest open) {
                open.getInventory().addItem(new ItemStack(sapling(), taken));
                taken = 0;
            }
        }

        private void take() {
            if (!(chest.getBlock().getState(false) instanceof Chest open)) {
                return;
            }
            Inventory inventory = open.getInventory();
            int wanted = stump.square() ? 4 : 1;
            int missing = inventory.removeItem(new ItemStack(sapling(), wanted)).values().stream().mapToInt(ItemStack::getAmount).sum();
            taken = wanted - missing;
            fromChest = taken > 0;
            open.open();
            hold(sapling());
        }

        private Result clear() {
            World world = villager.getWorld();
            List<Pos> remove = verdict.remove();
            // Ein dicker Stumpf dauert, aber nicht ewig
            int most = Math.max(1, remove.size() / 12);
            for (int i = 0; i < most && count < remove.size(); i++) {
                Pos pos = remove.get(remove.size() - 1 - count++);
                BlockData wood = world.getBlockData(pos.x(), pos.y(), pos.z());
                Location at = new Location(world, pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5);
                floor.clear(pos);
                world.spawnParticle(Particle.BLOCK, at, 12, 0.25, 0.25, 0.25, 0, wood);
                if (i == 0) {
                    sound(at, Sound.BLOCK_WOOD_BREAK, 0.6f, 0.9f);
                }
            }
            if (count == remove.size()) {
                count = 0;
                phase = Phase.PLANT;
                hold(sapling());
            }
            return Result.GOING;
        }

        private Result plant() {
            if (count++ < 1) {
                return Result.GOING;
            }
            // Beim Räumen kann noch jemand etwas hingestellt haben
            verdict = floor.judge(stump);
            if (verdict.state() != State.READY) {
                return Result.FAILED;
            }
            floor.plant(stump, verdict);
            planted = true;
            Location hole = hole();
            sound(hole, Sound.BLOCK_ROOTED_DIRT_PLACE, 0.5f, 0.8f);
            sound(hole, Sound.BLOCK_GRASS_PLACE, 0.6f, 1);
            hold(watering ? Material.WATER_BUCKET : Material.IRON_SHOVEL);
            count = 0;
            phase = Phase.CARE;
            return Result.GOING;
        }

        private Result care() {
            Location hole = hole();
            World world = villager.getWorld();
            if (watering) {
                world.spawnParticle(Particle.SPLASH, hole.clone().add(0, 0.5, 0), 14, 0.25, 0.1, 0.25, 0);
                if (count == 0) {
                    sound(hole, Sound.ITEM_BOTTLE_EMPTY, 0.5f, 0.8f);
                }
            } else if (count % 2 == 0) {
                world.spawnParticle(Particle.BLOCK, hole, 6, 0.25, 0.05, 0.25, 0, Material.DIRT.createBlockData());
                sound(hole, Sound.BLOCK_ROOTED_DIRT_HIT, 0.5f, 0.7f);
            }
            return ++count < CARE_STEPS ? Result.GOING : Result.DONE;
        }
    }
}
