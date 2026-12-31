package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Hand;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;

/**
 * Wo Bewohner auf einer Baustelle stehen können: überall, wohin man von der Straße aus zu Fuß kommt, aber nie dort, wo noch eine Wand
 * oder ein Dach hinkommt. So wird niemand eingemauert.
 */
final class Footing implements Builder.Footing {

    private static final int MARGIN = 3;
    private static final int FRESH_TICKS = 200;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** Von hier wirft es sich am besten. */
    private static final double BEST_AWAY = 3.5;
    private static final double TOO_CLOSE = 1.5;
    private static final double ELBOW_ROOM = 2.5;

    private final Yard yard;
    private final Tract tract;
    private final Set<Pos> built = new HashSet<>();
    private Map<Pos, Integer> cells = Map.of();
    private int validUntil;

    Footing(Yard yard, Tract tract, Drawing target) {
        this.yard = yard;
        this.tract = tract;
        target.blocks().forEach((pos, state) -> {
            if (pos.y() > target.level(pos.x(), pos.z()) && pos.y() > 0) {
                built.add(Rework.column(pos));
            }
        });
    }

    @Override
    public Pos near(Pos target, Hand hand) {
        refresh();
        List<ResidentHand> others = yard.present();
        Pos best = null;
        double least = Double.MAX_VALUE;
        for (Map.Entry<Pos, Integer> cell : cells.entrySet()) {
            int x = cell.getKey().x();
            int z = cell.getKey().z();
            double away = Math.hypot(x - target.x(), z - target.z());
            double cost = Math.abs(away - BEST_AWAY) + 0.35 * Math.hypot(x - hand.x(), z - hand.z()) + (away < TOO_CLOSE ? 20 : 0);
            for (ResidentHand other : others) {
                if (other != hand && Math.hypot(x - other.aimX(), z - other.aimZ()) < ELBOW_ROOM) {
                    cost += 5;
                }
            }
            if (cost < least) {
                least = cost;
                best = new Pos(x, cell.getValue(), z);
            }
        }
        return best;
    }

    private void refresh() {
        int now = Bukkit.getCurrentTick();
        if (now < validUntil) {
            return;
        }
        validUntil = now + FRESH_TICKS;
        int reach = tract.extent() + MARGIN;
        Map<Pos, Integer> found = new HashMap<>();
        Deque<Pos> open = new ArrayDeque<>();
        Pos gate = new Pos(tract.gateX(), 0, tract.gateZ());
        Integer start = standing(gate.x(), gate.z(), 1, 4);
        if (start != null) {
            found.put(gate, start);
            open.add(gate);
        }
        while (!open.isEmpty()) {
            Pos cell = open.poll();
            for (int[] step : STEPS) {
                Pos next = new Pos(cell.x() + step[0], 0, cell.z() + step[1]);
                if (Math.abs(next.x()) > reach || Math.abs(next.z()) > reach || found.containsKey(next) || built.contains(next)) {
                    continue;
                }
                Integer y = standing(next.x(), next.z(), found.get(cell), 1);
                if (y != null) {
                    found.put(next, y);
                    open.add(next);
                }
            }
        }
        cells = found;
    }

    /** Höhe der Füße, höchstens so weit von near entfernt, oder null. */
    private Integer standing(int x, int z, int near, int most) {
        for (int off = 0; off <= most; off++) {
            for (int y : off == 0 ? new int[] {near} : new int[] {near + off, near - off}) {
                Block below = yard.block(new Pos(x, y - 1, z));
                if (below.isSolid() && !isFence(below.getType()) && isFree(new Pos(x, y, z)) && isFree(new Pos(x, y + 1, z))) {
                    return y;
                }
            }
        }
        return null;
    }

    private static boolean isFence(Material material) {
        String name = material.name();
        return name.endsWith("_FENCE") || name.endsWith("_WALL") || name.endsWith("_FENCE_GATE");
    }

    private boolean isFree(Pos pos) {
        Block block = yard.block(pos);
        return block.isPassable() && !block.isLiquid();
    }
}
