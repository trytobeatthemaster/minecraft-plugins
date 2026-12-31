package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Building.Column;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.bukkit.Material;
import org.bukkit.Tag;

/**
 * Unterscheidet in der fertigen Welt die Landschaft einer {@link Zone} von Gebautem. Beides kann aus denselben
 * Blöcken bestehen, aber die Landschaft lässt sich aus dem Seed nachrechnen. Nur was genau dort steht, wo sie es
 * hingesetzt hat, gilt als natürlich.
 */
final class Wilderness {

    /** So weit unter der Oberfläche kann Deko stehen, etwa unter Bäumen. */
    private static final int SEARCH_DEPTH = 40;
    private static final int GROUND_DEPTH = 3;
    private static final int MAX_TRUNK = 120;
    /** Daraus besteht Deko, aber auch der Boden. */
    private static final Set<String> NATURAL = Set.of("snow_block", "packed_ice", "blue_ice", "terracotta", "brown_terracotta");
    /** Alle 26 Nachbarn. */
    private static final int[][] AROUND = IntStream.range(0, 27).filter(i -> i != 13)
        .mapToObj(i -> new int[] {i % 3 - 1, i / 3 % 3 - 1, i / 9 - 1}).toArray(int[][]::new);

    /** Blockname ohne Eigenschaften an einer Stelle. */
    interface Blocks {
        String at(int x, int y, int z);
    }

    private final Area area;
    private final ZoneMap zones;
    private final Landscape landscape;
    private final Landscape.Spared spared;
    private final long seed;
    /** Deko je Chunk, jede als Menge der Blöcke, die noch so stehen wie gesetzt. */
    private final Map<Column, List<Set<Plan.Pos>>> decor = new HashMap<>();

    Wilderness(Area area, ZoneMap zones, Landscape landscape, Landscape.Spared spared, long seed) {
        this.area = area;
        this.zones = zones;
        this.landscape = landscape;
        this.spared = spared;
        this.seed = seed;
    }

    /** Teil der Landschaft über dem Boden, darf also weg: Deko, gefärbte Stämme und Lichter im Laub. */
    boolean isScenery(int x, int y, int z) {
        Plan.Pos pos = new Plan.Pos(x, y, z);
        if (decorIn(x >> 4, z >> 4).stream().anyMatch(blocks -> blocks.contains(pos))) {
            return true;
        }
        Zone zone = zones.at(x, z);
        return zone != null && (isTrunk(zone, x, y, z) || isAccent(zone, x, y, z));
    }

    /** Dünne Bodenschicht der Landschaft, auch an Überhängen. Das Muster ist je Spalte festgelegt. */
    boolean isGround(int x, int y, int z) {
        Zone zone = zones.at(x, z);
        String block = zone == null ? null : Landscape.groundBlock(zone, x, z);
        if (block == null || !name(x, y, z).equals(block)) {
            return false;
        }
        for (int depth = 1; depth <= GROUND_DEPTH; depth++) {
            if (!name(x, y - depth, z).equals(block)) {
                Material below = area.get(x, y - depth, z);
                // Luft gibt es unter Überhängen
                return Area.isRock(below) || below == Material.BEDROCK || Area.isRemovable(below);
            }
        }
        return false;
    }

    /** Räumt Deko, die in diese Spalten ragt, als Ganzes weg, damit keine halben Stücke stehen bleiben. */
    void clearDecor(Set<Column> columns) {
        Set<Column> chunks = new HashSet<>();
        columns.forEach(column -> chunks.add(new Column(column.x() >> 4, column.z() >> 4)));
        for (Column chunk : chunks) {
            for (Set<Plan.Pos> blocks : decorIn(chunk.x(), chunk.z())) {
                if (blocks.stream().anyMatch(pos -> columns.contains(new Column(pos.x(), pos.z())))) {
                    blocks.forEach(pos -> area.set(pos.x(), pos.y(), pos.z(), Plan.AIR));
                }
            }
        }
    }

    private List<Set<Plan.Pos>> decorIn(int chunkX, int chunkZ) {
        return decor.computeIfAbsent(new Column(chunkX, chunkZ), chunk -> {
            List<Set<Plan.Pos>> result = new ArrayList<>();
            for (Landscape.Decoration decoration : landscape.decorations(chunkX * 16, chunkZ * 16, seed, spared)) {
                int top = area.surface(decoration.x(), decoration.z());
                result.add(match(decoration, top, top - SEARCH_DEPTH, this::name));
            }
            return result;
        });
    }

