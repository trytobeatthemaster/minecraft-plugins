package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Ein Raum: ein Geschoss eines Baukörpers oder ein abgeteiltes Stück davon. Sorgt dafür, dass alles begehbar bleibt. */
final class Room {

    /** Wozu ein Raum im Haus da ist, die Einrichtung richtet sich danach. */
    enum Role { STUBE, KAMMER, OBEN, FLUEGEL, ANBAU, KELLER, TURM, HINTERZIMMER }

    final Body body;
    final int storey;
    /** Mit den Wänden. */
    final Area area;
    final int floor;
    final Role role;
    private final Grid grid;
    /** Hier muss man stehen können: Türen, Durchgänge, Antritt und Austritt der Treppe. */
    final Set<Pos> kept = new LinkedHashSet<>();
    /** Vor jedem davon muss ein erreichbarer Platz frei bleiben. */
    private final List<Pos> used = new ArrayList<>();
    /** So viele freie Plätze hängen zusammen, keiner darf abgeschnitten werden. */
    int open;

    Room(Grid grid, Body body, int storey, Area area, Role role) {
        this.grid = grid;
        this.body = body;
        this.storey = storey;
        this.area = area;
        this.role = role;
        floor = body.floor(storey);
    }

    private int index(int x, int z) {
        return (z - area.z1()) * area.width() + x - area.x1();
    }

    boolean isFloor(int x, int z) {
        String above = grid.get(x, floor + 2, z);
        return grid.isFree(x, floor + 1, z) && (above.equals(Grid.AIR) || above.contains("_banner")) && Blocks.isFlatOnTop(grid.get(x, floor, z));
    }

    int size() {
        return (area.width() - 2) * (area.depth() - 2);
    }

    /** Alle freien Plätze, zu denen man vom Eingang aus kommt, wenn an taken Möbel stehen. */
    BitSet reached(Collection<Pos> taken) {
        BitSet free = new BitSet();
        for (int z = area.z1() + 1; z < area.z2(); z++) {
            for (int x = area.x1() + 1; x < area.x2(); x++) {
                free.set(index(x, z), isFloor(x, z));
            }
        }
        taken.forEach(pos -> free.clear(index(pos.x(), pos.z())));
        BitSet reached = new BitSet();
        if (kept.isEmpty()) {
            return reached;
        }
        int[] queue = new int[area.width() * area.depth()];
        int count = 0;
        Pos start = kept.iterator().next();
        queue[count++] = index(start.x(), start.z());
        reached.set(queue[0]);
        int[] steps = {1, -1, area.width(), -area.width()};
        for (int i = 0; i < count; i++) {
            for (int step : steps) {
                int next = queue[i] + step;
                if (next >= 0 && free.get(next) && !reached.get(next)) {
                    reached.set(next);
                    queue[count++] = next;
                }
            }
        }
        return reached;
    }

    boolean isReached(BitSet reached, int x, int z) {
        return area.encloses(x, z) && reached.get(index(x, z));
    }

    private boolean hasAccess(Pos pos, BitSet reached) {
        for (Side side : Side.values()) {
            if (isReached(reached, pos.x() + side.dx, pos.z() + side.dz)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Bleibt alles begehbar, wenn an taken Möbel stehen? Dann sind sie eingeplant.
     *
     * @param needed daran muss man herantreten können
     * @param stand  hier muss man stehen können
     */
    boolean reserve(List<Pos> taken, List<Pos> needed, List<Pos> stand) {
        if (taken.stream().anyMatch(kept::contains)) {
            return false;
        }
        BitSet reached = reached(taken);
        if (reached.cardinality() != open - taken.size()
            || !kept.stream().allMatch(pos -> reached.get(index(pos.x(), pos.z())))
            || !stand.stream().allMatch(pos -> isReached(reached, pos.x(), pos.z()))
            || !needed.stream().allMatch(pos -> hasAccess(pos, reached))
            || !used.stream().allMatch(pos -> hasAccess(pos, reached))) {
            return false;
        }
        open = reached.cardinality();
        used.addAll(needed);
        return true;
    }
}
