package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Platzwahl. Häuser suchen Wege und Nachbarn, der Steg das Ufer, der Turm die Aussicht. */
public final class Sites {

    static final int REACH = 64;
    private static final int CANDIDATES = 24;
    private static final int TRIES = 240;
    private static final int SQUARE = 7;
    private static final int GAP = 4;
    private static final int STEEP = 3;
    private static final int APART = 8;
    private static final int NEVER = 99;

    /** Gewichte für Weg, Nachbarn, Zweck, Hang, Glocke, Aussicht. */
    private record Taste(double way, double neighbors, double purpose, double slope, double bell, double view) {

        double sum() {
            return way + Math.abs(neighbors) + purpose + slope + bell + view;
        }
    }

    private final Today today;
    private final Settlement place;
    private final Terrain terrain;

    Sites(Today today) {
        this.today = today;
        place = today.place;
        terrain = today.terrain;
    }

    /** Nur was die Platzsuche liest, ohne Bürger, Chronik und Lager. */
    public static Sites snapshot(Realm realm, Settlement place, Terrain terrain) {
        State state = new State();
        for (Settlement other : realm.state().places()) {
            Settlement copy = new Settlement(other.id(), other.uuid(), "", other.nature(), 0, 0);
            state.add(copy);
            for (Building building : other.buildings) {
                Building one = copy.found(building.number(), building.work(), building.stage(), building.x(), building.z(), 0);
                one.lot = building.lot;
                one.intents.addAll(building.intents);
                one.ruin = building.ruin;
                one.mended = building.mended;
            }
        }
        Settlement copy = state.find(place.id());
        copy.growth = place.growth;
        copy.rank = place.rank;
        copy.dropped.addAll(place.dropped);
        copy.plan = place.plan;
        copy.tracks = place.tracks.snapshot();
        place.underway().forEach(project -> copy.waiting.add(new Project(project.motion(), project.number(), 0, 0)));
        return new Sites(new Today(realm.state().lastDay(), new Realm(state, realm.catalog()), copy, terrain, null,
            false, false, Set.of(), Nudges.NONE, List.of()));
    }

    public boolean allows(Work work) {
        return work.fits(place);
    }

    public boolean current(TownPlan active) {
        return place.plan == active;
    }

    public Set<String> missing() {
        return Ranks.needed(today).stream().map(Craft::id).collect(Collectors.toUnmodifiableSet());
    }

    public boolean free(Lot lot) {
        return place.free(lot) && !closed(lot) && !new Intents(today).promised(lot);
    }

    /** Wie im Rat, danach muss die Vermessung den Vorschlag noch bestätigen. */
    public boolean fits(Intent intent, int number, Predicate<Goal> accepts) {
        Work work = today.realm.work(intent.work());
        List<Plot> choices = work.land() || work.staked() ? best(work, intent) : List.of(new Plot(0, 0, 0));
        return choices.stream().anyMatch(plot -> accepts.test(new Goal(number, work.id(), plot.lot(), plot.x(), plot.z(), 0, false, 1, 0)));
    }

    /** Die besten zwei Plätze, bester zuerst. Leer, wenn nirgends Platz ist. */
    List<Plot> best(Work work, Intent intent) {
        List<Plot> planned = planned(work, intent);
        return planned.isEmpty() && !work.staked() ? found(work) : planned;
    }

    /** Freie Bauplätze aus dem Stadtplan: zuerst der gewünschte Ort, dann der Ausweichort, dann was der Lage nach passt. */
    private List<Plot> planned(Work work, Intent intent) {
        if (place.plan.lots().isEmpty()) {
            return List.of();
        }
        Intents intents = new Intents(today);
        record Offer(Lot lot, int rank) {
        }
        return place.plan.lots().stream().filter(lot -> place.free(lot) && !closed(lot))
            .map(lot -> new Offer(lot, rank(lot, work, intent, intents))).filter(offer -> offer.rank() < NEVER)
            .sorted(Comparator.comparingInt(Offer::rank)
                .thenComparingDouble(offer -> -score(work, offer.lot().x(), offer.lot().z())).thenComparingInt(offer -> offer.lot().id()))
            .limit(2).map(offer -> new Plot(offer.lot().x(), offer.lot().z(),
                score(work, offer.lot().x(), offer.lot().z()) - offer.rank() / 10.0, offer.lot().id())).toList();
    }

