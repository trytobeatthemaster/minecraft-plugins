package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.Spot;
import io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.Use;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Legt den Garten an: Zaun, Weg und was im {@link GardenProgram} steht. Nichts davon hängt an der Ausbaustufe, deshalb bleibt er beim
 * Ausbauen des Hauses ganz, wie ihn die Bewohner hinterlassen haben.
 */
final class Gardener {

    /** Statt eines Baukörpers. */
    static final int OWNER = -1;
    /** So weit taut eine Laterne den Schnee weg. */
    private static final int THAW = 4;

    /** Eine mögliche Aufstellung: Ecke links hinten und wohin die Vorderseite zeigt. */
    private record Stand(int x, int z, Side front, double score) {

        Pos at(Spot spot) {
            Side right = front.turn(1);
            return new Pos(x + spot.along() * right.dx + spot.out() * front.dx, 0, z + spot.along() * right.dz + spot.out() * front.dz);
        }
    }

    private final Commission order;
    private final Plot plot;
    private final Look look;
    private final Layout layout;
    private final Habit habit;
    private final Dice dice;
    private final Grid house;
    /** Nur der Garten. Erst zum Schluss kommt er zum Haus, sonst verbände sich der Zaun je nach Stufe anders. */
    private final Grid grid;
    /** Spalten, auf denen etwas steht, und solche, die zum Gehen frei bleiben. y ist 0. */
    private final Set<Pos> used = new HashSet<>();
    private final Set<Pos> kept = new HashSet<>();
    private final Set<Pos> fence = new HashSet<>();
    private int open;

    Gardener(Commission order, Plot plot, Look look, Dice dice, Layout layout, Grid house) {
        this.order = order;
        this.plot = plot;
        this.look = look;
        this.layout = layout;
        this.house = house;
        this.dice = dice.of("garten");
        habit = order.style().habit;
        grid = new Grid(house.reach);
    }

    /** Liefert die Spalten, die zum Garten gehören und nicht zum Haus. */
    Set<Pos> build() {
        house.work(Phase.SCHMUCK, OWNER);
        Set<Pos> columns = new HashSet<>();
        for (int z = -house.reach; z <= house.reach; z++) {
            for (int x = -house.reach; x <= house.reach; x++) {
                if (plot.holds(x, z) && isVacant(x, z)) {
                    columns.add(new Pos(x, 0, z));
                }
            }
        }
        paths(columns);
        enclose(columns);
        open = (int) columns.stream().filter(pos -> !used.contains(pos) && !kept.contains(pos)).count();
        place(GardenProgram.LAMP, dice.of("laterne"));
        boolean plain = dice.of("schlicht").chance(0.25);
        plant(plain ? GardenProgram.plain(dice.of("wenig")) : GardenProgram.of(order, dice.of("was")), plain);
        if (habit.isWintry()) {
            snow();
        } else if (!plain) {
            scatter(columns);
        }
        Joints.apply(grid);
        for (int cell = 0; cell < grid.length(); cell++) {
            if (grid.at(cell) != null) {
                house.put(grid.x(cell), grid.y(cell), grid.z(cell), grid.at(cell));
            }
        }
        return columns;
    }

    /** Steht hier nichts vom Haus, auch keine Stufe der Gartentür? */
    private boolean isVacant(int x, int z) {
        for (int y = plot.whole().height(x, z); y <= plot.whole().height(x, z) + 6; y++) {
            if (!house.isFree(x, y, z)) {
                return false;
            }
        }
        return true;
    }

    private int ground(int x, int z) {
        return plot.whole().height(x, z);
    }

    // ----------------------------------------------------------------- Weg und Zaun

    /** Von der Gartentür, dem Durchgang oder dem Tor bis in die Mitte. */
    private void paths(Set<Pos> columns) {
        Area strip = plot.strip();
        Area way = layout.way;
        if (plot.side() == Side.NORTH) {
            if (way.z2() < layout.main().ground().z1()) {
                walk(columns, way.x1(), way.z1(), Side.NORTH, way.z1() - (strip.z1() + strip.z2()) / 2);
            } else {
                // Der Durchgang liegt am Rand, von dort geht es nach innen
                walk(columns, way.x1(), way.z1(), way.x1() > layout.main().ground().x1() ? Side.WEST : Side.EAST, 3);
            }
            return;
        }
        int gate = strip.x1() + strip.width() / 2;
        int front = house.reach;
        while (front > -house.reach && !plot.holds(gate, front)) {
            front--;
        }
        int back = front;
        while (plot.holds(gate, back - 1)) {
            back--;
        }
        int to = (front + back) / 2;
        if (way != null) {
            to = Math.min(to, way.z1());
            int from = plot.side() == Side.EAST ? way.x2() : way.x1();
            walk(columns, from, way.z1(), plot.side(), Math.abs(gate - from));
        }
        walk(columns, gate, front, Side.NORTH, front - to);
    }