    /**
     * Sucht die Höhe, in der die Deko steht, und liefert ihre unveränderten Blöcke.
     * Leer, wenn weniger als die Hälfte passt, dann stand sie hier nie.
     */
    static Set<Plan.Pos> match(Landscape.Decoration decoration, int top, int bottom, Blocks world) {
        Map<Plan.Pos, String> plan = new HashMap<>();
        decoration.plan().blocks().forEach((pos, block) -> plan.put(pos, block.replaceFirst("\\[.*", "")));
        plan.values().removeIf(Plan.AIR::equals);
        Set<Plan.Pos> best = Set.of();
        for (int floor = top; floor >= bottom; floor--) {
            Set<Plan.Pos> found = new HashSet<>();
            int misses = 0;
            for (Map.Entry<Plan.Pos, String> entry : plan.entrySet()) {
                Plan.Pos pos = entry.getKey();
                Plan.Pos there = new Plan.Pos(decoration.x() + pos.x(), floor + pos.y(), decoration.z() + pos.z());
                if (world.at(there.x(), there.y(), there.z()).equals(entry.getValue())) {
                    found.add(there);
                } else if (++misses * 2 > plan.size()) {
                    break;
                }
            }
            if (misses * 2 <= plan.size() && found.size() > best.size()) {
                addFeet(plan, decoration, floor, world, found);
                best = found;
            }
        }
        return best;
    }

    /** Am Hang reicht die unterste Lage einen Block tiefer. Was dort auch Boden sein kann, zählt nicht dazu. */
    private static void addFeet(Map<Plan.Pos, String> plan, Landscape.Decoration decoration, int floor, Blocks world, Set<Plan.Pos> found) {
        plan.forEach((pos, block) -> {
            Plan.Pos foot = new Plan.Pos(decoration.x() + pos.x(), floor, decoration.z() + pos.z());
            if (pos.y() == 1 && Plan.isFullBlock(block) && !NATURAL.contains(block) && world.at(foot.x(), foot.y(), foot.z()).equals(block)) {
                found.add(foot);
            }
        });
    }

    /** Gefärbter Stamm oder Ast: führt nur über seinesgleichen, nie abwärts, bis ans Laub. */
    private boolean isTrunk(Zone zone, int x, int y, int z) {
        if (!isTrunkBlock(zone, x, y, z)) {
            return false;
        }
        Set<Plan.Pos> seen = new HashSet<>();
        Deque<Plan.Pos> open = new ArrayDeque<>();
        Plan.Pos start = new Plan.Pos(x, y, z);
        seen.add(start);
        open.add(start);
        boolean crown = false;
        while (!open.isEmpty()) {
            Plan.Pos pos = open.remove();
            crown |= touchesCrown(pos.x(), pos.y(), pos.z());
            for (int[] side : AROUND) {
                Plan.Pos next = new Plan.Pos(pos.x() + side[0], pos.y() + side[1], pos.z() + side[2]);
                if (next.y() >= y && !seen.contains(next) && isTrunkBlock(zone, next.x(), next.y(), next.z())
                    && !isGround(next.x(), next.y(), next.z())) {
                    if (seen.size() == MAX_TRUNK) {
                        // So viel Holz hat kein Baum, das ist gebaut
                        return false;
                    }
                    seen.add(next);
                    open.add(next);
                }
            }
        }
        return crown;
    }

    private boolean isTrunkBlock(Zone zone, int x, int y, int z) {
        return name(x, y, z).equals(Landscape.trunkBlock(zone, y));
    }

    private boolean isAccent(Zone zone, int x, int y, int z) {
        return name(x, y, z).equals(Landscape.leafBlock(zone, x, y, z, true)) && touchesCrown(x, y, z);
    }

    private boolean touchesCrown(int x, int y, int z) {
        for (int[] side : AROUND) {
            if (isCrown(area.get(x + side[0], y + side[1], z + side[2]))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCrown(Material material) {
        return Tag.LEAVES.isTagged(material) || material == Material.BROWN_MUSHROOM_BLOCK;
    }

    private String name(int x, int y, int z) {
        return area.get(x, y, z).getKey().getKey();
    }
}
