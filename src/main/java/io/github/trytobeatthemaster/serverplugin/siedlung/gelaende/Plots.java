package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.hausbau.Garden;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Gate;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Piece.Tile;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Craft;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.TownPlan;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Vergibt die Plätze eines Orts und merkt sie sich in seinem {@link Allotment}. Einmal vergeben heißt für immer, auch wenn sich Gelände und
 * Spielerland danach ändern. Kein Zugriff auf die Welt.
 */
final class Plots {

    /** Der ausgetretene Weg. Kein Bau des Regelwerks: Er kostet nichts und ist einfach da, wo man geht */
    static final String PATH = "pfad";
    static final String ROAD = "weg";
    static final String LAMPS = "laternen";
    /** Bis hier gilt ein Bau als Nachbar */
    private static final int NEAR = 12;
    /** Alle so viele Schritte steht eine Laterne, abwechselnd links und rechts */
    private static final int LAMP_EVERY = 8;
    /** So weit rückt ein Bau ohne festen Bauplatz höchstens, sonst stünde er plötzlich ganz woanders */
    private static final int NUDGE = 12;
    private static final int ORNAMENT = 5;
    private static final int ORNAMENT_REACH = 52;
    private static final int ORNAMENT_TURNS = 48;
    /** Das Tor mit einem Stück Palisade auf jeder Seite */
    private static final int GATE_WIDTH = 15;
    private static final int GATE_DEPTH = 7;

    private final int bellX;
    private final int bellZ;
    private final Catalog catalog;
    TownPlan plan;
    private final Allotment allotment;
    /** null, solange das Gelände noch nie vermessen wurde */
    private Chart chart;
    /** Warum ein Bau gerade ruht */
    private final Map<Integer, String> why = new LinkedHashMap<>();
    /** Für diese Bauten gibt es auf der jetzigen Karte nichts, noch einmal zu suchen lohnt erst auf der nächsten */
    private final Set<Integer> hopeless = new HashSet<>();
    /** Plätze, auf denen sich erst beim Vermessen zeigte, dass es nicht geht. Steht nicht in der Datei: Nach einem Neustart ist vielleicht
     * alles weggeräumt */
    private final List<Area> spoilt = new ArrayList<>();
    /** Dasselbe für Wegstücke */
    private final Set<Integer> spoiltPaths = new HashSet<>();
    /** Nummern aller Bauten, die es gibt oder geben soll. null, solange noch niemand gefragt hat */
    private Set<Integer> wanted;
    /** Wird mitgezählt, damit eine alte Rechnung nichts Neues überschreibt */
    private int changes;

    Plots(int bellX, int bellZ, Catalog catalog, TownPlan plan, Allotment allotment) {
        this.bellX = bellX;
        this.bellZ = bellZ;
        this.catalog = catalog;
        this.plan = plan;
        this.allotment = allotment;
    }

    Plots copy() {
        Plots copy = new Plots(bellX, bellZ, catalog, plan, allotment.copy());
        copy.chart = chart;
        copy.spoilt.addAll(spoilt);
        copy.spoiltPaths.addAll(spoiltPaths);
        copy.wanted = wanted == null ? null : Set.copyOf(wanted);
        return copy;
    }

    int changes() {
        return changes;
    }

    Map<Integer, String> why() {
        return Map.copyOf(why);
    }

    Allotment allotment() {
        return allotment;
    }

    Optional<Chart> chart() {
        return Optional.ofNullable(chart);
    }

    /**
     * Ab jetzt gilt diese Karte. Legt dabei die Wege fest, die der Ort schon braucht.
     *
     * @return es sind Wege dazugekommen, die Karte muss also noch einmal gezeichnet werden
     */
    boolean use(Chart chart) {
        this.chart = chart;
        hopeless.clear();
        Set<String> approaches = new HashSet<>();
        allotment.fits.values().forEach(fit -> approaches.addAll(List.of(Chart.approachId(fit), Chart.forecourtId(fit))));
        int before = changes;
        for (Piece piece : chart.drafted()) {
            if (piece.isApproach() ? approaches.contains(piece.line()) : piece.phase() == 0 || allotment.opened.contains(piece.line())) {
                Piece laid = allotment.lay(piece);
                allotment.parcels.put(laid.number(), parcel(laid.number(), laid));
                if (laid.cells().stream().allMatch(cell -> RoadPlan.isThere(cell, chart.field()))) {
                    allotment.there.add(laid.number());
                }
                changes++;
            }
        }
        return changes > before;
    }