    private void walk(Set<Pos> columns, int x, int z, Side side, int steps) {
        for (int i = 0; i <= steps; i++) {
            int atX = x + i * side.dx;
            int atZ = z + i * side.dz;
            if (!columns.contains(new Pos(atX, 0, atZ)) || i > 0 && Math.abs(ground(atX, atZ) - ground(atX - side.dx, atZ - side.dz)) > 1) {
                return;
            }
            kept.add(new Pos(atX, 0, atZ));
            grid.put(atX, ground(atX, atZ), atZ, dice.of("weg", atX, atZ).pick(look.path));
        }
    }

    /** Zaun, Mauer oder Hecke am Rand des Grundstücks, an der Straße mit einem offenen Tor. Wo ein Nachbarhaus steht, reicht dessen Wand. */
    private void enclose(Set<Pos> columns) {
        String kind = resolve(dice.of("zaun").pick(habit.fences), Side.SOUTH);
        boolean hedge = kind.contains("_leaves");
        String corner = kind.endsWith("_wall") || hedge ? kind : look.post();
        for (Pos pos : columns) {
            if (isRim(pos.x(), pos.z())) {
                fence.add(pos);
            }
        }
        for (Pos pos : fence) {
            int x = pos.x();
            int z = pos.z();
            int y = ground(x, z) + 1;
            if (kept.contains(pos)) {
                if (plot.side() != Side.NORTH && !plot.whole().owns(x, z + 1)) {
                    grid.put(x, y, z, look.wood + "_fence_gate[facing=south,in_wall=" + kind.endsWith("_wall") + ",open=true]");
                }
                continue;
            }
            used.add(pos);
            boolean gate = false;
            int top = y;
            for (Side side : Side.values()) {
                Pos next = new Pos(x + side.dx, 0, z + side.dz);
                gate |= side.dz == 0 && kept.contains(next) && fence.contains(next) && plot.side() != Side.NORTH;
                // Am Hang reicht er bis zum nächsten Stück hinauf
                top = fence.contains(next) ? Math.max(top, Math.min(y + 1, ground(next.x(), next.z()) + 1)) : top;
            }
            boolean post = gate || isCorner(x, z);
            for (int at = y; at <= top; at++) {
                grid.put(x, at, z, post && at == y ? corner : kind);
            }
            if (gate && kept.contains(new Pos(x - 1, 0, z)) && !hedge) {
                grid.put(x, top + 1, z, "lantern");
            }
        }
    }

