package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Bauplan einer Struktur, relativ zur Mitte. y = 0 ist der Boden und ersetzt die oberste Erdschicht,
 * Norden ist -z, die Vorderseite zeigt nach Süden (+z). Beim Bauen wird der Plan zufällig gedreht.
 * Bewusst ohne Bukkit, damit sich Pläne testen lassen. Spätere Blöcke überschreiben frühere.
 */
public final class Plan {

    /** Weiter darf nichts von der Mitte weg liegen, sonst passt es bei der Weltgenerierung nicht. */
    public static final int EXTENT = 20;
    public static final int TOP = 48;
    public static final String AIR = "air";

    private static final Pattern FACING = Pattern.compile("facing=(north|east|south|west)");
    private static final Pattern AXIS = Pattern.compile("axis=([xz])");
    private static final Pattern ROTATION = Pattern.compile("rotation=(\\d+)");

    public record Pos(int x, int y, int z) {
    }

    public enum Figure { SANTA, ELF, SHEEP, COW, DONKEY, RABBIT }

    /** Figur in Blickrichtung yaw (0 = Süden, 90 = Westen). */
    public record Actor(Figure figure, Pos pos, float yaw) {
    }

    /** Schild mit bis zu vier Zeilen. */
    public record Sign(Pos pos, List<String> lines) {
    }

    private final Map<Pos, String> blocks = new LinkedHashMap<>();
    private final List<Pos> loot = new ArrayList<>();
    private final List<Actor> actors = new ArrayList<>();
    private final List<Sign> signs = new ArrayList<>();

    /** Alle Blöcke mit fertig verbundenen Zäunen und Scheiben. */
    public Map<Pos, String> blocks() {
        Map<Pos, String> result = new LinkedHashMap<>(blocks);
        result.replaceAll((pos, block) -> connects(block) && !block.contains("[") ? connect(pos, block) : block);
        return result;
    }

    public List<Pos> loot() {
        return loot;
    }

    public List<Actor> actors() {
        return actors;
    }

    public List<Sign> signs() {
        return signs;
    }

    public String get(int x, int y, int z) {
        return blocks.getOrDefault(new Pos(x, y, z), AIR);
    }

    // ---------------------------------------------------------------- Setzen

    public Plan put(int x, int y, int z, String block) {
        blocks.put(new Pos(x, y, z), block);
        return this;
    }

    public Plan putIfFree(int x, int y, int z, String block) {
        if (get(x, y, z).equals(AIR)) {
            put(x, y, z, block);
        }
        return this;
    }

    /** Kiste mit Geschenken, facing ist die Seite zum Spieler. */
    public Plan loot(int x, int y, int z, String facing) {
        loot.add(new Pos(x, y, z));
        return put(x, y, z, "chest[facing=" + facing + "]");
    }

    /** Stehendes Schild, rotation in Sechzehnteln: 0 zeigt nach Süden, 4 nach Westen, 8 nach Norden, 12 nach Osten. */
    public Plan sign(int x, int y, int z, int rotation, String... lines) {
        signs.add(new Sign(new Pos(x, y, z), List.of(lines)));
        return put(x, y, z, "spruce_sign[rotation=" + rotation + "]");
    }

    public Plan actor(Figure figure, int x, int y, int z, float yaw) {
        actors.add(new Actor(figure, new Pos(x, y, z), yaw));
        return this;
    }

