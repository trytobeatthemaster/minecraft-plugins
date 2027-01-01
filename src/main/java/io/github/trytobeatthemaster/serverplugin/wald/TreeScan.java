package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Findet den ganzen Baum zu einem Stammblock und seinen Fuß. Ohne Bukkit. */
final class TreeScan {

    private static final int MAX_WOOD = 1500;
    /** Weiter seitlich sucht niemand, dicht stehende Bäume berühren sich. */
    private static final int REACH = 32;
    /** So viel Laub muss am Holz hängen, sonst ist es kein gewachsener Baum. */
    private static final int LEAVES = 5;
    private static final int LEAN = 2;
    /** Holz in dieser Höhe um den Fuß kann als Stumpf stehen bleiben. */
    private static final int STUMP_REACH = 4;
    private static final int MAX_STUMP = 200;
    /**
     * So hoch läuft eine Wurzel aus, je nach Abstand vom Stamm. Was darüber hinausragt, ist keine Wurzel, sondern hat
     * jemand gebaut. Erst der dünne, dann der dicke Stamm.
     */
    private static final int[] SLIM_ROOTS = {4, 4, 1, 0};
    private static final int[] THICK_ROOTS = {4, 4, 4, 4, 4, 2, 1, 0, 0};
    private static final int STILTS = 5;
    /** So weit reicht das Stammholz selbst um den Fuß. */
    private static final int SLIM_TRUNK = 1;
    private static final int THICK_TRUNK = 3;
    private static final int[][] SIDES = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}};

    enum Thing {
        LOG,
        /** Holz mit Rinde auf allen Seiten: Wurzelanlauf und Enden, bei gewohnten Bäumen gibt es das nicht. */
        BARK,
        /** Stelzwurzel, gehört zum Baum, aber nicht zum Stamm. */
        ROOT,
        LEAF, GROUND, OTHER;

        boolean isWood() {
            return isTrunk() || this == ROOT;
        }

        boolean isTrunk() {
            return this == LOG || this == BARK;
        }
    }

    interface Look {
        Thing at(int x, int y, int z);
    }

    /**
     * Wo ein Stamm aus dem Boden kommt.
     *
     * @param at     unterster Block des Stamms, beim dicken Stamm die Ecke mit dem kleinsten x und z
     * @param square dicker Stamm, dort gehören vier Setzlinge hin
     * @param wood   Holz, das als Stumpf übrig bleiben kann, ohne angebaute Wände
     */
    record Foot(Pos at, boolean square, List<Pos> wood) {
    }

    private record Column(int x, int z) {
    }

    private record Trunk(int low, int height) {
    }

    /** Alles zusammenhängende Holz und wie viele Blätter es berührt. */
    private record Timber(Set<Pos> wood, int leaves) {
    }

    /** @param feet leer, wenn das Holz kein gewachsener Baum ist */
    record Tree(Set<Pos> wood, List<Foot> feet) {

        boolean isGrown() {
            return !feet.isEmpty();
        }

        Foot nearest(Pos pos) {
            return feet.stream().min(Comparator.comparingDouble(
                foot -> Math.hypot(foot.at().x() - pos.x(), foot.at().z() - pos.z()))).orElseThrow();
        }
    }

    private TreeScan() {
    }

    static Tree of(Look look, Pos start) {
        return of(look, start, MAX_WOOD);
    }

    /** Für Holzfäller genügt es, einen zu großen Baum zu erkennen. */
    static Tree of(Look look, Pos start, int limit) {
        Timber timber = timber(look, start, limit);
        return new Tree(timber.wood(), timber.leaves() < LEAVES ? List.of() : feet(look, timber.wood()));
    }

    /**
     * Sucht vom Block aus nach oben, bis genug Laub gefunden ist. Lebt das Holz, kommt es in alive.
     *
     * @return das ganze zusammenhängende Holz, wenn es kein Laub trägt, sonst null
     */
    static Set<Pos> dead(Look look, Pos start, Set<Pos> alive) {
        Set<Pos> wood = new HashSet<>(Set.of(start));
        Set<Pos> leaves = new HashSet<>();
        Deque<Pos> open = new ArrayDeque<>(wood);
        while (!open.isEmpty()) {
            Pos from = open.pop();
            addLeaves(look, from, leaves);
            if (leaves.size() >= LEAVES || alive.contains(from)) {
                alive.addAll(wood);
                return null;
            }
            // Die oberen Nachbarn kommen zuletzt auf den Stapel und damit zuerst dran
            for (int i = 0; i < 27 && wood.size() < MAX_WOOD; i++) {
                Pos to = from.plus(i % 3 - 1, i / 9 - 1, i / 3 % 3 - 1);
                if (isWithin(start, to) && !wood.contains(to) && look.at(to.x(), to.y(), to.z()).isWood()) {
                    wood.add(to);
                    open.push(to);
                }
            }
        }
        return wood;
    }

    private static void addLeaves(Look look, Pos from, Set<Pos> leaves) {
        for (int[] side : SIDES) {
            Pos to = from.plus(side[0], side[1], side[2]);
            if (look.at(to.x(), to.y(), to.z()) == Thing.LEAF) {
                leaves.add(to);
            }
        }
    }

    private static boolean isWithin(Pos start, Pos to) {
        return Math.abs(to.x() - start.x()) <= REACH && Math.abs(to.z() - start.z()) <= REACH;
    }

    private static Timber timber(Look look, Pos start, int limit) {
        Set<Pos> wood = new HashSet<>(Set.of(start));
        Set<Pos> leaves = new HashSet<>();
        Deque<Pos> open = new ArrayDeque<>(wood);
        while (!open.isEmpty()) {
            Pos from = open.poll();
            addLeaves(look, from, leaves);
            for (int i = 0; i < 27 && wood.size() < limit; i++) {
                Pos to = from.plus(i % 3 - 1, i / 9 - 1, i / 3 % 3 - 1);
                if (isWithin(start, to) && !wood.contains(to) && look.at(to.x(), to.y(), to.z()).isWood()) {
                    wood.add(to);
                    open.add(to);
                }
            }
        }
        return new Timber(wood, leaves.size());
    }

    private static List<Foot> feet(Look look, Set<Pos> wood) {
        Map<Column, Trunk> trunks = new HashMap<>();
        for (Pos pos : wood) {
            if (look.at(pos.x(), pos.y() - 1, pos.z()) != Thing.GROUND) {
                continue;
            }
            int height = 1;
            while (wood.contains(pos.plus(0, height, 0))) {
                height++;
            }
            Trunk trunk = new Trunk(pos.y(), height);
            trunks.merge(new Column(pos.x(), pos.z()), trunk, (a, b) -> a.height() >= b.height() ? a : b);
        }
        List<Foot> feet = new ArrayList<>();
        Set<Column> open = new HashSet<>(trunks.keySet());
        List<Foot> props = new ArrayList<>();
        while (!open.isEmpty()) {
            List<Column> columns = cluster(open);
            (columns.stream().anyMatch(column -> carriesLog(look, column, trunks.get(column))) ? feet : props)
                .add(foot(look, columns, trunks, wood));
        }
        // Stelzwurzeln ringsum sind keine eigenen Bäume
        return feet.isEmpty() && !props.isEmpty() ? List.of(props.stream().max(Comparator.comparingInt(foot -> foot.wood().size())).orElseThrow())
            : feet;
    }

    private static boolean carriesLog(Look look, Column column, Trunk trunk) {
        for (int up = 0; up < trunk.height(); up++) {
            if (look.at(column.x(), trunk.low() + up, column.z()).isTrunk()) {
                return true;
            }
        }
        return false;
    }

    /** Spalten, die sich berühren. Nimmt sie aus open heraus. */
    private static List<Column> cluster(Set<Column> open) {
        Column first = open.iterator().next();
        open.remove(first);
        List<Column> found = new ArrayList<>(List.of(first));
        for (int i = 0; i < found.size(); i++) {
            for (int side = 0; side < 9; side++) {
                Column next = new Column(found.get(i).x() + side % 3 - 1, found.get(i).z() + side / 3 - 1);
                if (open.remove(next)) {
                    found.add(next);
                }
            }
        }
        return found;
    }

    private static Foot foot(Look look, List<Column> columns, Map<Column, Trunk> trunks, Set<Pos> wood) {
        double middleX = columns.stream().mapToInt(Column::x).average().orElseThrow();
        double middleZ = columns.stream().mapToInt(Column::z).average().orElseThrow();
        Comparator<Column> central = Comparator.comparingDouble(column -> -Math.hypot(column.x() - middleX, column.z() - middleZ));
        Column tallest = columns.stream()
            .max(Comparator.<Column>comparingInt(column -> trunks.get(column).height()).thenComparing(central)).orElseThrow();
        boolean thick = isThick(look, new Pos(tallest.x(), trunks.get(tallest).low(), tallest.z()));
        Column best = !thick ? tallest : columns.stream().max(Comparator.<Column>comparingInt(column -> thickness(column, trunks)).thenComparing(central))
                .orElseThrow();
        Pos at = new Pos(best.x(), trunks.get(best).low(), best.z());
        List<Pos> stump = wood.stream().filter(pos -> isStump(look, at, thick, pos, wood))
            .sorted(Comparator.<Pos>comparingInt(pos -> Math.abs(pos.x() - at.x()) + Math.abs(pos.y() - at.y()) + Math.abs(pos.z() - at.z()))
                .thenComparingInt(Pos::x).thenComparingInt(Pos::z).thenComparingInt(Pos::y))
            .limit(MAX_STUMP).toList();
        return new Foot(at, thick, stump);
    }

    /**
     * Gehört dieses Holz zum Fuß des Baums? Daran kann auch eine Hauswand lehnen, die darf niemand mit dem Stumpf räumen.
     * Im Zweifel nein, dann lässt der Förster die Stelle.
     */
    private static boolean isStump(Look look, Pos at, boolean thick, Pos pos, Set<Pos> wood) {
        int width = thick ? 2 : 1;
        int out = Math.max(outside(pos.x() - at.x(), width), outside(pos.z() - at.z(), width));
        int[] roots = thick ? THICK_ROOTS : SLIM_ROOTS;
        if (Math.abs(pos.y() - at.y()) > STUMP_REACH) {
            return false;
        }
        return switch (look.at(pos.x(), pos.y(), pos.z())) {
            case ROOT -> out <= STILTS;
            case LOG -> out <= (thick ? THICK_TRUNK : SLIM_TRUNK);
            default -> {
                int low = pos.y();
                while (wood.contains(new Pos(pos.x(), low - 1, pos.z()))) {
                    low--;
                }
                yield out < roots.length && pos.y() - Math.max(low, at.y()) <= roots[out];
            }
        };
    }

    /** Abstand zu einem Streifen dieser Breite ab 0. */
    private static int outside(int offset, int width) {
        return Math.max(0, Math.max(-offset, offset - width + 1));
    }

    /** Stehen hier oder dicht daneben vier Stämme im Quadrat? Ganz unten können es Wurzeln sein, weiter oben Äste. */
    private static boolean isThick(Look look, Pos low) {
        Pos foot = low;
        while (look.at(foot.x(), foot.y(), foot.z()) == Thing.ROOT) {
            foot = foot.plus(0, 1, 0);
        }
        for (int x = -LEAN; x < LEAN; x++) {
            for (int z = -LEAN; z < LEAN; z++) {
                Pos corner = foot.plus(x, 1, z);
                if (isSquare(look, corner) && isSquare(look, corner.plus(0, 1, 0))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isSquare(Look look, Pos corner) {
        for (int i = 0; i < 4; i++) {
            if (!look.at(corner.x() + i % 2, corner.y(), corner.z() + i / 2).isTrunk()) {
                return false;
            }
        }
        return true;
    }

    /** Höhe, in der von dieser Ecke aus vier Stämme nebeneinander stehen. */
    private static int thickness(Column corner, Map<Column, Trunk> trunks) {
        int height = Integer.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            Trunk trunk = trunks.get(new Column(corner.x() + i % 2, corner.z() + i / 2));
            height = trunk == null ? 0 : Math.min(height, trunk.height());
        }
        return height;
    }
}
