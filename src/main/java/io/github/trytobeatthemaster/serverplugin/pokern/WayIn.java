package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Der Weg von draußen an den Tisch. Die Wegsuche von Minecraft gibt sich damit zufrieden, genau unter einem Zimmer zu stehen,
 * wenn die Treppe auf der anderen Seite des Hauses liegt. Deshalb wird hier vom Platz aus rückwärts gesucht, bis ins Freie.
 */
final class WayIn {

    /** Mehr Stellen sieht er sich nicht an */
    private static final int MOST = 6000;
    /** So viele Schritte unter freiem Himmel, dann ist es kein Balkon */
    private static final int OPEN = 10;
    /** Jeder wievielte Schritt ein Zwischenziel wird */
    private static final int LEG = 5;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Was man über eine Stelle wissen muss, an der die Füße stehen könnten. */
    interface Ground {

        boolean stands(Pos feet);

        boolean underSky(Pos feet);
    }

    private record Step(Pos feet, Step before, int open) {
    }

    private WayIn() {
    }

    /** Zwischenziele von draußen bis kurz vor den Platz, leer wenn es keinen Weg gibt. */
    static List<Location> to(Location seat) {
        World world = seat.getWorld();
        return search(new Pos(seat.getBlockX(), seat.clone().add(0, 0.6, 0).getBlockY(), seat.getBlockZ()), new Built(world)).stream()
            .map(feet -> new Location(world, feet.x() + 0.5, feet.y(), feet.z() + 0.5)).toList();
    }

    static List<Pos> search(Pos from, Ground ground) {
        Deque<Step> open = new ArrayDeque<>(List.of(new Step(from, null, 0)));
        Set<Pos> known = new HashSet<>(Set.of(from));
        while (!open.isEmpty() && known.size() < MOST) {
            Step here = open.poll();
            if (here.open == OPEN) {
                return legs(here);
            }
            for (int[] side : SIDES) {
                for (int up = -1; up <= 1; up++) {
                    Pos next = new Pos(here.feet.x() + side[0], here.feet.y() + up, here.feet.z() + side[1]);
                    if (!known.contains(next) && ground.stands(next)) {
                        known.add(next);
                        open.add(new Step(next, here, ground.underSky(next) ? here.open + 1 : 0));
                    }
                }
            }
        }
        return List.of();
    }

    private static List<Pos> legs(Step outside) {
        List<Pos> legs = new ArrayList<>();
        int count = 0;
        for (Step step = outside; step.before != null; step = step.before) {
            if (count++ % LEG == 0) {
                legs.add(step.feet);
            }
        }
        return legs;
    }

    private record Built(World world) implements Ground {

        @Override
        public boolean stands(Pos feet) {
            if (!world.isChunkLoaded(feet.x() >> 4, feet.z() >> 4)) {
                return false;
            }
            Block block = world.getBlockAt(feet.x(), feet.y(), feet.z());
            Block below = block.getRelative(0, -1, 0);
            return free(block) && free(block.getRelative(0, 1, 0)) && !free(below)
                && !Tag.FENCES.isTagged(below.getType()) && !Tag.WALLS.isTagged(below.getType());
        }

        private static boolean free(Block block) {
            Material type = block.getType();
            return type.isAir() || Tag.WOODEN_DOORS.isTagged(type) || Tag.WOOL_CARPETS.isTagged(type)
                || block.isPassable() && !block.isLiquid();
        }

        @Override
        public boolean underSky(Pos feet) {
            return world.getHighestBlockYAt(feet.x(), feet.z()) <= feet.y();
        }
    }
}
