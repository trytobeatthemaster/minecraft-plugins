package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

/** Von Spielern gebaute und als .nbt gespeicherte Struktur, die unterste Schicht ist der Boden. */
record CustomBuilding(String id, int weight, Structure structure) implements Building {

    static final int MAX_WIDTH = Plan.EXTENT * 2 + 1;

    private static final StructureRotation[] ROTATIONS = {
        StructureRotation.NONE, StructureRotation.CLOCKWISE_90, StructureRotation.CLOCKWISE_180,
        StructureRotation.COUNTERCLOCKWISE_90};

    @Override
    public String title() {
        return id + " (eigene)";
    }

    static boolean fits(BlockVector size) {
        return size.getBlockX() >= 1 && size.getBlockY() >= 2 && size.getBlockZ() >= 1
            && size.getBlockX() <= MAX_WIDTH && size.getBlockZ() <= MAX_WIDTH && size.getBlockY() <= Plan.TOP + 1;
    }

    @Override
    public Shape shape(Random random, int quarterTurns) {
        BlockVector size = structure.getSize();
        int turns = Math.floorMod(quarterTurns, 4);
        Column corner = turn(-size.getBlockX() / 2, -size.getBlockZ() / 2, turns);
        Set<Column> columns = new HashSet<>();
        for (int x = 0; x < size.getBlockX(); x++) {
            for (int z = 0; z < size.getBlockZ(); z++) {
                Column column = turn(x, z, turns);
                columns.add(new Column(corner.x() + column.x(), corner.z() + column.z()));
            }
        }
        long seed = random.nextLong();
        return new Shape() {
            @Override
            public Set<Column> columns() {
                return columns;
            }

            @Override
            public int height() {
                return size.getBlockY() - 1;
            }

            @Override
            public void place(Area area, int x, int y, int z) {
                structure.place(area.region(), new BlockVector(x + corner.x(), y, z + corner.z()), true,
                    ROTATIONS[turns], Mirror.NONE, -1, 1, new Random(seed));
                // Wer ohne Boden gespeichert hat, soll kein Loch bekommen
                for (Column column : columns) {
                    if (area.get(x + column.x(), y, z + column.z()).isAir()) {
                        area.set(x + column.x(), y, z + column.z(), "snow_block");
                    }
                }
            }
        };
    }

    private static Column turn(int x, int z, int turns) {
        return switch (turns) {
            case 1 -> new Column(-z, x);
            case 2 -> new Column(-x, -z);
            case 3 -> new Column(z, -x);
            default -> new Column(x, z);
        };
    }
}
