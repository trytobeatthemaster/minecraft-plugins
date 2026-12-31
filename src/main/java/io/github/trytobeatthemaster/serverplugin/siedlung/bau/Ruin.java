package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Blocks;
import io.github.trytobeatthemaster.serverplugin.hausbau.Dice;
import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lässt einen Bau verfallen: Löcher im Dach, fehlende Scheiben, Moos und Spinnweben, kein Licht, keine Betten. Wände und Balken stehen
 * noch. Herrichten braucht keine eigene Zeichnung, es ist der Unterschied zum heilen Bau.
 */
final class Ruin {

    private static final int[][] AROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** Auf so viele Dachblöcke kommt ein Loch, mindestens eins */
    private static final int ROOF_PER_HOLE = 90;
    private static final double HOLE = 1.9;
    private static final int WEBS = 7;

    private final Drawing whole;
    private final Dice dice;

    private Ruin(Drawing whole, long seed) {
        this.whole = whole;
        dice = new Dice(seed).of("verfall");
    }

    static Drawing of(Drawing whole, long seed) {
        return new Ruin(whole, seed).draw();
    }

    private Drawing draw() {
        Set<Pos> holes = holes();
        Map<Pos, String> left = new HashMap<>();
        whole.blocks().forEach((pos, state) -> {
            String old = holes.contains(pos) ? null : decay(pos, state);
            if (old != null) {
                left.put(pos, old);
            }
        });
        dropLoose(left);
        Map<Pos, String> grown = new HashMap<>();
        boolean cold = whole.blocks().values().stream().anyMatch(state -> Blocks.name(state).equals("snow"));
        for (Pos hole : holes) {
            litter(hole, left, grown, cold);
        }
        webs(left, grown);
        return whole.changed((pos, state) -> left.get(pos), grown, "Verfall", Phase.SCHMUCK.ordinal());
    }

    private Set<Pos> holes() {
        List<Pos> roof = new ArrayList<>();
        Set<Pos> all = new HashSet<>();
        for (Part part : whole.parts()) {
            if (part.turn == Phase.DACH.ordinal()) {
                part.blocks.forEach((pos, state) -> {
                    all.add(pos);
                    if (!isBeam(state) && !Blocks.name(state).equals("snow")) {
                        roof.add(pos);
                    }
                });
            }
        }
        Set<Pos> holes = new HashSet<>();
        if (roof.isEmpty()) {
            return holes;
        }
        for (int i = 0; i <= roof.size() / ROOF_PER_HOLE; i++) {
            Pos center = roof.get(dice.of("loch", i).next(roof.size()));
            for (Pos pos : all) {
                String state = whole.blockAt(pos);
                if (!isBeam(state) && Math.hypot(Math.hypot(pos.x() - center.x(), pos.z() - center.z()), pos.y() - center.y()) <= HOLE) {
                    holes.add(pos);
                }
            }
        }
        return holes;
    }

    private static boolean isBeam(String state) {
        String name = Blocks.name(state);
        return name.endsWith("_log") || name.endsWith("_wood") || name.endsWith("_fence");
    }

    /** Was aus einem Block in vielen Wintern wird, null wenn er fehlt. */
    private String decay(Pos pos, String state) {
        String name = Blocks.name(state);
        String rest = state.substring(name.length());
        Dice own = dice.of("block", pos.x(), pos.y(), pos.z());
        if (name.endsWith("_bed") || name.endsWith("lantern") || name.endsWith("torch") || name.endsWith("candle")) {
            return null;
        }
        if (name.endsWith("glass_pane") || name.endsWith("glass")) {
            return own.chance(0.45) ? own.chance(0.35) ? "cobweb" : null : state;
        }
        if (name.endsWith("_wool") || name.endsWith("_carpet") || name.endsWith("_banner")) {
            return own.chance(0.6) ? null : state;
        }
        if (name.endsWith("_trapdoor")) {
            return own.chance(0.35) ? null : state;
        }
        if (name.endsWith("_fence") || name.endsWith("_fence_gate")) {
            return own.chance(0.15) ? null : state;
        }
        if (name.equals("barrel") || name.equals("hay_block") || name.equals("bookshelf")) {
            return own.chance(0.5) ? null : state;
        }
        if (name.startsWith("potted_") || name.equals("wheat")) {
            return null;
        }
        if (name.startsWith("cobblestone")) {
            return own.chance(0.4) ? "mossy_" + state : state;
        }
        if (name.equals("stone_bricks")) {
            return own.chance(0.3) ? "mossy_stone_bricks" : own.chance(0.25) ? "cracked_stone_bricks" : state;
        }
        if (name.startsWith("stone_brick_")) {
            return own.chance(0.3) ? "mossy_" + state : state;
        }
        return rest.contains("lit=true") ? name + rest.replace("lit=true", "lit=false") : state;
    }

