package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.Map;

/** Verbindet Zäune, Scheiben und Mauern und formt Treppenecken. Beim Setzen ohne Blockphysik macht das niemand. */
final class Joints {

    private final Grid grid;

    private Joints(Grid grid) {
        this.grid = grid;
    }

    static void apply(Grid grid) {
        Joints joints = new Joints(grid);
        String[] result = new String[grid.length()];
        // Erst alles ausrechnen, damit schon Verbundenes die Nachbarn nicht stört
        for (int cell = 0; cell < result.length; cell++) {
            if (grid.at(cell) != null) {
                result[cell] = joints.joined(grid.at(cell), grid.x(cell), grid.y(cell), grid.z(cell));
            }
        }
        for (int cell = 0; cell < result.length; cell++) {
            if (result[cell] != null) {
                grid.replace(cell, result[cell]);
            }
        }
    }

    private String joined(String block, int x, int y, int z) {
        String name = Blocks.name(block);
        if (Blocks.isStairs(block)) {
            return shape(block, x, y, z);
        }
        boolean wall = name.endsWith("_wall");
        if (!wall && !name.endsWith("_fence") && !name.endsWith("_pane")) {
            return null;
        }
        String above = grid.get(x, y + 1, z);
        StringBuilder sides = new StringBuilder(name).append('[');
        int count = 0;
        int mask = 0;
        for (Side side : Side.values()) {
            boolean joins = joins(name, grid.get(x + side.dx, y, z + side.dz), side);
            count += joins ? 1 : 0;
            mask |= joins ? 1 << side.ordinal() : 0;
            sides.append(side == Side.NORTH ? "" : ",").append(side.key()).append('=')
                .append(wall ? joins ? Blocks.isFull(above) ? "tall" : "low" : "none" : joins);
        }
        if (wall) {
            boolean straight = mask == 0b0101 || mask == 0b1010;
            sides.append(",up=").append(!straight || !above.equals(Grid.AIR) || count == 0);
        }
        return sides.append(']').toString();
    }

    private static boolean joins(String name, String other, Side side) {
        String otherName = Blocks.name(other);
        String kind = name.substring(name.lastIndexOf('_'));
        return Blocks.isFull(other) || otherName.endsWith(kind) || Blocks.isStairs(other) && facing(other) == side.opposite()
            || !kind.equals("_pane") && otherName.endsWith("_fence_gate");
    }

    // Wie in Vanilla: Eine quer stehende Treppe davor oder dahinter macht aus dieser eine Ecke
    private String shape(String block, int x, int y, int z) {
        Side facing = facing(block);
        boolean top = Blocks.has(block, "half=top");
        String shape = "straight";
        Side front = stairs(x + facing.dx, y, z + facing.dz, top);
        Side back = stairs(x - facing.dx, y, z - facing.dz, top);
        if (front != null && isAcross(front, facing) && stairs(x - front.dx, y, z - front.dz, top) != facing) {
            shape = front == facing.turn(-1) ? "outer_left" : "outer_right";
        } else if (back != null && isAcross(back, facing) && stairs(x + back.dx, y, z + back.dz, top) != facing) {
            shape = back == facing.turn(-1) ? "inner_left" : "inner_right";
        }
        Map<String, String> properties = Blocks.properties(block);
        return Blocks.name(block) + "[facing=" + facing.key() + ",half=" + properties.getOrDefault("half", "bottom")
            + ",shape=" + shape + "]";
    }

    private static boolean isAcross(Side one, Side other) {
        return (one.ordinal() + other.ordinal()) % 2 == 1;
    }

    /** Richtung der Treppe an diesem Ort oder null. */
    private Side stairs(int x, int y, int z, boolean top) {
        String block = grid.get(x, y, z);
        return Blocks.isStairs(block) && Blocks.has(block, "half=top") == top ? facing(block) : null;
    }

    private static Side facing(String block) {
        for (Side side : Side.values()) {
            if (Blocks.has(block, "facing=" + side.key())) {
                return side;
            }
        }
        return Side.NORTH;
    }
}