    /** Die Ziele des Regelwerks und dazu die ausgetretenen Wege. Was gepflastert wird, ist keiner mehr. */
    List<Goal> withPaths(List<Goal> goals) {
        wanted = goals.stream().map(Goal::number).collect(Collectors.toSet());
        // Erst das Pflaster verteilen, sonst träte jemand an derselben Stelle noch einen Weg aus
        goals.stream().filter(goal -> goal.work().equals(ROAD) && !allotment.parcels.containsKey(goal.number())).forEach(this::parcel);
        List<Goal> all = new ArrayList<>(goals);
        for (Piece piece : allotment.paths) {
            if (!allotment.paved.containsKey(piece.number()) && !allotment.there.contains(piece.number()) && !spoiltPaths.contains(piece.number())) {
                Tile middle = piece.middle().get(piece.middle().size() / 2);
                all.add(new Goal(piece.number(), PATH, 0, middle.x() - bellX, middle.z() - bellZ, 1, false, 0, 0));
            }
        }
        return all;
    }

    // --------------------------------------------------------------- Bauplätze

    Optional<Parcel> parcel(Goal goal) {
        Parcel parcel = allotment.parcels.get(goal.number());
        if (parcel == null) {
            if (chart == null) {
                return refuse(goal, "Das Gelände ist noch nicht vermessen");
            }
            parcel = assign(goal).orElse(null);
            if (parcel == null) {
                return Optional.empty();
            }
            allotment.parcels.put(goal.number(), parcel);
            changes++;
        }
        boolean building = goal.underway() || goal.number() >= Allotment.FIRST_PATH;
        if (building && chart != null && isTaken(goal.number(), parcel)) {
            return refuse(goal, "Hier wohnt jetzt jemand");
        }
        why.remove(goal.number());
        return Optional.of(parcel);
    }

    List<Area> spoilt() {
        return List.copyOf(spoilt);
    }

    /** Nimmt den Platz dieses Baus zurück und bietet ihn niemandem mehr an. */
    void giveUp(int building) {
        Parcel parcel = allotment.parcels.get(building);
        if (parcel == null) {
            return;
        }
        Piece piece = piece(building).orElse(null);
        if (piece != null) {
            spoiltPaths.add(piece.number());
            allotment.paved.remove(piece.number());
        } else if (allotment.lamps.remove(building) == null) {
            spoilt.add(area(parcel));
        }
        if (building < Allotment.FIRST_PATH) {
            allotment.parcels.remove(building);
            allotment.fits.remove(building);
        }
        changes++;
    }

    /** Auf der Karte stehen Häuser von Spielern mit ihrem Abstand. */
    boolean isTaken(int building) {
        Parcel parcel = allotment.parcels.get(building);
        return parcel != null && chart != null && isTaken(building, parcel);
    }

    /** Felder, die ein Weg oder Laternen belegen, sonst leer. */
    boolean isWay(int building) {
        return !tiles(building).isEmpty();
    }

    private Optional<Parcel> refuse(Goal goal, String reason) {
        why.put(goal.number(), reason);
        return Optional.empty();
    }

    /** Auf der Karte ist jede Grenze schon eingetragen. Bei einem Weg zählen nur seine eigenen Felder, eine Fackel hält ihn nicht auf. */
    private boolean isTaken(int building, Parcel parcel) {
        Homes homes = chart.survey().homes();
        List<Tile> tiles = tiles(building);
        return tiles.isEmpty() ? homes.closed().any(area(parcel)) : tiles.stream().anyMatch(tile -> homes.around().get(tile.x(), tile.z()));
    }

    private List<Tile> tiles(int building) {
        Piece piece = piece(building).orElse(null);
        return piece == null ? allotment.lamps.getOrDefault(building, List.of()) : piece.cells();
    }

    /** Das Wegstück zu einem Bau, egal ob ausgetreten oder gepflastert. */
    Optional<Piece> piece(int building) {
        if (building >= Allotment.FIRST_PATH) {
            return Optional.ofNullable(allotment.path(building));
        }
        return allotment.paved.entrySet().stream().filter(entry -> entry.getValue() == building).findFirst()
            .map(entry -> allotment.path(entry.getKey()));
    }

