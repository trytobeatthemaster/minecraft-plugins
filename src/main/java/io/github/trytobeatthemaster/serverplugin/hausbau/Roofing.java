package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Form;
import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.ArrayList;
import java.util.List;

/**
 * Setzt die Dächer aller Baukörper zu einem zusammen. Jedes Dach ist eine Fläche aus Höhen, in jeder Spalte gilt die
 * höchste. Wo zwei Flächen sich treffen, entstehen Kehlen und Grate von selbst, die Treppenecken formt {@link Joints}.
 */
final class Roofing {

    private static final int NOTHING = -1000;

    /**
     * Dach eines Baukörpers in einer Spalte. up zeigt bergauf, am First null. half: auf dem Pultdach die Reihen mit
     * Treppen, dazwischen liegen Stufen. coping: Abdeckung eines Treppengiebels.
     */
    private record Cover(Body body, int y, int below, Side up, boolean verge, boolean half, boolean inside, boolean coping) {

        Cover(Body body, int y, int below, Side up, boolean verge, boolean half, boolean inside) {
            this(body, y, below, up, verge, half, inside, false);
        }
    }

    private final Site site;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final List<Body> bodies;
    private final int[] helm;
    /** Je Spalte das oberste Dach, sonst null. */
    private final Cover[] winners;
    /** Je Spalte das oberste Dach über einem Raum. Darüber kann noch der Überstand eines höheren Dachs liegen. */
    private final Cover[] rooms;

    Roofing(Site site, Look look, Habit habit, Dice dice, Grid grid, List<Body> bodies) {
        helm = habit.helms[dice.of("helm").next(habit.helms.length)];
        this.site = site;
        this.look = look;
        this.dice = dice;
        this.grid = grid;
        this.bodies = bodies;
        winners = new Cover[grid.size * grid.size];
        rooms = new Cover[winners.length];
        for (int z = -grid.reach; z <= grid.reach; z++) {
            for (int x = -grid.reach; x <= grid.reach; x++) {
                for (Body body : bodies) {
                    Cover cover = visible(body, x, z);
                    Cover best = winners[grid.column(x, z)];
                    if (cover != null && (best == null || cover.y > best.y || cover.y == best.y && cover.inside && !best.inside)) {
                        winners[grid.column(x, z)] = cover;
                    }
                    Cover room = rooms[grid.column(x, z)];
                    if (cover != null && cover.inside && (room == null || cover.y > room.y)) {
                        rooms[grid.column(x, z)] = cover;
                    }
                }
            }
        }
    }

    /** Höhe der Dachfläche in dieser Spalte, höher als alles, wenn dort kein Dach ist. */
    int height(int x, int z) {
        Cover cover = winner(x, z);
        return cover == null ? Integer.MAX_VALUE : cover.y;
    }

    /** Höhe des Dachs eines bestimmten Baukörpers, auch wenn darüber noch ein anderes liegt. */
    int height(Body body, int x, int z) {
        Cover cover = cover(body, x, z);
        return cover == null ? NOTHING : cover.y;
    }

    /** Überdeckt dieses Dach die Spalte, oder liegt sie unter einem anderen? */
    boolean rules(Body body, int x, int z) {
        Cover cover = winners[grid.column(x, z)];
        return cover != null && cover.body == body;
    }