    /** Gefüllter Quader. */
    public Plan box(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    put(x, y, z, block);
                }
            }
        }
        return this;
    }

    /** Nur die vier Seiten des Quaders. */
    public Plan walls(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        box(x1, y1, z1, x2, y2, z1, block);
        box(x1, y1, z2, x2, y2, z2, block);
        box(x1, y1, z1, x1, y2, z2, block);
        return box(x2, y1, z1, x2, y2, z2, block);
    }

    public Plan disc(int cx, int y, int cz, double radius, String block) {
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                if (Math.hypot(x, z) <= radius) {
                    put(cx + x, y, cz + z, block);
                }
            }
        }
        return this;
    }

    /** Kugel, bei hollow nur die Schale. Am Boden abgeschnitten. */
    public Plan ball(int cx, int cy, int cz, double radius, boolean hollow, String block) {
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++) {
            for (int y = Math.max(-r, -cy); y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    double distance = Math.sqrt(x * x + y * y + z * z);
                    if (distance <= radius && (!hollow || distance > radius - 1)) {
                        put(cx + x, cy + y, cz + z, block);
                    }
                }
            }
        }
        return this;
    }

    /** Tür aus zwei Hälften, facing ist die Richtung, in die man hineingeht. */
    public Plan door(int x, int y, int z, String block, String facing) {
        put(x, y, z, block + "[facing=" + facing + ",half=lower]");
        return put(x, y + 1, z, block + "[facing=" + facing + ",half=upper]");
    }

    // ---------------------------------------------------------------- Drehen

    /** Fügt einen anderen Plan ein, um Vierteldrehungen im Uhrzeigersinn gedreht. */
    public Plan insert(Plan other, int dx, int dy, int dz, int quarterTurns) {
        int turns = Math.floorMod(quarterTurns, 4);
        other.blocks.forEach((pos, block) -> blocks.put(turn(pos, turns, dx, dy, dz), turn(block, turns)));
        other.loot.forEach(pos -> loot.add(turn(pos, turns, dx, dy, dz)));
        other.signs.forEach(sign -> signs.add(new Sign(turn(sign.pos(), turns, dx, dy, dz), sign.lines())));
        other.actors.forEach(actor -> actors.add(
            new Actor(actor.figure(), turn(actor.pos(), turns, dx, dy, dz), (actor.yaw() + 90 * turns) % 360)));
        return this;
    }

    private static Pos turn(Pos pos, int turns, int dx, int dy, int dz) {
        int x = pos.x();
        int z = pos.z();
        for (int i = 0; i < turns; i++) {
            int old = x;
            x = -z;
            z = old;
        }
        return new Pos(x + dx, pos.y() + dy, z + dz);
    }

    /** Dreht facing, axis und rotation im Blocknamen mit. */
    static String turn(String block, int turns) {
        String result = block;
        for (int i = 0; i < turns; i++) {
            result = FACING.matcher(result).replaceAll(match -> "facing=" + switch (match.group(1)) {
                case "north" -> "east";
                case "east" -> "south";
                case "south" -> "west";
                default -> "north";
            });
            result = ROTATION.matcher(result).replaceAll(match -> "rotation=" + (Integer.parseInt(match.group(1)) + 4) % 16);
            result = AXIS.matcher(result).replaceAll(match -> "axis=" + (match.group(1).equals("x") ? "z" : "x"));
        }
        return result;
    }

    // ------------------------------------------------------------- Verbinden

    private static boolean connects(String block) {
        return block.endsWith("_fence") || block.endsWith("_pane") || block.equals("iron_bars");
    }

    private String connect(Pos pos, String block) {
        return block + "[north=" + joins(block, pos.x(), pos.y(), pos.z() - 1)
            + ",east=" + joins(block, pos.x() + 1, pos.y(), pos.z())
            + ",south=" + joins(block, pos.x(), pos.y(), pos.z() + 1)
            + ",west=" + joins(block, pos.x() - 1, pos.y(), pos.z()) + "]";
    }

    private boolean joins(String block, int x, int y, int z) {
        String other = get(x, y, z);
        return block.endsWith("_fence") ? other.endsWith("_fence") || isFullBlock(other)
            : connects(other) && !other.endsWith("_fence") || isFullBlock(other);
    }

    /** Grobe Einteilung nach Namen, reicht für die Blöcke in unseren Plänen. */
    public static boolean isFullBlock(String block) {
        String name = block.replaceFirst("\\[.*", "");
        return !name.matches("air|snow|chest|barrier|ladder|lever|cake|bell|flower_pot|potted_.*|.*(_fence|_gate|_pane"
            + "|_bars|_wall|_stairs|_slab|_carpet|_door|_trapdoor|_button|_sign|_banner|_bed|_leaves|lantern|torch"
            + "|chain|rail|candle|campfire|_head|_skull|_plate|cauldron|anvil|_rod)");
    }
}