    private Optional<Parcel> assign(Goal goal) {
        Work work = catalog.find(goal.work()).orElse(null);
        if (work == null) {
            return refuse(goal, "Diesen Bau kennt hier niemand");
        }
        if (work.staked() && goal.lot() == 0) {
            // Ein Stück Kai oder Wall irgendwo auf der Wiese wäre Unsinn
            return refuse(goal, "Dafür sieht der Stadtplan keine Stelle vor");
        }
        return switch (work.craft()) {
            case WEG -> pave(goal);
            case LATERNEN -> light(goal);
            case SCHMUCK -> goal.lot() > 0 ? planned(goal) : ornament(goal);
            case MAUER -> goal.lot() > 0 ? planned(goal) : gate(goal);
            default -> goal.lot() > 0 ? planned(goal) : found(goal, work);
        };
    }

    private Optional<Parcel> planned(Goal goal) {
        Fit fit = chart.fit(goal.lot()).or(() -> inherited(goal)).orElse(null);
        if (fit == null || !fit.works()) {
            return refuse(goal, fit == null ? "Diesen Bauplatz kennt der Plan nicht" : fit.why());
        }
        if (isSpoilt(fit.area())) {
            return refuse(goal, "Hier ging es schon einmal nicht");
        }
        return Optional.of(settle(goal, fit));
    }

    /** Ein abgesagter Bau gibt seinen Platz an den nächsten weiter, der dort hinsoll. */
    private Optional<Fit> inherited(Goal goal) {
        Integer before = allotment.fits.entrySet().stream().filter(entry -> entry.getValue().lot() == goal.lot()).map(Map.Entry::getKey)
            .findFirst().orElse(null);
        if (before == null || wanted == null || wanted.contains(before)) {
            return Optional.empty();
        }
        allotment.parcels.remove(before);
        return Optional.of(allotment.fits.remove(before));
    }

    /** Die Rechnung kennt das Gelände nur grob. Steht an der gewünschten Stelle ein Stein im Weg, rückt der Bau ein paar Schritte weiter. */
    private Optional<Parcel> found(Goal goal, Work work) {
        if (hopeless.contains(goal.number())) {
            return Optional.empty();
        }
        String first = "";
        // Ein Steg muss genau am Ufer bleiben
        int reach = work.craft() == Craft.STEG ? 0 : NUDGE;
        for (int ring = 0; ring <= reach; ring += 2) {
            for (int dx = -ring; dx <= ring; dx += 2) {
                for (int dz = -ring; dz <= ring; dz += Math.abs(dx) == ring ? 2 : 2 * ring) {
                    Area area = square(bellX + goal.x() + dx, bellZ + goal.z() + dz, Math.max(1, work.size()));
                    String reason = ring > 0 && (isGiven(area) || isReserved(area)) ? "Hier baut der Ort schon"
                        : isSpoilt(area) ? "Hier ging es schon einmal nicht" : chart.obstacle(area, work.craft() == Craft.STEG);
                    Optional<Fit> fit = reason.isEmpty() ? chart.free(area) : Optional.empty();
                    if (fit.isPresent()) {
                        return Optional.of(settle(goal, fit.get()));
                    }
                    first = !first.isEmpty() ? first : reason.isEmpty() ? "Kein Weg zur Tür" : reason;
                }
            }
        }
        hopeless.add(goal.number());
        return refuse(goal, first);
    }

    /** Die Karte weiß es erst nach dem nächsten Zeichnen. */
    private boolean isSpoilt(Area area) {
        return spoilt.stream().anyMatch(area::meets);
    }

    /** Der Plan hält hier Platz für einen Garten oder Park frei. */
    private boolean isReserved(Area area) {
        return chart.survey().layout().reserved().stream().anyMatch(area::meets);
    }

    private Parcel settle(Goal goal, Fit fit) {
        allotment.opened.addAll(chart.streets(fit));
        allotment.fits.put(goal.number(), fit);
        boolean staked = chart.isStaked(fit.lot());
        return parcel(goal.number(), fit.area(), fit.side(), fit.floor(), fit.garden(), staked ? chart.ways(fit.area()) : List.of(),
            staked ? List.of() : chart.curb(fit));
    }