    /** Was seinen Halt verloren hat, fällt mit herunter. Sonst täte es das erst, wenn jemand daneben einen Block setzt. */
    private void dropLoose(Map<Pos, String> left) {
        boolean more = true;
        while (more) {
            more = left.entrySet().removeIf(entry -> {
                Pos hold = hold(entry.getKey(), entry.getValue());
                return hold != null && whole.blockAt(hold) != null && !left.containsKey(hold);
            });
        }
    }

    /** Woran ein Block hängt oder worauf er liegt, null wenn er von allein hält. */
    static Pos hold(Pos pos, String state) {
        String name = Blocks.name(state);
        if (Blocks.has(state, "hanging=true")) {
            return new Pos(pos.x(), pos.y() + 1, pos.z());
        }
        if (name.equals("snow") || name.endsWith("_carpet") || name.endsWith("candle") || name.endsWith("lantern") || name.equals("torch")
            || name.startsWith("potted_") || name.equals("flower_pot") || name.endsWith("_pressure_plate") || name.equals("campfire")
            || name.endsWith("_door")) {
            return new Pos(pos.x(), pos.y() - 1, pos.z());
        }
        if (name.equals("ladder") || name.equals("wall_torch") || name.endsWith("_wall_banner") || name.endsWith("_wall_sign")) {
            String facing = state.replaceAll(".*facing=(\\w+).*", "$1");
            return switch (facing) {
                case "north" -> new Pos(pos.x(), pos.y(), pos.z() + 1);
                case "south" -> new Pos(pos.x(), pos.y(), pos.z() - 1);
                case "west" -> new Pos(pos.x() + 1, pos.y(), pos.z());
                default -> new Pos(pos.x() - 1, pos.y(), pos.z());
            };
        }
        return null;
    }

    /** Durch das Loch schneit es herein. */
    private void litter(Pos hole, Map<Pos, String> left, Map<Pos, String> grown, boolean cold) {
        for (int y = hole.y() - 1; y > hole.y() - 16; y--) {
            Pos pos = new Pos(hole.x(), y, hole.z());
            String below = left.get(pos);
            if (below == null) {
                continue;
            }
            Pos top = new Pos(pos.x(), y + 1, pos.z());
            if (Blocks.isFlatOnTop(below) && !left.containsKey(top) && whole.blockAt(top) == null) {
                grown.put(top, cold ? "snow[layers=" + dice.of("schnee", top.x(), top.z()).between(1, 3) + "]" : "moss_carpet");
            }
            return;
        }
    }

    /** Spinnweben oben in den Ecken. */
    private void webs(Map<Pos, String> left, Map<Pos, String> grown) {
        List<Pos> corners = new ArrayList<>();
        for (Pos above : whole.blocks().keySet()) {
            Pos pos = new Pos(above.x(), above.y() - 1, above.z());
            if (!left.containsKey(above) || whole.blockAt(pos) != null || grown.containsKey(pos) || pos.y() < 2) {
                continue;
            }
            int walls = 0;
            for (int[] side : AROUND) {
                String beside = left.get(new Pos(pos.x() + side[0], pos.y(), pos.z() + side[1]));
                walls += beside != null && Blocks.isFull(beside) ? 1 : 0;
            }
            if (walls == 2) {
                corners.add(pos);
            }
        }
        for (int i = 0; i < WEBS && !corners.isEmpty(); i++) {
            grown.put(corners.remove(dice.of("netz", i).next(corners.size())), "cobweb");
        }
    }
}