    /** Liegt daneben, auch über Eck, fremder Grund? Neben dem Vorplatz des Hauses steht der Zaun auch. */
    private boolean isRim(int x, int z) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (!plot.whole().owns(x + dx, z + dz) && !plot.whole().neighbour(x + dx, z + dz)) {
                    return true;
                }
            }
        }
        return plot.side() != Side.NORTH && z > layout.main().ground().z2() && !plot.strip().contains(x - plot.side().dx, z);
    }

    /** Pfosten stehen, wo der Zaun abbiegt oder endet. */
    private boolean isCorner(int x, int z) {
        boolean alongX = fence.contains(new Pos(x - 1, 0, z)) && fence.contains(new Pos(x + 1, 0, z));
        boolean alongZ = fence.contains(new Pos(x, 0, z - 1)) && fence.contains(new Pos(x, 0, z + 1));
        return alongX == alongZ;
    }

    // ------------------------------------------------------------- Beete und Bänke

    /** Stellt auf, bis der Garten voll wirkt. Etwas Wiese bleibt. */
    private void plant(List<Furniture> pieces, boolean plain) {
        double wanted = 0.5 + 0.04 * order.wealth();
        int free = open;
        for (int i = 0; i < pieces.size() && open > 0 && 1 - free / (double) open < wanted; i++) {
            int before = used.size();
            place(pieces.get(i), dice.of("platz", i));
            free -= used.size() - before;
        }
    }

    private void place(Furniture piece, Dice pick) {
        List<Stand> stands = new ArrayList<>();
        Area strip = plot.strip();
        for (int z = Math.max(-house.reach, strip.z1()); z <= Math.min(house.reach, strip.z2()); z++) {
            for (int x = Math.max(-house.reach, strip.x1()); x <= Math.min(house.reach, strip.x2()); x++) {
                for (Side front : Side.values()) {
                    double score = score(piece, new Stand(x, z, front, 0));
                    if (score > 0) {
                        stands.add(new Stand(x, z, front, score + pick.next()));
                    }
                }
            }
        }
        Stand best = stands.stream().max(Comparator.comparingDouble(Stand::score)).orElse(null);
        if (best != null) {
            set(piece, best, pick);
        }
    }

    /** 0: passt dort nicht. Alles rückt an den Rand oder aneinander und schaut am liebsten zum Haus. */
    private double score(Furniture piece, Stand stand) {
        double score = stand.front() == plot.side().opposite() ? 1.4 : 1;
        int level = ground(stand.x(), stand.z());
        for (Spot spot : piece.spots()) {
            Pos at = stand.at(spot);
            int air = 0;
            while (air < spot.blocks().size() && spot.blocks().get(air).equals("_")) {
                air++;
            }
            // Wer von einer Stufe herunterkommt, braucht drei Blöcke Luft
            boolean clear = spot.use() == Use.STAND || air > 2;
            if (!plot.holds(at.x(), at.z()) || ground(at.x(), at.z()) != level || used.contains(at) || !clear && kept.contains(at) || !isVacant(at.x(), at.z())) {
                return 0;
            }
            Side front = stand.front();
            if (piece.wall() && spot.out() == 0 && !isBacked(at.x() - front.dx, at.z() - front.dz)) {
                return 0;
            }
            for (Side side : Side.values()) {
                score += used.contains(new Pos(at.x() + side.dx, 0, at.z() + side.dz)) ? 0.5 / piece.spots().size() : 0;
            }
        }
        return score;
    }

    /** Zaun oder die Wand des Nachbarn im Rücken. */
    private boolean isBacked(int x, int z) {
        return fence.contains(new Pos(x, 0, z)) && !kept.contains(new Pos(x, 0, z)) || plot.whole().neighbour(x, z);
    }

    private void set(Furniture piece, Stand stand, Dice pick) {
        for (Spot spot : piece.spots()) {
            Pos at = stand.at(spot);
            if (spot.use() == Use.STAND) {
                kept.add(at);
                continue;
            }
            used.add(at);
            int y = ground(at.x(), at.z()) + 1;
            for (String text : spot.blocks()) {
                boolean floor = text.startsWith("=");
                if (!text.equals("_")) {
                    grid.put(at.x(), floor ? y - 1 : y, at.z(), resolve(floor ? text.substring(1) : text, stand.front(), pick));
                }
                y += floor ? 0 : 1;
            }
        }
    }

    private String resolve(String text, Side front, Dice pick) {
        return resolve(text.equals("{p}") ? pick.pick(habit.plants) : text, front);
    }

    private String resolve(String text, Side front) {
        return Furniture.resolve(text.replace("{e}", habit.soil).replace("{g}", habit.bush).replace("{t}", habit.leaves)
            .replace("{k}", look.wallStone()).replace("{q}", front.wallAlongX() ? "z" : "x").replace("{a}", look.accent), front, look);
    }

    // -------------------------------------------------------------- Zum Schluss

    /** Blumen und Gras auf dem, was Wiese bleibt. */
    private void scatter(Set<Pos> columns) {
        for (Pos pos : columns) {
            Dice pick = dice.of("wiese", pos.x(), pos.z());
            if (!used.contains(pos) && !kept.contains(pos) && pick.chance(0.14)) {
                int y = ground(pos.x(), pos.z());
                grid.put(pos.x(), y, pos.z(), habit.turf);
                grid.put(pos.x(), y + 1, pos.z(), pick.pick(habit.plants));
            }
        }
    }

    /** Auf allem, was oben flach ist, außer neben einer Laterne. */
    private void snow() {
        List<int[]> lamps = new ArrayList<>();
        for (int cell = 0; cell < grid.length(); cell++) {
            if (grid.at(cell) != null && grid.at(cell).equals("lantern")) {
                lamps.add(new int[] {grid.x(cell), grid.y(cell), grid.z(cell)});
            }
        }
        int[] tops = grid.tops();
        for (Pos pos : used) {
            int x = pos.x();
            int y = tops[grid.column(x, pos.z())];
            int z = pos.z();
            String top = y < Grid.BOTTOM ? Grid.AIR : grid.get(x, y, z);
            Dice pick = dice.of("schnee", x, z);
            if ((Blocks.isFlatOnTop(top) || top.contains("_leaves")) && pick.chance(0.85)
                && lamps.stream().allMatch(lamp -> Math.abs(lamp[0] - x) + Math.abs(lamp[1] - y - 1) + Math.abs(lamp[2] - z) >= THAW)) {
                grid.put(x, y + 1, z, "snow[layers=" + (1 + pick.next(3)) + "]");
            }
        }
    }
}
