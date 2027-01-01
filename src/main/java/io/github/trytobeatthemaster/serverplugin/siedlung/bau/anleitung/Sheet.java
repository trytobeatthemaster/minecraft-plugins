package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.hausbau.Blocks;
import io.github.trytobeatthemaster.serverplugin.hausbau.Dice;
import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Zeichenblatt für kleine Bauwerke. Die Straße liegt immer im Süden, also bei großem z, y = 0 ist die Straße. Was neben den Bauplatz
 * ginge, fällt weg. Ohne Bukkit.
 */
public final class Sheet {

    private static final int[][] AROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int SMALLEST_DRIFT = 4;

    /** Boden einer Spalte: Höhe und ob darunter aufgefüllt wird. */
    public record Ground(int level, boolean fills) {
    }

    /** Alles fertig gedreht, relativ zur Mitte des Bauplatzes. */
    public record Result(List<Part> parts, List<Map.Entry<Pos, String>> floor, Map<Pos, Ground> columns, int depth, Pos door, List<Pos> beds,
                         List<Pos> workplaces, List<Pos> stores) {
    }

    public final Palette look;
    private final Site site;
    private final Site ways;
    private final int turns;
    private final Dice dice;
    private final Blueprint print = new Blueprint();
    private final Map<Pos, Integer> levels = new HashMap<>();
    /** Wasser, das zu festem Boden wird */
    private final Set<Pos> reclaimed = new HashSet<>();
    private final List<Pos> beds = new ArrayList<>();
    private final List<Pos> workplaces = new ArrayList<>();
    private final List<Pos> stores = new ArrayList<>();
    private Pos door;
    public final int left;
    public final int right;
    /** Weg von der Straße */
    public final int back;
    /** An der Straße */
    public final int front;

    /** @param ways gehören hier nur die Felder dazu, über die eine Straße führt */
    public Sheet(Site site, Site ways, Palette look, long seed) {
        this.site = site.facingSouth();
        this.ways = ways.facingSouth();
        this.look = look;
        turns = site.turns();
        dice = new Dice(seed);
        int x1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE;
        int z1 = Integer.MAX_VALUE;
        int z2 = Integer.MIN_VALUE;
        for (int z = -site.extent(); z <= site.extent(); z++) {
            for (int x = -site.extent(); x <= site.extent(); x++) {
                if (this.site.owns(x, z)) {
                    x1 = Math.min(x1, x);
                    x2 = Math.max(x2, x);
                    z1 = Math.min(z1, z);
                    z2 = Math.max(z2, z);
                }
            }
        }
        left = x1;
        right = x2;
        back = z1;
        front = z2;
        part("Fundament", Phase.ROHBAU);
    }

    /** Hier ist gar kein Platz, überall Schlucht oder Fels. */
    public boolean isEmpty() {
        return left > right;
    }

    public int width() {
        return right - left + 1;
    }

    public int length() {
        return front - back + 1;
    }

    public int middle() {
        return Math.floorDiv(left + right, 2);
    }

    /** Oberster fester Boden, im Wasser der Grund. */
    public int ground(int x, int z) {
        Integer level = levels.get(new Pos(x, 0, z));
        return level == null ? site.height(x, z) : level;
    }

    public boolean wet(int x, int z) {
        return site.water(x, z);
    }

    public boolean owns(int x, int z) {
        return site.owns(x, z);
    }

    /** Offenes Wasser, auch gleich neben dem Bauplatz. Steht dort schon ein Kai, ist es keins mehr. */
    public boolean open(int x, int z) {
        return owns(x, z) ? wet(x, z) : site.height(x, z) < -1;
    }

    /** Hier führt eine Straße durch. Anlagen lassen sie offen, gebaut wird höchstens darüber. */
    public boolean street(int x, int z) {
        return ways.owns(x, z);
    }

    public Dice dice(String key, int... more) {
        return dice.of(key, more);
    }

    // ------------------------------------------------------------------ Zeichnen

    /** Was danach kommt, gehört zu diesem Abschnitt. Die Gewerke kommen nacheinander auf die Baustelle. */
    public void part(String title, Phase phase) {
        print.begin(title, 1, phase.ordinal());
        print.at(0, 0, turns);
    }

    public void put(int x, int y, int z, String state) {
        if (site.owns(x, z)) {
            print.put(x, y, z, state);
        }
    }

    public void putIfFree(int x, int y, int z, String state) {
        if (at(x, y, z) == null) {
            put(x, y, z, state);
        }
    }