    private int rank(Lot lot, Work work, Intent intent, Intents intents) {
        if (intent != null && lot.intent().equals(intent.id())) {
            return 0;
        }
        if (work.staked() || lot.spot() == Spot.ANLAGE || intents.promised(lot) || !wide(lot, work)) {
            return NEVER;
        }
        for (int i = 0; intent != null && i < intent.where().size(); i++) {
            if (lot.near().contains(intent.where().get(i))) {
                return 1 + i;
            }
        }
        // Die besten Ecken hebt der Ort für etwas Besonderes auf
        if (lot.kept()) {
            return work.craft() == Craft.BESONDERES && lot.spot() == work.spot() ? 4 : NEVER;
        }
        boolean shore = work.craft() == Craft.STEG;
        return shore ? NEVER : lot.spot() == work.spot() ? 3 : 5;
    }

    /** Ein Haus nimmt fast jeden Zuschnitt, alles andere braucht seine Fläche. */
    private static boolean wide(Lot lot, Work work) {
        int narrow = Math.min(lot.width(), lot.depth());
        return work.craft() == Craft.HAUS || work.craft() == Craft.GEWERBE ? narrow >= 6 : narrow >= work.size() - 1;
    }

    /** Hier wohnt inzwischen jemand, oder das Gebiet ist gesperrt. */
    private boolean closed(Lot lot) {
        for (int dx : new int[] {-lot.width() / 2, 0, lot.width() / 2}) {
            for (int dz : new int[] {-lot.depth() / 2, 0, lot.depth() / 2}) {
                if (terrain.closed(lot.x() + dx, lot.z() + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Ohne Plan, oder wenn dort nichts mehr passt, sucht der Ort selbst rund um seine Häuser. */
    private List<Plot> found(Work work) {
        List<Plot> plots = new ArrayList<>();
        Luck luck = today.luck;
        for (int i = 0; i < TRIES && plots.size() < CANDIDATES; i++) {
            String roll = "platz" + work.id() + i;
            int anchor = (int) (luck.roll(roll) * (place.buildings.size() + 1));
            Building near = anchor == 0 ? null : place.buildings.get(anchor - 1);
            double angle = 2 * Math.PI * luck.roll(roll + "w");
            double far = work.size() / 2.0 + 6 + 14 * luck.roll(roll + "r") * (work.craft() == Craft.HAUS ? 0.7 : 1);
            int x = (int) Math.round((near == null ? 0 : near.x()) + Math.cos(angle) * far);
            int z = (int) Math.round((near == null ? 0 : near.z()) + Math.sin(angle) * far);
            if (allowed(work, x, z)) {
                plots.add(new Plot(x, z, score(work, x, z)));
            }
        }
        plots.sort(Comparator.comparingDouble(Plot::score).reversed());
        List<Plot> best = new ArrayList<>();
        for (Plot plot : plots) {
            if (best.isEmpty() || best.size() < 2
                && Math.hypot(plot.x() - best.getFirst().x(), plot.z() - best.getFirst().z()) >= APART) {
                best.add(plot);
            }
        }
        return best;
    }

    private boolean allowed(Work work, int x, int z) {
        int half = work.size() / 2;
        if (Math.max(Math.abs(x), Math.abs(z)) < SQUARE + half
            || Math.max(Math.abs(x), Math.abs(z)) + half > place.reach()) {
            return false;
        }
        if (place.plan.lots().stream().anyMatch(lot -> lot.meets(x, z, work.size() + 2, work.size() + 2))) {
            return false;
        }
        for (Project begun : place.underway()) {
            Plot plot = begun.motion().plot();
            int apart = half + today.realm.work(begun.work()).size() / 2 + GAP;
            if (plot != null && Math.abs(plot.x() - x) < apart && Math.abs(plot.z() - z) < apart) {
                return false;
            }
        }
        for (Building building : place.buildings) {
            Work other = today.realm.work(building);
            int apart = half + other.size() / 2 + GAP;
            if (other.land() && Math.abs(building.x() - x) < apart && Math.abs(building.z() - z) < apart) {
                return false;
            }
        }
        boolean shore = work.craft() == Craft.STEG;
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int dx = -half; dx <= half; dx += Math.max(1, half)) {
            for (int dz = -half; dz <= half; dz += Math.max(1, half)) {
                if (!open(x + dx, z + dz) || !shore && terrain.ground(x + dx, z + dz) == Terrain.Ground.WASSER) {
                    return false;
                }
                low = Math.min(low, terrain.height(x + dx, z + dz));
                high = Math.max(high, terrain.height(x + dx, z + dz));
            }
        }
        return high - low <= (work.craft() == Craft.STOLLEN || work.craft() == Craft.STEINBRUCH ? 2 * STEEP : STEEP);
    }

    /** Frei und nicht für eine Straße oder einen Garten vorgesehen. */
    private boolean open(int x, int z) {
        return !terrain.closed(x, z) && !terrain.kept(x, z);
    }

    private double score(Work work, int x, int z) {
        Taste taste = taste(work.craft());
        double way = way(x, z);
        double neighbors = Math.min(1, place.buildings.stream().filter(building -> building.distance(x, z) < 22).count() / 3.0);
        double bell = 1 - Math.hypot(x, z) / REACH;
        double slope = 1 - Math.abs(terrain.height(x + 4, z) - terrain.height(x - 4, z)) / (double) STEEP;
        double view = Math.clamp((terrain.height(x, z) - terrain.height(0, 0)) / 8.0, -1, 1);
        return (taste.way * way + taste.neighbors * neighbors + taste.purpose * purpose(work.craft(), x, z)
            + taste.slope * slope + taste.bell * bell + taste.view * view) / taste.sum();
    }

    private double way(int x, int z) {
        for (int r = 1; r <= 9; r += 2) {
            for (int dx = -r; dx <= r; dx += 2) {
                for (int dz = -r; dz <= r; dz += 2) {
                    if (place.tracks.at(x + dx, z + dz) != Tracks.Path.WIESE) {
                        return 1 - r / 10.0;
                    }
                }
            }
        }
        return -0.3;
    }

    private double purpose(Craft craft, int x, int z) {
        Terrain.Ground wanted = switch (craft) {
            case STEG -> Terrain.Ground.WASSER;
            case STEINBRUCH -> Terrain.Ground.FELS;
            case STOLLEN -> Terrain.Ground.ERZ;
            case HOLZPLATZ -> Terrain.Ground.WALD;
            default -> Terrain.Ground.WIESE;
        };
        for (int d = 0; d <= 12; d += 4) {
            if (terrain.ground(x + d, z) == wanted || terrain.ground(x - d, z) == wanted || terrain.ground(x, z + d) == wanted
                || terrain.ground(x, z - d) == wanted) {
                return 1 - d / 12.0;
            }
        }
        return -1;
    }

    private static Taste taste(Craft craft) {
        return switch (craft) {
            case HAUS -> new Taste(3, 3, 1, 2, 2, 1);
            case BACKHAUS, STUBE, MARKT, BRUNNEN, LAGER, BESONDERES -> new Taste(3, 1, 1, 2, 4, 0);
            case SCHMIEDE -> new Taste(3, -1, 1, 2, 1, 0);
            case WACHTURM, WAHRZEICHEN -> new Taste(1, 0, 1, 1, 0, 5);
            default -> new Taste(2, 0, 5, 1, 0, 0);
        };
    }

    /** Der nächste Nachbar, der den Baulärm abbekommt, 0 wenn keiner nah genug wohnt. */
    static int neighbor(Settlement place, Realm realm, int x, int z) {
        return place.buildings.stream().filter(building -> realm.work(building).craft() == Craft.HAUS)
            .filter(building -> building.distance(x, z) <= Numbers.NEIGHBOR + 4)
            .min(Comparator.comparingDouble(building -> building.distance(x, z))).map(Building::number).orElse(0);
    }
}
