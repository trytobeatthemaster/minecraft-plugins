package io.github.trytobeatthemaster.serverplugin.bautrupp;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Sammelt die Blöcke eines Bauwerks, aufgeteilt in Bauabschnitte. Koordinaten sind relativ zur Mitte,
 * y = 0 ist der Boden. Bewusst ohne Bukkit, damit sich der Plan testen lässt.
 */
public final class Blueprint {

    public record Pos(int x, int y, int z) {
    }

    /** Ein Bauabschnitt, etwa eine Bude. */
    public static final class Part {
        public final String title;
        /** Wie viele Villager höchstens gleichzeitig daran arbeiten. */
        final int crew;
        /** Abschnitte mit höherer Zahl fangen erst an, wenn alle mit kleinerer fertig sind. */
        public final int turn;
        public final Map<Pos, String> blocks = new LinkedHashMap<>();

        public Part(String title, int crew) {
            this(title, crew, 0);
        }

        public Part(String title, int crew, int turn) {
            this.title = title;
            this.crew = crew;
            this.turn = turn;
        }

        /** Von unten nach oben, je Lage reihum. */
        List<Map.Entry<Pos, String>> buildOrder() {
            List<Map.Entry<Pos, String>> order = new ArrayList<>(blocks.entrySet());
            order.sort((a, b) -> Integer.compare(a.getKey().y(), b.getKey().y()));
            return order;
        }

        /** Mitte des Abschnitts, y ist die Oberkante. */
        Pos top() {
            int minX = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxZ = Integer.MIN_VALUE;
            int top = 0;
            for (Pos pos : blocks.keySet()) {
                minX = Math.min(minX, pos.x());
                maxX = Math.max(maxX, pos.x());
                minZ = Math.min(minZ, pos.z());
                maxZ = Math.max(maxZ, pos.z());
                top = Math.max(top, pos.y());
            }
            return new Pos(Math.floorDiv(minX + maxX, 2), top, Math.floorDiv(minZ + maxZ, 2));
        }
    }

    private static final List<String> SIDES = List.of("north", "east", "south", "west");
    private static final int[][] STEPS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    private final List<Part> parts = new ArrayList<>();
    private final Map<Pos, Part> owners = new LinkedHashMap<>();
    private Part current;
    private int originX;
    private int originZ;
    private int turns;

    public Part begin(String title, int crew) {
        return begin(title, crew, 0);
    }

    /** turn wie in {@link Part#turn}. */
    public Part begin(String title, int crew, int turn) {
        current = new Part(title, crew, turn);
        parts.add(current);
        at(0, 0, 0);
        return current;
    }

    /** Legt fest, wohin die folgenden Blöcke kommen: Ursprung und Vierteldrehungen im Uhrzeigersinn. */
    public void at(int x, int z, int quarterTurns) {
        originX = x;
        originZ = z;
        turns = Math.floorMod(quarterTurns, 4);
    }

    public Pos locate(int x, int y, int z) {
        Pos turned = turn(x, y, z, turns);
        return new Pos(originX + turned.x(), y, originZ + turned.z());
    }

    public static Pos turn(int x, int y, int z, int turns) {
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> new Pos(-z, y, x);
            case 2 -> new Pos(-x, y, -z);
            case 3 -> new Pos(z, y, -x);
            default -> new Pos(x, y, z);
        };
    }

    public void put(int x, int y, int z, String state) {
        Pos pos = locate(x, y, z);
        Part before = owners.put(pos, current);
        if (before != null) {
            before.blocks.remove(pos);
        }
        current.blocks.put(pos, turnState(state, turns));
    }

    public void remove(int x, int y, int z) {
        Pos pos = locate(x, y, z);
        Part owner = owners.remove(pos);
        if (owner != null) {
            owner.blocks.remove(pos);
        }
    }

    public void putIfFree(int x, int y, int z, String state) {
        if (!owners.containsKey(locate(x, y, z))) {
            put(x, y, z, state);
        }
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, String state) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    put(x, y, z, state);
                }
            }
        }
    }

    public String get(Pos pos) {
        Part owner = owners.get(pos);
        return owner == null ? null : owner.blocks.get(pos);
    }

    public List<Part> parts() {
        return parts;
    }

    public Collection<Pos> positions() {
        return owners.keySet();
    }

    // ------------------------------------------------------------ Blockzustände

    public static String turnState(String state, int turns) {
        int bracket = state.indexOf('[');
        if (turns == 0 || bracket < 0) {
            return state;
        }
        Map<String, String> turned = new TreeMap<>();
        properties(state).forEach((key, value) -> {
            if (SIDES.contains(key)) {
                turned.put(SIDES.get((SIDES.indexOf(key) + turns) % 4), value);
            } else if (key.equals("facing") && SIDES.contains(value)) {
                turned.put(key, SIDES.get((SIDES.indexOf(value) + turns) % 4));
            } else if (key.equals("rotation")) {
                turned.put(key, String.valueOf((Integer.parseInt(value) + 4 * turns) % 16));
            } else if (key.equals("axis") && turns % 2 == 1 && !value.equals("y")) {
                turned.put(key, value.equals("x") ? "z" : "x");
            } else {
                turned.put(key, value);
            }
        });
        return withProperties(state.substring(0, bracket), turned);
    }

    static Map<String, String> properties(String state) {
        Map<String, String> result = new TreeMap<>();
        int bracket = state.indexOf('[');
        if (bracket >= 0) {
            for (String pair : state.substring(bracket + 1, state.length() - 1).split(",")) {
                String[] sides = pair.split("=");
                result.put(sides[0], sides[1]);
            }
        }
        return result;
    }

    private static String withProperties(String id, Map<String, String> properties) {
        StringBuilder text = new StringBuilder(id).append('[');
        properties.forEach((key, value) -> text.append(text.charAt(text.length() - 1) == '[' ? "" : ",")
            .append(key).append('=').append(value));
        return text.append(']').toString();
    }

    /**
     * Gebaut wird ohne Blockphysik, deshalb müssen Zäune und Scheiben hier schon wissen,
     * mit welchen Nachbarn sie sich verbinden.
     */
    public void connectNeighbours() {
        for (Part part : parts) {
            part.blocks.replaceAll((pos, state) -> {
                if (!connects(state)) {
                    return state;
                }
                Map<String, String> properties = properties(state);
                for (int side = 0; side < 4; side++) {
                    String neighbour = get(new Pos(pos.x() + STEPS[side][0], pos.y(), pos.z() + STEPS[side][1]));
                    if (neighbour != null && (connects(neighbour) || isFullBlock(neighbour))) {
                        properties.put(SIDES.get(side), "true");
                    }
                }
                int bracket = state.indexOf('[');
                return properties.isEmpty() ? state
                    : withProperties(bracket < 0 ? state : state.substring(0, bracket), properties);
            });
        }
    }

    private static boolean connects(String state) {
        String id = id(state);
        return id.endsWith("_fence") || id.endsWith("_pane") || id.equals("iron_bars");
    }

    private static boolean isFullBlock(String state) {
        String id = id(state);
        return id.endsWith("_planks") || id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_wool")
            || id.endsWith("_concrete") || id.endsWith("bricks") || id.endsWith("_block") || id.endsWith("_terracotta");
    }

    static String id(String state) {
        int bracket = state.indexOf('[');
        return bracket < 0 ? state : state.substring(0, bracket);
    }
}
