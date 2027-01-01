package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;

/**
 * Der Weg an den Tisch, von wo auch immer. Die Wegsuche von Minecraft gibt sich damit zufrieden, genau über oder unter einem Zimmer
 * zu stehen, wenn die Treppe auf der anderen Seite des Hauses liegt. Deshalb wird hier einmal vom Platz aus rückwärts gesucht, durchs
 * ganze Haus und bis weit ins Freie. Danach steht für jede gefundene Stelle fest, wohin der nächste Schritt geht.
 */
final class WayIn {

    /** Mehr Stellen sieht er sich nicht an, das reicht draußen gut 40 Blöcke weit */
    private static final int MOST = 6000;
    /** Jeder wievielte Schritt ein Zwischenziel wird */
    private static final int LEG = 5;
    /** Lieber so viele Schritte um den Tisch herum als darüber */
    private static final int JUMP = 8;
    /** So weit neben einer gefundenen Stelle steht man noch auf ihr, zum Beispiel auf der Kante eines Möbels */
    private static final int BESIDE = 1;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Was man über eine Stelle wissen muss, an der die Füße stehen könnten. */
    interface Ground {

        boolean stands(Pos feet);

        /** Ist das eine Stufe? Sonst geht es nur mit einem Sprung hinauf, wie auf einen Tisch. */
        boolean isStep(Pos feet);

        /** Steht dort eine Tür? Als Ziel taugt sie nicht, die Wegsuche von Minecraft weicht dann ins Stockwerk darüber aus. */
        boolean isDoor(Pos feet);

        /** Passt dort ein Kopf hin? Wer eine Stufe hinauf will, braucht oben mehr Platz. */
        boolean free(Pos pos);
    }

    private record Step(Pos feet, Pos closer, int cost) {
    }

    private final Ground ground;
    private final World world;
    /** Von jeder Stelle einen Schritt näher an den Platz, am Platz selbst er selbst */
    private final Map<Pos, Pos> closer = new HashMap<>();
    private final PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingInt(Step::cost));

    WayIn(Pos seat, Ground ground, World world) {
        this.ground = ground;
        this.world = world;
        open.add(new Step(seat, seat, 0));
    }

    static WayIn to(Location seat) {
        return new WayIn(feet(seat), new Built(seat.getWorld()), seat.getWorld());
    }

    /** Wer auf einer halben Stufe steht, zählt zum Block darüber. */
    private static Pos feet(Location spot) {
        return new Pos(spot.getBlockX(), spot.clone().add(0, 0.6, 0).getBlockY(), spot.getBlockZ());
    }

    // ------------------------------------------------------------------- Suchen

    /** Sieht sich so viele weitere Stellen an. In jedem Tick ein paar, alle zugleich wären zu viel. */
    void explore(int count) {
        for (int i = 0; i < count && !explored(); i++) {
            Step step = open.poll();
            Pos here = step.feet;
            if (closer.putIfAbsent(here, step.closer) != null) {
                continue;
            }
            for (int[] side : SIDES) {
                for (int up = -1; up <= 1; up++) {
                    Pos next = new Pos(here.x() + side[0], here.y() + up, here.z() + side[1]);
                    Pos lower = up > 0 ? here : next;
                    if (!closer.containsKey(next) && ground.stands(next) && (up == 0 || ground.free(new Pos(lower.x(), lower.y() + 2, lower.z())))) {
                        // Auch eine Stufe zählt etwas mehr, sonst führt der Weg über die Stühle
                        int cost = up == 0 ? 1 : ground.isStep(up > 0 ? next : here) ? 2 : JUMP;
                        open.add(new Step(next, here, step.cost + cost));
                    }
                }
            }
        }
    }

    boolean explored() {
        return open.isEmpty() || closer.size() >= MOST;
    }

    // --------------------------------------------------------------------- Gehen

    /** Steht er auf einer Stelle, von der aus der Weg bekannt ist? */
    boolean knows(Location spot) {
        return near(nearest(feet(spot)), feet(spot));
    }

    /** Zwischenziele von dort bis kurz vor den Platz. Wer zu weit weg ist, geht erst zur nächsten bekannten Stelle. */
    List<Location> from(Location spot) {
        return legs(feet(spot)).stream().map(feet -> new Location(world, feet.x() + 0.5, feet.y(), feet.z() + 0.5)).toList();
    }

    List<Pos> legs(Pos feet) {
        List<Pos> legs = new ArrayList<>();
        Pos step = nearest(feet);
        int steps = near(step, feet) ? 0 : LEG;
        while (!isSeat(step)) {
            if (steps >= LEG && !ground.isDoor(step)) {
                legs.add(step);
                steps = 0;
            }
            step = closer.get(step);
            steps++;
        }
        return legs;
    }

    private boolean isSeat(Pos step) {
        return closer.get(step).equals(step);
    }

    private static boolean near(Pos one, Pos other) {
        return Math.abs(one.x() - other.x()) <= BESIDE && Math.abs(one.y() - other.y()) <= BESIDE && Math.abs(one.z() - other.z()) <= BESIDE;
    }

    private Pos nearest(Pos feet) {
        return closer.containsKey(feet) ? feet : closer.keySet().stream().min(Comparator.comparingInt(pos -> distance(pos, feet))).orElseThrow();
    }

    /** Ein Stockwerk zu hoch oder zu tief zählt viel weiter als ein paar Schritte daneben. */
    private static int distance(Pos one, Pos other) {
        int x = one.x() - other.x();
        int y = 4 * (one.y() - other.y());
        int z = one.z() - other.z();
        return x * x + y * y + z * z;
    }

    private record Built(World world) implements Ground {

        @Override
        public boolean stands(Pos feet) {
            if (!world.isChunkLoaded(feet.x() >> 4, feet.z() >> 4)) {
                return false;
            }
            Block block = world.getBlockAt(feet.x(), feet.y(), feet.z());
            return free(block) && free(block.getRelative(0, 1, 0)) && carries(block.getRelative(0, -1, 0));
        }

        @Override
        public boolean free(Pos pos) {
            return free(world.getBlockAt(pos.x(), pos.y(), pos.z()));
        }

        @Override
        public boolean isStep(Pos feet) {
            BlockData data = world.getBlockAt(feet.x(), feet.y() - 1, feet.z()).getBlockData();
            return data instanceof Stairs || data instanceof Slab slab && slab.getType() == Slab.Type.BOTTOM;
        }

        @Override
        public boolean isDoor(Pos feet) {
            return Tag.DOORS.isTagged(world.getBlockAt(feet.x(), feet.y(), feet.z()).getType());
        }

        private static boolean free(Block block) {
            Material type = block.getType();
            return type.isAir() || Tag.WOODEN_DOORS.isTagged(type) || Tag.WOOL_CARPETS.isTagged(type)
                || block.isPassable() && !block.isLiquid();
        }

        /** Auf einen Zaun kommt niemand hinauf, und was auf einem Möbel steht, ist kein Boden. */
        private static boolean carries(Block block) {
            Material type = block.getType();
            return !free(block) && !block.isLiquid() && !Tag.FENCES.isTagged(type) && !Tag.FENCE_GATES.isTagged(type) && !Tag.WALLS.isTagged(type)
                && !Tag.CANDLES.isTagged(type) && !Tag.FLOWER_POTS.isTagged(type)
                && !Tag.LANTERNS.isTagged(type);
        }
    }
}