    private static Area square(int x, int z, int size) {
        return Area.of(x - size / 2, z - size / 2, size, size);
    }

    static Area area(Parcel parcel) {
        return new Area(parcel.minX(), parcel.minZ(), parcel.maxX(), parcel.maxZ());
    }

    private Parcel parcel(int building, Area area, Side side, int floor) {
        return parcel(building, area, side, floor, Garden.NONE, List.of(), List.of());
    }

    private Parcel parcel(int building, Area area, Side side, int floor, Garden garden, List<Parcel.Way> ways, List<Integer> curb) {
        List<Integer> neighbours = allotment.fits.entrySet().stream()
            .filter(other -> other.getKey() != building && other.getValue().area().meets(area.grown(NEAR))).map(Map.Entry::getKey).sorted().toList();
        return new Parcel(building, area.minX() + area.width() / 2, area.minZ() + area.depth() / 2, area.width(), area.depth(), side, floor,
            neighbours, garden, ways, curb);
    }

    // -------------------------------------------------------- Wege und Laternen

    private Parcel parcel(int building, Piece piece) {
        return parcel(building, around(piece.cells()), Side.SOUTH, piece.middle().get(piece.middle().size() / 2).y());
    }

    private static Area around(Collection<Tile> tiles) {
        return new Area(tiles.stream().mapToInt(Tile::x).min().orElseThrow(), tiles.stream().mapToInt(Tile::z).min().orElseThrow(),
            tiles.stream().mapToInt(Tile::x).max().orElseThrow(), tiles.stream().mapToInt(Tile::z).max().orElseThrow());
    }

    /** Die Wegstücke in der Reihenfolge, in der sie dran sind: was der Entwurf nennt, der Platz, dann was am längsten da ist. */
    private List<Piece> inOrder(String work) {
        List<String> named = plan.intents().stream().filter(intent -> intent.work().equals(work)).flatMap(intent -> intent.where().stream())
            .distinct().toList();
        // Der Vorplatz gehört zum Haus, auf ihm wird weder gepflastert noch stehen dort Laternen
        return allotment.paths.stream().filter(piece -> !piece.isForecourt() && !spoiltPaths.contains(piece.number()))
            .filter(piece -> piece.cells().stream().noneMatch(cell -> chart.survey().homes().around().get(cell.x(), cell.z())))
            .sorted(Comparator.comparingInt((Piece piece) -> named.contains(piece.line()) ? named.indexOf(piece.line()) : named.size())
                .thenComparing(Piece::isApproach).thenComparingInt(Piece::phase).thenComparingInt(Piece::number)).toList();
    }

    private Optional<Parcel> pave(Goal goal) {
        Piece next = inOrder(ROAD).stream().filter(piece -> !allotment.paved.containsKey(piece.number())).findFirst().orElse(null);
        if (next == null) {
            return refuse(goal, "Alle Wege sind schon gepflastert");
        }
        allotment.paved.put(next.number(), goal.number());
        return Optional.of(parcel(goal.number(), next));
    }

    private Optional<Parcel> light(Goal goal) {
        for (Piece piece : inOrder(LAMPS)) {
            if (allotment.lit.contains(piece.number())) {
                continue;
            }
            List<Tile> posts = posts(piece);
            if (posts.size() >= 2 || piece.line().equals(Chart.SQUARE_ID) && !posts.isEmpty()) {
                allotment.lit.add(piece.number());
                allotment.lamps.put(goal.number(), posts);
                return Optional.of(parcel(goal.number(), around(posts), Side.SOUTH, posts.getFirst().y()));
            }
        }
        return refuse(goal, "An jedem Weg stehen schon Laternen");
    }

