package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Grobe Eigenschaften der Blöcke, abgeleitet aus ihrem Namen. Bewusst ohne Bukkit. */
public final class Blocks {

    private static final Pattern FULL = Pattern.compile(".*(_planks|_log|_wood|_wool|_concrete|bricks|_terracotta|_tiles"
        + "|_deepslate|stone|_block|_andesite|_granite|_diorite|_tuff|_bookshelf)|terracotta|deepslate|andesite|diorite|granite|tuff"
        + "|calcite|bookshelf|barrel|crafting_table|smithing_table|cartography_table|fletching_table|loom|furnace|smoker"
        + "|blast_furnace|dirt|coarse_dirt|podzol|gravel|packed_mud|note_block|jukebox|jack_o_lantern");
    private static final Pattern THIN = Pattern.compile("air|snow|.*torch|.*_carpet|.*_banner|.*_sign|.*_button"
        + "|.*_pressure_plate|short_grass|fern|.*_sapling|vine");

    private Blocks() {
    }

    /** Voller Block zu einer Art, von der es Treppen und Stufen gibt: brick wird bricks, spruce wird spruce_planks. */
    public static String full(String kind) {
        return kind.endsWith("brick") || kind.endsWith("tile") ? kind + "s"
            : kind.matches(".*(stone|deepslate|andesite|granite|diorite|tuff|_wool|_concrete)") ? kind : kind + "_planks";
    }

    public static String name(String block) {
        int bracket = block.indexOf('[');
        return bracket < 0 ? block : block.substring(0, bracket);
    }

    public static boolean has(String block, String property) {
        return block.contains("[" + property) || block.contains("," + property);
    }

    static Map<String, String> properties(String block) {
        int bracket = block.indexOf('[');
        if (bracket < 0) {
            return new HashMap<>();
        }
        Map<String, String> result = new TreeMap<>();
        for (String pair : block.substring(bracket + 1, block.length() - 1).split(",")) {
            int equals = pair.indexOf('=');
            result.put(pair.substring(0, equals), pair.substring(equals + 1));
        }
        return result;
    }

    /** Einmal je Zustand ausgerechnet, die Prüfungen fragen sehr oft. */
    private record Traits(boolean stairs, boolean slab, boolean full, boolean flat, boolean step, boolean passable,
                          boolean shut, int light) {

        static Traits of(String block) {
            String name = name(block);
            boolean stairs = name.endsWith("_stairs");
            boolean slab = name.endsWith("_slab");
            boolean full = FULL.matcher(name).matches() && !name.equals("grindstone") || slab && has(block, "type=double");
            boolean flat = full || slab && has(block, "type=top") || stairs && has(block, "half=top");
            boolean step = slab && !flat || stairs && !flat || name.endsWith("_bed");
            boolean passable = THIN.matcher(name).matches() || name.endsWith("_door") || name.endsWith("_fence_gate");
            boolean shut = full || stairs || slab || name.endsWith("_pane") || name.endsWith("_door") || name.equals("campfire");
            int light = switch (name) {
                case "lantern", "jack_o_lantern" -> 15;
                case "campfire" -> has(block, "lit=false") ? 0 : 15;
                case "torch", "wall_torch" -> 14;
                case "furnace", "smoker", "blast_furnace" -> has(block, "lit=true") ? 13 : 0;
                default -> name.endsWith("candle") && has(block, "lit=true")
                    ? 3 * Integer.parseInt(properties(block).getOrDefault("candles", "1")) : 0;
            };
            return new Traits(stairs, slab, full, flat, step, passable, shut, light);
        }
    }

    private static final Map<String, Traits> KNOWN = new ConcurrentHashMap<>();

    private static Traits traits(String block) {
        return KNOWN.computeIfAbsent(block, Traits::of);
    }

    static boolean isStairs(String block) {
        return traits(block).stairs;
    }

    static boolean isSlab(String block) {
        return traits(block).slab;
    }

    public static boolean isFull(String block) {
        return traits(block).full;
    }

    /** Oben eine volle Fläche, darauf hält Schnee und man kann darauf stehen. */
    public static boolean isFlatOnTop(String block) {
        return traits(block).flat;
    }

    /** Stufe, auf die man ohne Sprung kommt. */
    static boolean isStep(String block) {
        return traits(block).step;
    }

    /** Man kann hindurchlaufen, Türen zählen als offen. */
    public static boolean isPassable(String block) {
        return traits(block).passable;
    }

    /** Hält Regen und Wind ab: Wände, Dächer, Fenster und geschlossene Türen. */
    static boolean isShut(String block) {
        return traits(block).shut;
    }

    static boolean blocksLight(String block) {
        Traits traits = traits(block);
        return traits.full || traits.stairs || traits.slab;
    }

    static int lightOf(String block) {
        return traits(block).light;
    }

    private static final Map<String, Integer> SHAPES = new ConcurrentHashMap<>();

    /** Welche der acht Ecken eines Blocks Wind und Regen abhalten: Bit 0 Osten, Bit 1 Süden, Bit 2 oben. */
    static int filled(String block) {
        return SHAPES.computeIfAbsent(block, state -> {
            if (!isShut(state)) {
                return 0;
            }
            if (isSlab(state)) {
                return has(state, "type=top") ? 0xf0 : has(state, "type=double") ? 0xff : 0x0f;
            }
            if (!isStairs(state)) {
                return 0xff;
            }
            Map<String, String> properties = properties(state);
            Side facing = Side.valueOf(properties.get("facing").toUpperCase(Locale.ROOT));
            String shape = properties.getOrDefault("shape", "straight");
            Side other = shape.endsWith("left") ? facing.turn(-1) : facing.turn(1);
            int tall = 0;
            for (int i = 0; i < 4; i++) {
                boolean back = facing.dx == 0 ? (i >> 1) * 2 - 1 == facing.dz : (i & 1) * 2 - 1 == facing.dx;
                boolean beside = other.dx == 0 ? (i >> 1) * 2 - 1 == other.dz : (i & 1) * 2 - 1 == other.dx;
                if (shape.equals("straight") ? back : shape.startsWith("outer") ? back && beside : back || beside) {
                    tall |= 1 << i;
                }
            }
            return has(state, "half=top") ? 0xf0 | tall : 0x0f | tall << 4;
        });
    }
}
