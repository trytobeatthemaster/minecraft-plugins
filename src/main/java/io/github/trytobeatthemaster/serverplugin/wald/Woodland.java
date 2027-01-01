package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Zugang der Siedlungen zum Wald. Nur im Haupt-Thread. */
public final class Woodland {

    private static final int LIMIT = 90;
    private final World world;
    private final ForestFloor floor;
    private final Foresters foresters;

    Woodland(World world, ForestFloor floor, Foresters foresters) {
        this.world = world;
        this.floor = floor;
        this.foresters = foresters;
    }

    /** Ein Stamm oder Ast aus der Höhenkarte. Ein angeschnittener Baum am Chunkrand bleibt stehen. */
    public Tree tree(Block log) {
        if (log.getWorld() != world || !Tag.LOGS.isTagged(log.getType())) {
            return null;
        }
        Wood wood = Wood.ofLog(log.getType().getKey().getKey());
        Pos hit = new Pos(log.getX(), log.getY(), log.getZ());
        PlacedLogs.Memory placed = floor.memory();
        if (wood == null || placed.contains(hit)) {
            return null;
        }
        TreeScan.Tree found = TreeScan.of(ForestFloor.look(world, wood, placed), hit, LIMIT + 1);
        if (found.wood().size() > LIMIT || found.feet().size() != 1) {
            return null;
        }
        TreeScan.Foot foot = found.feet().getFirst();
        Stump stump = stump(foot.at(), wood, foot.square() || wood.needsFour());
        if (!floor.isLoaded(stump) || found.wood().stream().anyMatch(pos ->
            Math.abs(pos.x() - foot.at().x()) > 8 || Math.abs(pos.z() - foot.at().z()) > 8
                || pos.y() <= foot.at().y() && !foot.wood().contains(pos))) {
            return null;
        }
        return new Tree(stump, found.wood());
    }

    private Stump stump(Pos foot, Wood wood, boolean square) {
        return new Stump(foot, wood, square, List.of(), world.getGameTime(), 0, 0);
    }

    public boolean soil(Block block) {
        return ForestFloor.isSoil(block.getType());
    }

    public boolean plant(Block place, Wood wood, BiPredicate<Integer, Integer> free) {
        return plant(stump(new Pos(place.getX(), place.getY(), place.getZ()), wood, false), free, true);
    }

    private boolean plant(Stump stump, BiPredicate<Integer, Integer> free, boolean exact) {
        ForestFloor.Verdict verdict = floor.judge(stump);
        if (verdict.state() != ForestFloor.State.READY || exact && !verdict.cells().getFirst().equals(stump.at())
            || verdict.cells().stream().anyMatch(cell -> !free.test(cell.x(), cell.z()))) {
            return false;
        }
        floor.plant(stump, verdict);
        return true;
    }

    /** Die Krone wird während der Arbeit spaltenweise geprüft. Schmuck kann auch am äußersten Blatt hängen. */
    public final class Tree {
        private final Stump stump;
        private final Set<Pos> logs;
        private final int low;
        private final int high;
        private final int radius;
        private int checked;

        private Tree(Stump stump, Set<Pos> logs) {
            this.stump = stump;
            this.logs = logs;
            low = logs.stream().mapToInt(Pos::y).min().orElseThrow() - 2;
            high = logs.stream().mapToInt(Pos::y).max().orElseThrow() + 6;
            radius = 6 + logs.stream().mapToInt(pos -> Math.max(Math.abs(pos.x() - x()), Math.abs(pos.z() - z()))).max().orElseThrow();
        }

        public int x() {
            return stump.at().x();
        }

        public int z() {
            return stump.at().z();
        }

        public Block foot() {
            return world.getBlockAt(x(), stump.at().y(), z());
        }

        public Location standing(Location from) {
            return floor.isLoaded(stump)
                ? floor.standing(new ForestFloor.Verdict(ForestFloor.State.READY, List.of(stump.at()), List.of()), from) : null;
        }

        public boolean inspected() {
            return checked == (2 * radius + 1) * (2 * radius + 1);
        }

        public boolean check(int columns) {
            if (inspected()) {
                return true;
            }
            int width = 2 * radius + 1;
            PlacedLogs.Memory memory = floor.memory();
            while (columns-- > 0 && checked < width * width) {
                int x = x() + checked % width - radius;
                int z = z() + checked / width - radius;
                if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                    return false;
                }
                int top = Math.min(high, world.getHighestBlockYAt(x, z));
                for (int y = low; y <= top; y++) {
                    if (Area.isTreeOrnament(world, x, y, z) || Surroundings.isBuilt(world, x, y, z)
                        || Tag.LOGS.isTagged(world.getType(x, y, z)) && memory.contains(new Pos(x, y, z))) {
                        return false;
                    }
                }
                checked++;
            }
            return true;
        }

        /** Kurz vor dem Fällen nochmals den ganzen Baum prüfen. Kein Teil eines Baus darf mitkommen. */
        public List<Block> ready(BiPredicate<Integer, Integer> free) {
            if (!inspected() || !floor.isLoaded(stump)) {
                return List.of();
            }
            Tree now = tree(foot());
            if (now == null || !stump.at().equals(now.stump.at()) || stump.wood() != now.stump.wood()
                || !logs.equals(now.logs) || floor.builtNear(stump, logs)
                || logs.stream().anyMatch(pos -> !free.test(pos.x(), pos.z()))) {
                return List.of();
            }
            return logs.stream().sorted(Comparator.comparingInt(Pos::y)).map(pos -> world.getBlockAt(pos.x(), pos.y(), pos.z())).toList();
        }

        public boolean replant(BiPredicate<Integer, Integer> free) {
            if (plant(stump, free, false)) {
                return true;
            }
            if (foresters.isActive()) {
                foresters.felled(x(), stump.at().y(), z(), stump.wood(), stump.square());
            }
            return false;
        }
    }
}