    /** Stellen neben dem Weg, abwechselnd auf beiden Seiten. */
    private List<Tile> posts(Piece piece) {
        List<Tile> posts = new ArrayList<>();
        List<Tile> middle = piece.middle();
        if (middle.size() == 1) {
            int beside = piece.width() / 2 + 1;
            for (Side side : Side.values()) {
                post(middle.getFirst(), side.dx * beside + side.dz * 2, side.dz * beside - side.dx * 2).ifPresent(posts::add);
            }
            return posts;
        }
        for (int i = Math.min(LAMP_EVERY / 2, middle.size() / 2); i < middle.size(); i += LAMP_EVERY) {
            Tile from = middle.get(Math.max(0, i - 2));
            Tile to = middle.get(Math.min(middle.size() - 1, i + 2));
            boolean alongX = Math.abs(to.x() - from.x()) >= Math.abs(to.z() - from.z());
            int turn = posts.size() % 2 == 0 ? 1 : -1;
            for (int sign : new int[] {turn, -turn}) {
                // Bei schrägen Wegen liegt der Rand weiter außen
                Optional<Tile> post = Optional.empty();
                for (int beside = piece.width() / 2 + 1; beside <= piece.width() / 2 + 3 && post.isEmpty(); beside++) {
                    post = post(middle.get(i), alongX ? 0 : sign * beside, alongX ? sign * beside : 0);
                }
                if (post.isPresent()) {
                    posts.add(post.get());
                    break;
                }
            }
        }
        return posts;
    }

    private Optional<Tile> post(Tile way, int dx, int dz) {
        int x = way.x() + dx;
        int z = way.z() + dz;
        Field field = chart.field();
        boolean free = field.knows(x, z) && !chart.closed().get(x, z) && !chart.isPlanned(new Area(x, z, x, z)) && !chart.isWay(x, z) && !field.built(x, z)
            && !field.wet(x, z) && Math.abs(field.ground(x, z) - way.y()) <= 1 && !isGiven(new Area(x, z, x, z));
        return free ? Optional.of(new Tile(x, field.ground(x, z), z)) : Optional.empty();
    }

    // -------------------------------------------------------- Schmuck und Tore

    /** Ein Fleck in der Nähe der Glocke, neben den Wegen. */
    private Optional<Parcel> ornament(Goal goal) {
        for (int ring = Chart.SQUARE + ORNAMENT / 2 + 1; ring <= ORNAMENT_REACH; ring++) {
            for (int turn = 0; turn < ORNAMENT_TURNS; turn++) {
                double angle = 2 * Math.PI * turn / ORNAMENT_TURNS;
                Area area = square(bellX + (int) Math.round(Math.cos(angle) * ring), bellZ + (int) Math.round(Math.sin(angle) * ring), ORNAMENT);
                if (chart.obstacle(area, false).isEmpty() && !chart.isPlanned(area) && !chart.crossesWay(area) && !isGiven(area)
                    && !isSpoilt(area) && chart.isEven(area)) {
                    int floor = chart.field().ground((area.minX() + area.maxX()) / 2, (area.minZ() + area.maxZ()) / 2);
                    return Optional.of(parcel(goal.number(), area, toBell(area), floor));
                }
            }
        }
        return refuse(goal, "Um die Glocke ist nichts mehr frei");
    }

    boolean isGiven(Area area) {
        return allotment.parcels.entrySet().stream().anyMatch(entry -> entry.getKey() < Allotment.FIRST_PATH
            && !allotment.paved.containsValue(entry.getKey()) && area(entry.getValue()).meets(area));
    }

    /** Das Tor steht über der Landstraße, wo sie den Ort verlässt. */
    private Optional<Parcel> gate(Goal goal) {
        for (Gate gate : chart.survey().layout().gates()) {
            Side side = toBell(square(gate.x(), gate.z(), GATE_DEPTH));
            boolean alongX = side.dx == 0;
            int width = alongX ? GATE_WIDTH : GATE_DEPTH;
            int depth = alongX ? GATE_DEPTH : GATE_WIDTH;
            Area area = Area.of(gate.x() - width / 2, gate.z() - depth / 2, width, depth);
            if (!isGiven(area) && !isSpoilt(area) && chart.obstacle(area, false).isEmpty()) {
                return Optional.of(parcel(goal.number(), area, side, chart.field().walk(gate.x(), gate.z())));
            }
        }
        return refuse(goal, "Kein Platz an den Landstraßen");
    }

    private Side toBell(Area area) {
        int dx = bellX - (area.minX() + area.maxX()) / 2;
        int dz = bellZ - (area.minZ() + area.maxZ()) / 2;
        return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Side.EAST : Side.WEST : dz > 0 ? Side.SOUTH : Side.NORTH;
    }
}