    public void clear(int x, int y, int z) {
        print.remove(x, y, z);
    }

    /** null, wo nichts gezeichnet ist. */
    public String at(int x, int y, int z) {
        return print.get(print.locate(x, y, z));
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, String state) {
        for (int y = y1; y <= y2; y++) {
            for (int z = z1; z <= z2; z++) {
                for (int x = x1; x <= x2; x++) {
                    put(x, y, z, state);
                }
            }
        }
    }

    /** Macht das Stück eben, auf der Höhe, die am wenigsten Erde bewegt, aber nah an der Straße. Liefert die Höhe des Bodens. */
    public int settle(int x1, int z1, int x2, int z2) {
        int[] heights = new int[(x2 - x1 + 1) * (z2 - z1 + 1)];
        int count = 0;
        for (int z = z1; z <= z2; z++) {
            for (int x = x1; x <= x2; x++) {
                if (site.owns(x, z)) {
                    heights[count++] = wet(x, z) ? 0 : ground(x, z);
                }
            }
        }
        Arrays.sort(heights, 0, count);
        int y = count == 0 ? 0 : Math.clamp(heights[count / 2], -2, 3);
        level(x1, z1, x2, z2, y);
        return y;
    }

    public void level(int x1, int z1, int x2, int z2, int y) {
        for (int z = z1; z <= z2; z++) {
            for (int x = x1; x <= x2; x++) {
                if (site.owns(x, z) && !wet(x, z)) {
                    levels.put(new Pos(x, 0, z), y);
                }
            }
        }
    }

    /** Hier wird das Wasser mit Stein aufgefüllt, nötig ist ein Block auf Höhe 0. Ohne das bleibt es unter dem Bau stehen. */
    public void reclaim(int x, int z) {
        if (wet(x, z)) {
            reclaimed.add(new Pos(x, 0, z));
        }
    }

    /** Boden aus diesem Block, im Wasser auf Pfählen. */
    public void pave(int x1, int z1, int x2, int z2, int y, String state) {
        for (int z = z1; z <= z2; z++) {
            for (int x = x1; x <= x2; x++) {
                put(x, y, z, wet(x, z) ? look.planks() : state);
                boolean corner = (x == x1 || x == x2 || (x - x1) % 4 == 0) && (z == z1 || z == z2 || (z - z1) % 4 == 0);
                if (wet(x, z) && corner) {
                    pile(x, y - 1, z, look.log("y"));
                }
            }
        }
    }

    /** Vom Boden bis zu dieser Höhe, damit am Hang und im Wasser nichts schwebt. */
    public void pile(int x, int top, int z, String state) {
        for (int y = top; y > ground(x, z) && y > top - 14; y--) {
            putIfFree(x, y, z, state);
        }
    }

    /**
     * Legt Schnee in Flecken auf die Dächer, wie auf den Häusern daneben. Zum Schluss aufrufen. An der Traufe bleibt das Dach frei, sonst
     * hinge die Schalung darunter vor der Wand.
     */
    public void snow() {
        Map<Pos, Integer> tops = new HashMap<>();
        for (Part part : print.parts()) {
            for (Pos pos : part.blocks.keySet()) {
                tops.merge(new Pos(pos.x(), 0, pos.z()), pos.y(), Math::max);
            }
        }
        Map<Pos, Integer> white = new HashMap<>();
        for (int z = back; z <= front; z++) {
            for (int x = left; x <= right; x++) {
                Integer y = tops.get(print.locate(x, 0, z));
                if (y != null && canCarrySnow(x, y, z) && dice.of("dachschnee").patch(x, z, 5) < look.snow()) {
                    white.put(new Pos(x, 0, z), y);
                }
            }
        }
        part("Dachschnee", Phase.DACH);
        for (Set<Pos> patch : patches(white.keySet())) {
            // Einzelne Flecken sähen aus wie liegen gelassene Bretter
            if (patch.size() < SMALLEST_DRIFT) {
                continue;
            }
            for (Pos pos : patch) {
                int y = white.get(pos);
                putIfFree(pos.x(), y - 1, pos.z(), "calcite");
                put(pos.x(), y, pos.z(), "snow[layers=" + dice.of("schnee", pos.x(), pos.z()).between(5, 7) + "]");
            }
        }
    }