    int ridge(Body body) {
        Area area = body.roofed();
        int top = body.top();
        for (int z = area.z1(); z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                top = Math.max(top, height(body, x, z));
            }
        }
        return top;
    }

    // ------------------------------------------------------------------- Flächen

    private Cover cover(Body body, int x, int z) {
        if (!site.owns(x, z) || body.kind() == Kind.CELLAR) {
            return null;
        }
        Area area = body.roofed();
        return switch (body.form()) {
            case SPIRE -> spire(body, area, x, z);
            case LEAN -> lean(body, area, x, z);
            default -> gabled(body, area, x, z);
        };
    }

    /** Wie {@link #cover}, aber ein Überstand endet dort, wo dahinter die Wand eines höheren Baukörpers steht. */
    private Cover visible(Body body, int x, int z) {
        Cover cover = cover(body, x, z);
        if (cover == null || cover.inside) {
            return cover;
        }
        Area area = body.roofed();
        int inX = Math.clamp(x, area.x1(), area.x2());
        int inZ = Math.clamp(z, area.z1(), area.z2());
        for (Body other : bodies) {
            if (other != body && other.hasRooms() && other.kind() != Kind.CELLAR && other.roofed().contains(inX, inZ) && other.top() > cover.y) {
                return null;
            }
        }
        return cover;
    }

    private Cover gabled(Body body, Area area, int x, int z) {
        boolean alongX = body.alongX();
        int across = alongX ? z : x;
        int low = (alongX ? area.z1() : area.x1()) - 1;
        int high = (alongX ? area.z2() : area.x2()) + 1;
        int away = Math.min(across - low, high - across);
        int along = alongX ? x : z;
        int first = alongX ? area.x1() : area.z1();
        int last = alongX ? area.x2() : area.z2();
        if (away < 0) {
            return null;
        }
        Side start = alongX ? Side.WEST : Side.NORTH;
        int beyond = Math.max(first - along, along - last);
        boolean inside = area.contains(x, z);
        if (beyond >= 0 && look.isStepped(body, 2 * along < first + last ? start : start.opposite())
            && joined(body, 2 * along < first + last ? start : start.opposite()) == null) {
            // Der Giebel steht frei, auch die Traufe endet vor ihm
            if (beyond > 0 || !inside) {
                return null;
            } else {
                // Je zwei Blöcke breite Stufen, immer höher als das Dach dahinter
                int step = body.top() + look.rise(Math.min(away + away % 2, (high - low) / 2)) + 1;
                return new Cover(body, step, step - 1, null, false, false, true, true);
            }
        }
        if (beyond > 0) {
            Body other = joined(body, along < first ? start : start.opposite());
            if (other != null) {
                // Der First läuft weiter, bis er auf das andere Dach trifft
                inside = other.roofed().contains(x, z);
                if (!inside && beyond > 1 || inside && (other.alongX() == alongX || beyond > (other.span() - 1) / 2)) {
                    return null;
                }
            } else if (beyond > 1) {
                return null;
            }
        }
        int rise = away;
        Side up = 2 * across < low + high ? alongX ? Side.SOUTH : Side.EAST : alongX ? Side.NORTH : Side.WEST;
        boolean ridge = 2 * across == low + high;
        boolean verge = beyond == 1 && !inside;
        if (body.form() == Form.HALF_HIPPED) {
            int cap = (high - low) / 2 - 2 + Math.min(along - first + 1, last + 1 - along);
            if (cap < rise) {
                rise = cap;
                up = 2 * along < first + last ? start.opposite() : start;
                ridge = false;
                verge = false;
            }
        }
        int below = look.rise(Math.max(0, rise - 1));
        // Auch auf dem steilen Dach sitzt der First nur eine Stufe höher, sonst stünde dort eine Wand
        boolean crest = rise == Math.min((high - low) / 2, body.form() == Form.HALF_HIPPED ? (high - low) / 2 - 2 + (last - first + 2) / 2 : 99);
        int y = crest ? Math.min(look.rise(rise), below + 1) : look.rise(rise);
        return new Cover(body, body.top() + y, body.top() + below, ridge ? null : up, verge, false, inside);
    }

    /**
     * Wohin der First über die eigene Giebelwand hinaus weiterläuft: in den Körper, an den er angebaut ist, oder in
     * einen angebauten, dessen First quer dazu steht.
     */
    private Body joined(Body body, Side end) {
        if (body.parent() >= 0) {
            return end == body.side().opposite() ? bodies.get(body.parent()) : null;
        }
        for (Body other : bodies) {
            if (other.parent() == body.id() && other.kind() == Kind.WING && other.side() == end
                && other.alongX() != body.alongX() && other.top() == body.top()) {
                return other;
            }
        }
        return null;
    }

    private Cover spire(Body body, Area area, int x, int z) {
        int west = x - area.x1() + 1;
        int east = area.x2() + 1 - x;
        int north = z - area.z1() + 1;
        int south = area.z2() + 1 - z;
        int away = Math.min(Math.min(west, east), Math.min(north, south));
        if (away < 0) {
            return null;
        }
        Side up = away == west && west != east ? Side.EAST : away == east && west != east ? Side.WEST
            : away == north && north != south ? Side.SOUTH : away == south && north != south ? Side.NORTH : null;
        return new Cover(body, body.top() + helm[away], body.top() + helm[Math.max(0, away - 1)], up, false,
            false, area.contains(x, z));
    }

    private Cover lean(Body body, Area area, int x, int z) {
        Side outer = body.side();
        int away = switch (outer) {
            case SOUTH -> area.z2() + 1 - z;
            case NORTH -> z - area.z1() + 1;
            case WEST -> x - area.x1() + 1;
            case EAST -> area.x2() + 1 - x;
        };
        int depth = outer.wallAlongX() ? area.depth() : area.width();
        int beside = outer.wallAlongX() ? Math.max(area.x1() - x, x - area.x2()) : Math.max(area.z1() - z, z - area.z2());
        if (away < 0 || away >= depth || beside > 1) {
            return null;
        }
        int y = body.top() + away / 2;
        return new Cover(body, y, y, outer.opposite(), beside == 1, away % 2 == 1, area.contains(x, z));
    }

    // --------------------------------------------------------------------- Decken

    void build() {
        for (int z = -grid.reach; z <= grid.reach; z++) {
            for (int x = -grid.reach; x <= grid.reach; x++) {
                Cover winner = winners[grid.column(x, z)];
                if (winner == null) {
                    continue;
                }
                place(winner, x, z);
                if (winner.inside) {
                    continue;
                }
                // Ein Überstand lässt das Dach darunter stehen, ein Raum nicht
                int room = room(x, z);
                for (Body body : bodies) {
                    Cover other = body == winner.body ? null : visible(body, x, z);
                    if (other != null && other.y >= room && other.y < winner.y && !(other.y == winner.y - 1 && !other.inside)) {
                        place(other, x, z);
                    }
                }
            }
        }
        closeGaps();
    }

    private void place(Cover cover, int x, int z) {
        grid.work(Phase.DACH, cover.body.id());
        if (cover.coping) {
            grid.put(x, cover.y, z, look.slab(look.trimStone, false));
            return;
        }
        String tile = look.tile(dice, cover.y - cover.body.top(), x, z);
        if (cover.body.form() == Form.LEAN) {
            // Auf der Außenwand liegt ein voller Block, sonst sähe man den Balken in der Dachfläche
            String cloak = cover.verge ? look.verge : tile;
            grid.put(x, cover.y, z, cover.inside && cover.y == cover.body.top() ? Blocks.full(tile)
                : cover.half ? look.stairs(cloak, cover.up) : look.slab(cloak, false));
            return;
        }
        String kind = cover.verge ? look.verge : tile;
        String full = Blocks.full(kind);
        if (cover.up == null) {
            grid.put(x, cover.y, z, look.slab(kind, false));
        } else {
            grid.put(x, cover.y, z, look.stairs(kind, cover.up));
        }
        for (int y = cover.below + 1; y < cover.y; y++) {
            grid.put(x, y, z, full);
        }
        if (cover.verge && cover.below < cover.y) {
            if (cover.up != null) {
                grid.putIfFree(x, cover.below, z, look.corbel(kind, cover.up.opposite()));
            } else if (cover.below == cover.y - 1) {
                grid.putIfFree(x, cover.y - 1, z, Blocks.full(look.verge));
            }
        }
    }

    /** Springt die Fläche zwischen zwei Spalten um mehr als einen Block, wird der Absatz geschlossen. */
    private void closeGaps() {
        for (int z = -grid.reach; z <= grid.reach; z++) {
            for (int x = -grid.reach; x <= grid.reach; x++) {
                Cover cover = rooms[grid.column(x, z)];
                if (cover == null || cover.coping || cover.body.form() == Form.LEAN) {
                    continue;
                }
                grid.work(Phase.DACH, cover.body.id());
                for (Side side : Side.values()) {
                    Cover next = lower(x + side.dx, z + side.dz, cover.y);
                    if (next == null || !next.inside && next.body != cover.body) {
                        continue;
                    }
                    for (int y = next.y + 1; y < cover.y; y++) {
                        // Neben dem eigenen Dach darf kein Giebel herausschauen, fremde Wände bleiben
                        if (grid.isFree(x, y, z) || next.body == cover.body && grid.get(x, y, z).equals(look.gable)) {
                            grid.put(x, y, z, look.tiles());
                        }
                    }
                }
            }
        }
    }

    /**
     * Neben Kehlen und Graten bleibt an einer Treppe eine Ecke offen, durch die es ins Zimmer zöge. Dort kommt unter das
     * höhere Dach daneben ein voller Block. Erst aufrufen, wenn die Treppen ihre endgültige Form haben.
     */
    void seal() {
        for (int z = -grid.reach; z <= grid.reach; z++) {
            for (int x = -grid.reach; x <= grid.reach; x++) {
                Cover cover = rooms[grid.column(x, z)];
                if (cover == null) {
                    continue;
                }
                for (Side side : Side.values()) {
                    Cover next = lower(x + side.dx, z + side.dz, cover.y);
                    if (next == null || !grid.isFree(x, next.y, z)) {
                        continue;
                    }
                    int shape = Blocks.filled(grid.get(x + side.dx, next.y, z + side.dz));
                    for (int corner = 4; corner < 8; corner++) {
                        // Die beiden oberen Ecken, die hierher zeigen
                        boolean facing = side.dx == 0 ? (corner >> 1 & 1) * 2 - 1 == -side.dz : (corner & 1) * 2 - 1 == -side.dx;
                        if (facing && (shape >> corner & 1) == 0) {
                            grid.work(Phase.DACH, cover.body.id());
                            grid.putIfFree(x, next.y, z, look.tiles());
                        }
                    }
                }
            }
        }
    }

    private int room(int x, int z) {
        return rooms[grid.column(x, z)] == null ? NOTHING : rooms[grid.column(x, z)].y;
    }

    /** Das höchste Dach in dieser Spalte unterhalb von y, das nicht im Haus verschwindet. */
    private Cover lower(int x, int z, int y) {
        Cover best = null;
        for (Body body : bodies) {
            Cover cover = Math.abs(x) > grid.reach || Math.abs(z) > grid.reach ? null : visible(body, x, z);
            if (cover != null && cover.y < y && cover.y >= room(x, z) && (best == null || cover.y > best.y)) {
                best = cover;
            }
        }
        return best;
    }

    private Cover winner(int x, int z) {
        return Math.abs(x) > grid.reach || Math.abs(z) > grid.reach ? null : winners[grid.column(x, z)];
    }

    // ------------------------------------------------------------- Schnee und Moos

    /** Schnee wird nie so hoch, dass oben eine volle Fläche entsteht, darauf könnten nachts Monster stehen. */
    private static final int DEEP = 7;
    private static final int SMALLEST_DRIFT = 8;

    /** Schnee als zusammenhängende Decke, zum Rand hin dünner. Er braucht eine Schalung, sonst fiele er herunter. */
    void snow(double amount, Layout.Chimney chimney) {
        boolean[] white = drifts(amount, chimney);
        for (int z = -grid.reach; z <= grid.reach; z++) {
            for (int x = -grid.reach; x <= grid.reach; x++) {
                if (!white[grid.column(x, z)]) {
                    continue;
                }
                int near = DEEP;
                for (int i = 0; i < 25; i++) {
                    int beside = Math.max(Math.abs(i % 5 - 2), Math.abs(i / 5 - 2));
                    Cover next = winner(x + i % 5 - 2, z + i / 5 - 2);
                    if (next != null && !next.verge && !next.coping && !white[grid.column(x + i % 5 - 2, z + i / 5 - 2)]) {
                        near = Math.min(near, beside);
                    }
                }
                Cover cover = winners[grid.column(x, z)];
                // Liegt darunter auch Schnee, bleiben zwischen den Lagen keine dunklen Fugen
                boolean below = cover.up != null && cover.body.form() != Form.SPIRE && isWhite(white, x - cover.up.dx, z - cover.up.dz);
                pile(cover, x, z, near == 1 ? 4 : near == 2 ? 6 : DEEP, below);
            }
        }
    }

    /** Wo Schnee liegt. Um den Kamin herum taut er, auf bunten Reihendächern bleibt er nur am First und an der Traufe. */
    private boolean[] drifts(double amount, Layout.Chimney chimney) {
        Dice drift = dice.of("dachschnee");
        boolean[] white = new boolean[winners.length];
        for (int z = -grid.reach; z <= grid.reach; z++) {
            for (int x = -grid.reach; x <= grid.reach; x++) {
                Cover cover = winners[grid.column(x, z)];
                if (cover == null || cover.verge || cover.coping || Math.abs(x - chimney.x()) + Math.abs(z - chimney.z()) < 3) {
                    continue;
                }
                int height = cover.y - cover.body.top();
                boolean crest = cover.up == null || cover.body.form() == Form.GABLED && cover.y >= ridge(cover.body) - 1;
                boolean here;
                if (amount < 0.3) {
                    // Nur auf dem First und in den Kehlen
                    here = (crest || isValley(cover, x, z)) && drift.patch(x, z, 5) < 0.55;
                } else if (look.tiling == Look.Tiling.STRIPED && cover.body.form() != Form.LEAN) {
                    here = (crest || height == 0) && drift.patch(x, z, 9) < 0.7;
                } else {
                    here = drift.patch(x, z, amount > 0.9 ? 3 : 7) * (amount > 0.9 ? 1 : 0.8 + (crest ? 0 : 0.2)) < amount;
                }
                white[grid.column(x, z)] = here;
            }
        }
        // Einzelne Flecken sähen aus wie liegen gelassene Bretter
        boolean[] seen = new boolean[white.length];
        for (int start = 0; start < white.length; start++) {
            if (!white[start] || seen[start]) {
                continue;
            }
            List<Integer> patch = new ArrayList<>(List.of(start));
            seen[start] = true;
            for (int i = 0; i < patch.size(); i++) {
                int at = patch.get(i);
                for (int step : new int[] {1, -1, grid.size, -grid.size}) {
                    int next = at + step;
                    if (next >= 0 && next < white.length && white[next] && !seen[next]) {
                        seen[next] = true;
                        patch.add(next);
                    }
                }
            }
            if (patch.size() < (amount < 0.3 ? 3 : SMALLEST_DRIFT)) {
                patch.forEach(at -> white[at] = false);
            }
        }
        return white;
    }

    /** Stößt hier ein anderes Dach an, das von dieser Stelle aus ansteigt? */
    private boolean isValley(Cover cover, int x, int z) {
        for (Side side : Side.values()) {
            Cover next = winner(x + side.dx, z + side.dz);
            if (next != null && next.body != cover.body && next.inside && cover.inside && next.y >= cover.y && next.up != null) {
                return true;
            }
        }
        return false;
    }

    private boolean isWhite(boolean[] white, int x, int z) {
        return winner(x, z) != null && white[grid.column(x, z)];
    }

    /** white: helle Schalung statt Dachdeckung unter dem Schnee. */
    private void pile(Cover cover, int x, int z, int layers, boolean white) {
        int y = cover.y;
        String block = grid.get(x, y, z);
        if (!Blocks.isStairs(block) && !Blocks.isSlab(block) && !Blocks.isFull(block) || cover.body.form() == Form.LEAN && !Blocks.isSlab(block)
            && !grid.isFree(x, y + 1, z)) {
            return;
        }
        String boards = white ? LIMED : look.tiles();
        boolean eave = !cover.inside && y == cover.body.top();
        boolean ledge = cover.body.form() == Form.SPIRE && isLedge(cover, x, z);
        if (eave || ledge || cover.body.form() == Form.LEAN && cover.half) {
            // Auf der Traufe liegt der Schnee einen Absatz höher als die Unterkante, sonst hinge die Schalung vor der Wand
            if (grid.isFree(x, y + 1, z)) {
                grid.work(Phase.DACH, cover.body.id());
                grid.put(x, y, z, eave ? look.slab(look.tile(dice, 0, x, z), true) : look.tiles());
                grid.work(Phase.SCHMUCK, cover.body.id());
                grid.put(x, y + 1, z, "snow[layers=" + Math.min(layers, ledge ? 3 : 4) + "]");
            }
            return;
        }
        String under = grid.get(x, y - 1, z);
        if (!under.equals(Grid.AIR) && !Blocks.isFull(under) || !cover.inside) {
            return;
        }
        grid.work(Phase.DACH, cover.body.id());
        if (cover.y > cover.body.top() + 1 && cover.body.form() != Form.LEAN || under.equals(Grid.AIR)) {
            grid.put(x, y - 1, z, boards);
        }
        for (int lower = cover.below + 1; lower < y - 1; lower++) {
            grid.put(x, lower, z, boards);
        }
        grid.work(Phase.SCHMUCK, cover.body.id());
        grid.put(x, y, z, "snow[layers=" + (cover.up == null ? Math.min(layers, 5) : layers) + "]");
    }

    /** Steht hier der nächste, mindestens zwei Blöcke höhere Absatz eines steilen Helms? Auch über Eck. */
    private boolean isLedge(Cover cover, int x, int z) {
        for (int i = 0; i < 9; i++) {
            Cover next = winner(x + i % 3 - 1, z + i / 3 - 1);
            if (next != null && next.body == cover.body && next.y >= cover.y + 2) {
                return true;
            }
        }
        return false;
    }

    private static final String LIMED = "calcite";

    /** Moos wächst von der Traufe herauf, nach oben wird es dünner. Dazwischen liegt hier und da ein alter Stein. */
    void moss(double amount) {
        Dice drift = dice.of("moos");
        for (int z = -grid.reach; z <= grid.reach; z++) {
            for (int x = -grid.reach; x <= grid.reach; x++) {
                Cover cover = winners[grid.column(x, z)];
                if (cover == null || cover.coping || cover.up == null) {
                    continue;
                }
                double high = (cover.y - cover.body.top()) / 6.0;
                double patch = drift.patch(x, z, 3.5) * 0.75 + drift.of("rand", x, z).next() * 0.25;
                if (patch > amount * (1.35 - high) || !grid.isFree(x, cover.y + 1, z)) {
                    continue;
                }
                String tile = grid.get(x, cover.y, z);
                if (Blocks.isSlab(tile) && cover.inside) {
                    // Als obere Stufe ließe sie darunter einen Spalt offen
                    continue;
                }
                grid.work(Phase.DACH, cover.body.id());
                if (Blocks.isStairs(tile) && !cover.verge) {
                    if (drift.of("stein", x, z).chance(0.08)) {
                        grid.put(x, cover.y, z, look.stairs("mossy_cobblestone", cover.up));
                        continue;
                    }
                    grid.put(x, cover.y, z, Blocks.full(look.tile(dice, 0, x, z)));
                } else if (Blocks.isSlab(tile) && !cover.verge) {
                    grid.put(x, cover.y, z, look.slab(look.tile(dice, 0, x, z), true));
                }
                if (Blocks.isFlatOnTop(grid.get(x, cover.y, z))) {
                    grid.work(Phase.SCHMUCK, cover.body.id());
                    grid.put(x, cover.y + 1, z, "moss_carpet");
                }
            }
        }
    }
}
