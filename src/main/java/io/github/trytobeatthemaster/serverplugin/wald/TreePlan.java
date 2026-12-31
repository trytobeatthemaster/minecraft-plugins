package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * Bauplan eines Baums, ohne Bukkit berechnet. (0, 0, 0) ist die Stelle des Setzlings, y = -1 der Boden darunter.
 * Bei vier Setzlingen ist es die Ecke mit dem kleinsten x und z. Die Blöcke stehen in der Reihenfolge, in der sie
 * wachsen: Jedes Blatt kommt nach dem Holz oder Blatt, das es hält.
 */
public record TreePlan(List<Block> blocks) {

    /** Wird Laub weiter weg vom Stammholz gesetzt, zerfällt es. */
    static final int LEAF_REACH = 6;
    /** So viel vom Laub darf fehlen, bevor der Baum dort als nicht passend gilt. */
    private static final double MISSING_LEAVES = 0.2;
    /** So hoch darf der Boden am Stamm hinaufreichen. */
    static final int FOOT = 2;

    private static final int[][] SIDES = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}};
    /** Alle 26 Nachbarn. */
    private static final int[][] AROUND = IntStream.range(0, 27).filter(i -> i != 13)
        .mapToObj(i -> new int[] {i % 3 - 1, i / 9 - 1, i / 3 % 3 - 1}).toArray(int[][]::new);

    public enum Part {
        /** Stammholz mit Achse. */
        TRUNK,
        /** Holz mit Rinde auf allen Seiten, etwa an Bruchstellen. */
        BARK,
        LEAVES,
        /** Wurzeln über dem Boden. Sie dürfen fehlen, wo kein Platz ist. */
        ROOT,
        /** Schnee, Zapfen, Ranken, Moos und Lichter. */
        ORNAMENT,
        /** Erde im Wurzelteller, nur bei Bäumen für feste Orte. */
        SOIL,
        /** Hohlraum, der frei bleiben oder geräumt werden muss, nur bei Bäumen für feste Orte. */
        HOLLOW;

        boolean isWood() {
            return this == TRUNK || this == BARK || this == ROOT;
        }
    }

    /** block: Blockzustand als Text, wie ihn {@code Bukkit.createBlockData} liest. */
    public record Block(int x, int y, int z, Part part, String block) {
        Pos pos() {
            return new Pos(x, y, z);
        }

        /** Blockname ohne Eigenschaften. */
        String name() {
            int states = block.indexOf('[');
            return states < 0 ? block : block.substring(0, states);
        }

        /** Hält Laub am Leben. Mangrovenwurzeln tun das nicht. */
        boolean isLog() {
            String name = name();
            return name.endsWith("_log") || name.endsWith("_wood");
        }
    }

    record Pos(int x, int y, int z) {

        /** Der gewöhnliche Hash wäre bei dicht liegenden Stellen oft gleich, das kostet bei großen Bäumen spürbar Zeit. */
        @Override
        public int hashCode() {
            int hash = (x * 73_856_093 ^ y * 19_349_663 ^ z * 83_492_791) * 0x9E3779B1;
            return hash ^ hash >>> 15;
        }

        Pos plus(int dx, int dy, int dz) {
            return new Pos(x + dx, y + dy, z + dz);
        }

        private Pos plus(int[] side) {
            return plus(side[0], side[1], side[2]);
        }
    }

    /** Was an der Stelle eines Blocks möglich ist. */
    enum Room {
        /** Frei, der Block kommt hin. */
        FREE,
        /** Gewachsener Boden, etwa am Hang. Der Fuß des Stamms darf darin stecken. */
        EARTH,
        /** Dort steht schon Holz, Laub oder Fels der Umgebung. Der Block fehlt dann. */
        TAKEN
    }

    /**
     * Bringt Blöcke in Wuchsreihenfolge, rechnet den Abstand des Laubs zum Holz aus und lässt weg, was in der Luft
     * hinge oder zerfallen würde.
     */
    static TreePlan of(Collection<Block> blocks) {
        Map<Pos, Block> open = new LinkedHashMap<>();
        blocks.forEach(block -> open.put(block.pos(), block));
        List<Block> grown = new ArrayList<>();
        for (Block block : blocks) {
            if (block.part() == Part.HOLLOW || block.part() == Part.SOIL) {
                grown.add(open.remove(block.pos()));
            }
        }
        growWood(open, grown);
        growLeaves(open, grown);
        Map<Pos, String> standing = new HashMap<>();
        grown.stream().filter(block -> block.part() != Part.HOLLOW).forEach(block -> standing.put(block.pos(), block.block()));
        // Ranken und Moos hängen aneinander, deshalb in der Reihenfolge, in der sie gezeichnet wurden
        for (Block block : blocks) {
            if (block.part() == Part.ORNAMENT && isHeld(block, standing)
                && standing.putIfAbsent(block.pos(), block.block()) == null) {
                grown.add(block);
            }
        }
        return new TreePlan(List.copyOf(grown));
    }

    private static void growWood(Map<Pos, Block> open, List<Block> grown) {
        Block base = null;
        for (Block block : open.values()) {
            if (block.part().isWood() && (base == null || fromRoot(block) < fromRoot(base))) {
                base = block;
            }
        }
        Deque<Block> queue = new ArrayDeque<>();
        if (base != null) {
            queue.add(open.remove(base.pos()));
        }
        while (!queue.isEmpty()) {
            Block block = queue.remove();
            grown.add(block);
            for (int[] side : AROUND) {
                Pos next = block.pos().plus(side);
                Block neighbour = open.get(next);
                if (neighbour != null && neighbour.part().isWood()) {
                    queue.add(open.remove(next));
                }
            }
        }
    }

    private static int fromRoot(Block block) {
        return block.x() * block.x() + block.z() * block.z() + 4 * block.y() * block.y();
    }

    private static void growLeaves(Map<Pos, Block> open, List<Block> grown) {
        Map<Pos, Integer> distances = new HashMap<>();
        Deque<Pos> queue = new ArrayDeque<>();
        for (Block block : grown) {
            if (block.part().isWood() && block.isLog()) {
                distances.put(block.pos(), 0);
                queue.add(block.pos());
            }
        }
        while (!queue.isEmpty()) {
            Pos pos = queue.remove();
            int distance = distances.get(pos) + 1;
            for (int[] side : SIDES) {
                Pos next = pos.plus(side);
                Block block = open.get(next);
                if (distance <= LEAF_REACH && block != null && block.part() == Part.LEAVES) {
                    open.remove(next);
                    distances.put(next, distance);
                    queue.add(next);
                    grown.add(new Block(next.x(), next.y(), next.z(), Part.LEAVES,
                        block.name() + "[distance=" + distance + ",persistent=false]"));
                }
            }
        }
    }

    /** Schnee liegt auf, Lianen hängen seitlich oder an der Liane darüber, alles andere hängt von oben. */
    private static boolean isHeld(Block block, Map<Pos, String> standing) {
        Pos pos = block.pos();
        String above = standing.get(pos.plus(0, 1, 0));
        return switch (block.block()) {
            case "snow[layers=1]", "moss_carpet" -> standing.containsKey(pos.plus(0, -1, 0));
            case "vine[west=true]" -> block.block().equals(above) || standing.containsKey(pos.plus(-1, 0, 0));
            case "vine[east=true]" -> block.block().equals(above) || standing.containsKey(pos.plus(1, 0, 0));
            case "vine[north=true]" -> block.block().equals(above) || standing.containsKey(pos.plus(0, 0, -1));
            case "vine[south=true]" -> block.block().equals(above) || standing.containsKey(pos.plus(0, 0, 1));
            default -> above != null;
        };
    }

    /**
     * Passt den Baum in seine Umgebung ein: Was schon besetzt ist, fehlt, und Laub ohne Halt dann auch.
     * null, wenn zu viel fehlen würde.
     */
    TreePlan fitted(Function<Block, Room> room) {
        List<Block> fitting = new ArrayList<>();
        long trunk = 0;
        for (Block block : blocks) {
            boolean needed = block.part() == Part.TRUNK || block.part() == Part.BARK;
            Room here = room.apply(block);
            if (here == Room.FREE) {
                fitting.add(block);
                trunk += needed ? 1 : 0;
            } else if (needed && (here != Room.EARTH || block.y() > FOOT)) {
                return null;
            }
        }
        TreePlan result = of(fitting);
        boolean whole = result.count(Part.TRUNK) + result.count(Part.BARK) == trunk
            && result.count(Part.LEAVES) >= count(Part.LEAVES) * (1 - MISSING_LEAVES);
        return whole ? result : null;
    }

    /** Um die Mitte der Stelle gedreht, je Viertel von Osten nach Süden. */
    public TreePlan turned(int quarters) {
        TreePlan turned = this;
        for (int i = 0; i < Math.floorMod(quarters, 4); i++) {
            turned = new TreePlan(turned.blocks.stream().map(block -> new Block(-block.z(), block.y(), block.x(), block.part(),
                turnedState(block.block()))).toList());
        }
        return turned;
    }

    private static String turnedState(String block) {
        return switch (block.substring(Math.max(0, block.indexOf('[')))) {
            case "[axis=x]" -> block.replace("axis=x", "axis=z");
            case "[axis=z]" -> block.replace("axis=z", "axis=x");
            case "[east=true]" -> "vine[south=true]";
            case "[south=true]" -> "vine[west=true]";
            case "[west=true]" -> "vine[north=true]";
            case "[north=true]" -> "vine[east=true]";
            default -> block;
        };
    }

    long count(Part part) {
        return blocks.stream().filter(block -> block.part() == part).count();
    }

    /** Weiteste Entfernung eines Blocks von der Stelle des Setzlings, waagerecht. */
    public int reach() {
        return blocks.stream().mapToInt(block -> Math.max(Math.abs(block.x()), Math.abs(block.z()))).max().orElse(0);
    }

    public int height() {
        return blocks.stream().mapToInt(Block::y).max().orElse(0) + 1;
    }
}
