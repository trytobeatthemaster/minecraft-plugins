package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Ein fertig geplantes Haus. Koordinaten wie in {@link Site}: relativ zur Mitte des Grundstücks, y = 0 ist die Straße.
 * Rechnet einige Millisekunden, gehört also nicht in den Haupt-Thread.
 */
public final class House {

    /** Ein Block in der Reihenfolge, in der er gesetzt wird. */
    public record Step(Phase phase, String part, Pos pos, String block) {
    }

    private final Commission order;
    private final List<Step> steps;
    private final Map<Pos, String> blocks = new LinkedHashMap<>();
    private final Set<Pos> columns = new HashSet<>();
    /** Neue Höhe des Bodens vor der Tür, Spalten mit y = 0 */
    private final Map<Pos, Integer> graded = new HashMap<>();
    private final Street.Front front;
    private final List<Pos> beds;
    private final List<Pos> work;
    private final List<Pos> stores;
    private final List<Pos> doors;
    private final Den den;
    private final Set<Pos> garden;
    final List<Pos> standing;
    final Layout layout;
    /** Der Plan in Südansicht, für Prüfungen. */
    final Grid grid;

    private House(Commission order, Layout layout, Grid grid, Rooms rooms, Street.Front front, Set<Pos> yard, Map<Pos, Integer> way) {
        this.front = front;
        this.order = order;
        this.layout = layout;
        this.grid = grid;
        int turns = order.site().turns();
        List<Step> found = new ArrayList<>();
        for (int cell = 0; cell < grid.length(); cell++) {
            String block = grid.at(cell);
            if (block != null) {
                Pos pos = Blueprint.turn(grid.x(cell), grid.y(cell), grid.z(cell), turns);
                found.add(new Step(grid.phaseAt(cell), grid.ownerAt(cell) == Gardener.OWNER ? "Garten" : title(layout.bodies.get(grid.ownerAt(cell))), pos,
                    Blueprint.turnState(block, turns)));
            }
        }
        // Unten beginnen, in jeder Lage reihum
        found.sort(Comparator.comparing(Step::phase).thenComparingInt(step -> step.pos().y()));
        steps = List.copyOf(found);
        for (Step step : steps) {
            blocks.put(step.pos(), step.block());
            columns.add(new Pos(step.pos().x(), 0, step.pos().z()));
        }
        way.forEach((pos, level) -> graded.put(Blueprint.turn(pos.x(), 0, pos.z(), turns), level));
        columns.addAll(graded.keySet());
        beds = turned(rooms.beds, turns);
        work = turned(rooms.work, turns);
        stores = turned(rooms.stores, turns);
        standing = rooms.standing();
        Body main = layout.main();
        Pos door = new Pos(main.ground().x1() + layout.door, main.floor() + 1, main.ground().z2());
        List<Pos> all = new ArrayList<>(List.of(door));
        for (Layout.Exit exit : layout.exits) {
            Body body = layout.bodies.get(exit.body());
            all.add(new Pos(body.ground().wallX(exit.side(), exit.u()), body.floor(exit.storey()) + 1, body.ground().wallZ(exit.side(), exit.u())));
        }
        doors = turned(all, turns);
        den = rooms.den == null ? null : rooms.den.turned(turns);
        garden = Set.copyOf(turned(List.copyOf(yard), turns));
    }

    private static List<Pos> turned(List<Pos> spots, int turns) {
        return spots.stream().map(pos -> Blueprint.turn(pos.x(), pos.y(), pos.z(), turns)).toList();
    }

    private static String title(Body body) {
        return switch (body.kind()) {
            case MAIN -> "Haupthaus";
            case WING -> "Querflügel";
            case ANNEX -> "Anbau";
            case TOWER -> "Turm";
            case PORCH -> "Vordach";
            case ORIEL -> "Erker";
            case GABLE -> "Zwerchgiebel";
            case DORMER -> "Gaube";
            case CELLAR -> "Keller";
            case VERANDA -> "Laube";
            case SHED -> "Unterstand";
        };
    }