    private boolean canCarrySnow(int x, int y, int z) {
        if (!isRoof(x, y, z)) {
            return false;
        }
        for (int[] side : AROUND) {
            if (!isRoof(x + side[0], y, z + side[1]) && !isRoof(x + side[0], y - 1, z + side[1]) && !isRoof(x + side[0], y + 1, z + side[1])) {
                return false;
            }
        }
        String under = at(x, y - 1, z);
        return under == null || Blocks.isFull(under);
    }

    private static List<Set<Pos>> patches(Set<Pos> columns) {
        List<Set<Pos>> all = new ArrayList<>();
        Set<Pos> left = new HashSet<>(columns);
        while (!left.isEmpty()) {
            Set<Pos> patch = new HashSet<>();
            Deque<Pos> open = new ArrayDeque<>(List.of(left.iterator().next()));
            while (!open.isEmpty()) {
                Pos at = open.poll();
                if (!left.remove(at)) {
                    continue;
                }
                patch.add(at);
                for (int[] side : AROUND) {
                    open.add(new Pos(at.x() + side[0], 0, at.z() + side[1]));
                }
            }
            all.add(patch);
        }
        return all;
    }

    private boolean isRoof(int x, int y, int z) {
        String state = at(x, y, z);
        return state != null && Blocks.name(state).equals(look.accent() + "_stairs");
    }

    // ------------------------------------------------------------------- Bewohner

    public void door(int x, int y, int z) {
        door = print.locate(x, y, z);
    }

    public void bed(int x, int y, int z) {
        mark(beds, x, y, z);
    }

    public void workplace(int x, int y, int z) {
        mark(workplaces, x, y, z);
    }

    public void store(int x, int y, int z) {
        mark(stores, x, y, z);
    }

    private void mark(List<Pos> marks, int x, int y, int z) {
        if (site.owns(x, z)) {
            marks.add(print.locate(x, y, z));
        }
    }

    // -------------------------------------------------------------------- Ergebnis

    /** Mauern wie Zäune: Gebaut wird ohne Blockphysik, also müssen sie ihre Nachbarn schon kennen. */
    private void joinWalls() {
        int[][] steps = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        String[] sides = {"north", "east", "south", "west"};
        for (Part part : print.parts()) {
            part.blocks.replaceAll((pos, state) -> {
                if (!Blocks.name(state).endsWith("_wall")) {
                    return state;
                }
                String above = print.get(new Pos(pos.x(), pos.y() + 1, pos.z()));
                String height = above != null && (Blocks.isFull(above) || Blocks.name(above).endsWith("_wall")) ? "tall" : "low";
                boolean[] joined = new boolean[4];
                StringBuilder text = new StringBuilder(Blocks.name(state)).append('[');
                for (int i = 0; i < 4; i++) {
                    String beside = print.get(new Pos(pos.x() + steps[i][0], pos.y(), pos.z() + steps[i][1]));
                    joined[i] = beside != null && (Blocks.isFull(beside) || Blocks.name(beside).endsWith("_wall"));
                    text.append(sides[i]).append('=').append(joined[i] ? height : "none").append(',');
                }
                boolean straight = joined[0] == joined[2] && joined[1] == joined[3] && joined[0] != joined[1];
                return text.append("up=").append(!straight || above != null && !Blocks.isFull(above)).append(']').toString();
            });
        }
    }

    public Result finish() {
        print.connectNeighbours();
        joinWalls();
        List<Map.Entry<Pos, String>> floor = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
        Map<Pos, Ground> columns = new LinkedHashMap<>();
        for (Part part : print.parts()) {
            Part above = new Part(part.title, 1, part.turn);
            part.blocks.forEach((pos, state) -> {
                if (pos.y() <= 0) {
                    floor.add(Map.entry(pos, state));
                } else {
                    above.blocks.put(pos, state);
                }
                Pos local = Blueprint.turn(pos.x(), 0, pos.z(), -turns);
                columns.computeIfAbsent(new Pos(pos.x(), 0, pos.z()), column -> wet(local.x(), local.z())
                    ? new Ground(-1, reclaimed.contains(local)) : new Ground(ground(local.x(), local.z()), true));
            });
            if (!above.blocks.isEmpty()) {
                parts.add(above);
            }
        }
        floor.sort(Comparator.comparingInt((Map.Entry<Pos, String> entry) -> entry.getKey().y())
            .thenComparingDouble(entry -> Math.hypot(entry.getKey().x(), entry.getKey().z())));
        return new Result(parts, floor, columns, Builder.DEPTH, door, List.copyOf(beds), List.copyOf(workplaces), List.copyOf(stores));
    }
}
