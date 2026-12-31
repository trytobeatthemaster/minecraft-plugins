package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Der Weg vom alten zum neuen Zustand. Neubau, Ausbau, Herrichten, Ausbessern und Weiterbauen nach einem Absturz sind alle dasselbe:
 * der Unterschied zwischen zwei Zeichnungen.
 */
final class Rework implements BuildPlan {

    private final Drawing target;
    private final List<Part> parts = new ArrayList<>();
    private final List<Map.Entry<Pos, String>> floor;
    private final List<Map.Entry<Pos, String>> removed;
    private final Set<Pos> cleared;

    private Rework(Drawing target, Set<Pos> placed, Map<Pos, String> removed, Set<Pos> cleared) {
        this.target = target;
        this.cleared = cleared;
        floor = target.floorOrder().stream().filter(entry -> placed.contains(entry.getKey())).toList();
        for (Part part : target.parts()) {
            Part open = new Part(part.title, 1, part.turn);
            part.blocks.forEach((pos, state) -> {
                if (placed.contains(pos)) {
                    open.blocks.put(pos, state);
                }
            });
            if (!open.blocks.isEmpty()) {
                parts.add(open);
            }
        }
        this.removed = removed.entrySet().stream().sorted((a, b) -> Integer.compare(b.getKey().y(), a.getKey().y()))
            .map(entry -> Map.entry(entry.getKey(), entry.getValue())).toList();
    }

    /**
     * @param shown was in dieser Spalte (y = 0) noch steht. {@code target} selbst heißt: Hier ist schon alles fertig, null: noch gar nichts
     */
    static Rework between(Function<Pos, Drawing> shown, Drawing target, Collection<Drawing> olds) {
        Set<Pos> placed = new HashSet<>();
        target.blocks().forEach((pos, state) -> {
            Drawing old = shown.apply(column(pos));
            if (old == null || old != target && !state.equals(old.blockAt(pos))) {
                placed.add(pos);
            }
        });
        Map<Pos, String> removed = new HashMap<>();
        for (Drawing old : olds) {
            old.blocks().forEach((pos, state) -> {
                if (old != target && shown.apply(column(pos)) == old && !state.equals(target.blockAt(pos))) {
                    removed.put(pos, state);
                }
            });
        }
        Set<Pos> cleared = new HashSet<>();
        target.ground().forEach((column, ground) -> {
            Drawing old = shown.apply(column);
            if (old != target && (old == null || !ground.equals(old.ground().get(column)))) {
                cleared.add(column);
            }
        });
        return new Rework(target, placed, removed, cleared);
    }

    /** Ein Neubau auf freiem Platz. */
    static Rework fresh(Drawing target) {
        return between(column -> null, target, List.of());
    }

    /** Setzt nur diese Stellen wieder ein, räumt nichts. */
    static Rework mending(Drawing target, Set<Pos> missing) {
        return new Rework(target, missing, Map.of(), Set.of());
    }

    /** Baut nichts, nennt aber alle Spalten, in denen der Bau je stand. */
    static Rework leaving(Drawing last, Collection<Drawing> earlier) {
        Set<Pos> all = new HashSet<>(last.ground().keySet());
        earlier.forEach(drawing -> all.addAll(drawing.ground().keySet()));
        return new Rework(last, Set.of(), Map.of(), all);
    }

    static Pos column(Pos pos) {
        return pos.y() == 0 ? pos : new Pos(pos.x(), 0, pos.z());
    }

    Drawing target() {
        return target;
    }

    boolean isNothing() {
        return parts.isEmpty() && floor.isEmpty() && removed.isEmpty() && cleared.isEmpty();
    }

    /** Alles, was gesetzt oder abgetragen wird. */
    Set<Pos> touched() {
        Set<Pos> touched = new HashSet<>();
        floor.forEach(entry -> touched.add(entry.getKey()));
        parts.forEach(part -> touched.addAll(part.blocks.keySet()));
        removed.forEach(entry -> touched.add(entry.getKey()));
        return touched;
    }

    @Override
    public int extent() {
        return target.extent();
    }

    @Override
    public int depth() {
        return target.depth();
    }

    @Override
    public List<Part> parts() {
        return parts;
    }

    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return floor;
    }

    @Override
    public List<Map.Entry<Pos, String>> removed() {
        return removed;
    }

    @Override
    public Routes routes() {
        return target.routes();
    }

    @Override
    public List<Pos> spots(Part part) {
        return List.of();
    }

    @Override
    public String blockAt(Pos pos) {
        return target.blockAt(pos);
    }

    @Override
    public boolean usesColumn(int x, int z) {
        return cleared.contains(new Pos(x, 0, z));
    }

    @Override
    public int level(int x, int z) {
        return target.level(x, z);
    }

    @Override
    public boolean fills(int x, int z) {
        return target.fills(x, z);
    }
}