    /** Leer, wenn auf dem Grundstück kein Haus Platz hat. */
    public static Optional<House> plan(Commission order) {
        Site whole = order.site().facingSouth();
        Plot plot = Plot.of(order.garden(), whole);
        Layout layout = plot == null ? null : Layout.create(order, plot.rest(), plot);
        if (layout == null) {
            // Reicht der Platz nicht für beides, geht das Haus vor
            plot = null;
            layout = Layout.create(order, whole, null);
        }
        Site site = plot == null ? whole : plot.rest();
        Habit habit = order.style().habit;
        if (layout == null) {
            return Optional.empty();
        }
        Dice dice = new Dice(order.seed());
        Look look = order.style().look(dice, order.purpose(), order.wealth(), site);
        Grid grid = new Grid(site.extent());
        Roofing roofing = new Roofing(site, look, habit, dice, grid, layout.bodies);
        new Walls(order, site, look, dice, grid, layout, roofing).build();
        Map<Pos, Integer> way = new Groundwork(habit, order.purpose(), site, look, dice, grid, layout, roofing).build();
        roofing.build();
        Rooms rooms = new Rooms(order, look, dice, grid, layout);
        rooms.build();
        if (habit.snow > 0) {
            roofing.snow(habit.snow, layout.chimney);
        }
        if (habit.moss > 0) {
            roofing.moss(habit.moss);
        }
        // Was jetzt noch vors Haus kommt, steht auf dem neuen Boden
        Site outside = site.graded(way);
        new Trade(order, outside, look, dice, grid, layout, roofing).build();
        Trimmings trimmings = new Trimmings(order, outside, look, dice, grid, layout, roofing);
        trimmings.build();
        if (order.festive()) {
            new Festive(order, outside, look, dice, grid, layout).build();
        }
        Joints.apply(grid);
        roofing.seal();
        trimmings.lamps();
        Set<Pos> yard = plot == null ? Set.of() : new Gardener(order, plot, look, dice, layout, grid).build();
        Body main = layout.main();
        int door = main.ground().x1() + layout.door;
        int street = main.ground().z2();
        while (site.owns(door, street + 1)) {
            street++;
        }
        Street.Front front = new Street.Front(roofing.ridge(main), look.roof + (look.tiling == Look.Tiling.STRIPED ? "+" + look.roof2 : ""),
            look.facade(main), main.isGable(Side.SOUTH), street - main.ground().z2(), layout.front() > main.ground().z2());
        return Optional.of(new House(order, layout, grid, rooms, front, yard, way));
    }

    /** Die Ansicht von der Straße, damit die Nachbarn anders aussehen können. */
    public Street.Front front() {
        return front;
    }

    public Commission order() {
        return order;
    }

    /** Alle Blöcke in Baureihenfolge: Fundament, Rohbau, Dach, Ausbau, Einrichtung, Schmuck, je von unten nach oben. */
    public List<Step> steps() {
        return steps;
    }

    public Map<Pos, String> blocks() {
        return blocks;
    }

    /** Alle Spalten mit y = 0, in denen etwas vom Haus steht. */
    Set<Pos> columns() {
        return columns;
    }

    /**
     * Spalten, in denen der Boden für dieses Haus erst hergerichtet werden muss: wo before noch nicht stand oder der
     * Fußboden jetzt anders liegt. Überall sonst haben die Bewohner längst ihre eigenen Sachen stehen.
     */
    Set<Pos> freshColumns(House before) {
        return columns.stream().filter(column -> !before.columns.contains(column)
            || !before.floorAt(column.x(), column.z()).equals(floorAt(column.x(), column.z()))).collect(Collectors.toSet());
    }

    /** Prüfsumme des Bauplans, auf jedem Rechner gleich. */
    int fingerprint() {
        int hash = 1;
        for (Step step : steps) {
            hash = (((hash * 31 + step.pos().x()) * 31 + step.pos().y()) * 31 + step.pos().z()) * 31 + step.block().hashCode();
        }
        return hash;
    }

    /** Stückliste: Blöcke je Art, ohne Zustände. Türen und Betten zählen einmal, nicht je Hälfte. */
    public Map<String, Integer> materials() {
        return count(steps);
    }

    static Map<String, Integer> count(List<Step> steps) {
        Map<String, Integer> counts = new TreeMap<>();
        for (Step step : steps) {
            boolean second = Blocks.name(step.block()).endsWith("_door") && Blocks.has(step.block(), "half=upper")
                || Blocks.has(step.block(), "part=head");
            // Schnee fällt von selbst, den muss niemand liefern
            if (!second && !step.block().equals(Grid.AIR) && !Blocks.name(step.block()).equals("snow")) {
                counts.merge(Blocks.name(step.block()), 1, Integer::sum);
            }
        }
        return counts;
    }

    /** Das ganze Haus als Auftrag, die Gewerke kommen nacheinander. */
    public BuildPlan plan() {
        return new HousePlan(this, steps, columns);
    }

    /** Der nächste Ausbau, leer wenn das Haus ausgewachsen ist. Stufen, in denen nichts mehr Platz hat, fallen weg. */
    public Optional<Extension> next() {
        for (int stage = order.stage() + 1; stage <= Commission.STAGES; stage++) {
            House after = plan(order.at(stage)).orElseThrow();
            if (!after.layout.bodies.equals(layout.bodies)) {
                return Optional.of(Extension.between(this, after));
            }
        }
        return Optional.empty();
    }

    /** Dasselbe Haus mit oder ohne Weihnachtsschmuck, als Auftrag. Leer, wenn es schon so aussieht. */
    public Optional<Extension> festive(boolean festive) {
        return order.festive() == festive ? Optional.empty()
            : plan(order.festive(festive)).map(after -> Extension.between(this, after));
    }

    /** Höhe des Bodens unter dem Haus und auf dem Weg von der Tür zur Straße, sonst leer, auch unter Pfahlhäusern. Koordinaten wie in {@link Site}. */
    OptionalInt floorAt(int x, int z) {
        Integer level = graded.get(new Pos(x, 0, z));
        if (level != null) {
            return OptionalInt.of(level);
        }
        if (layout.stilts) {
            return OptionalInt.empty();
        }
        Pos local = Blueprint.turn(x, 0, z, -order.site().turns());
        return layout.bodies.stream().filter(body -> body.hasRooms() && body.ground().contains(local.x(), local.z()))
            .mapToInt(body -> body.floor() - 1).min();
    }

    /** Neue Höhe des Bodens vor der Tür, Spalten mit y = 0. Nur wenn die Höhe der Straße bekannt ist. */
    Map<Pos, Integer> graded() {
        return graded;
    }

    /** Fußenden der Betten. */
    public List<Pos> beds() {
        return beds;
    }

    public List<Pos> workplaces() {
        return work;
    }

    public List<Pos> stores() {
        return stores;
    }

    /** Leer, wenn keiner bestellt war oder keiner hineinpasst. Wer das Haus baut, meldet ihn bei {@link Dens}. */
    public Optional<Den> den() {
        return Optional.ofNullable(den);
    }

    /**
     * Spalten mit y = 0, die zum Garten gehören, auch die Wiese. Dort räumen die Bewohner um, also beim Instandhalten und Umbauen nichts
     * anfassen. Leer ohne Garten, auch wenn für den bestellten kein Platz war.
     */
    public Set<Pos> gardenColumns() {
        return garden;
    }

    /** Mitte des Haupthauses in z, gerechnet mit der Straße im Süden. Für Schnittbilder. */
    public int cut() {
        return (layout.main().ground().z1() + layout.main().ground().z2()) / 2 + 1;
    }

    /** Zuerst die Haustür, dann Gartentür, Keller, Steg und Balkon. */
    public List<Pos> doors() {
        return doors;
    }
}
