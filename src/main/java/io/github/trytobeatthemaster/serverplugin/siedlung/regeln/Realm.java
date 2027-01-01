package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Alle Orte zusammen. {@link #day} rechnet einen Dorftag, für nahe und ferne Orte gleich und ohne auf irgendetwas zu
 * warten.
 */
public final class Realm {

    /** So viele dürfen vorerst im Lager schlafen, wenn sie aus Ärger umziehen */
    private static final int CROWDING = 2;
    private static final int REMEMBERED_FRAMES = 80;
    private static final int COOLS_EVERY = 6;

    private final State state;
    private Catalog catalog;
    /** Offene Fragen und Antworten sind flüchtig: Fehlen sie, gilt die Antwort nach Regeln */
    private final Map<String, Question> questions = new LinkedHashMap<>();
    private final Map<String, String> answers = new HashMap<>();
    private Set<String> names;

    public Realm(State state, Catalog catalog) {
        this.state = state;
        this.catalog = catalog;
    }

    public State state() {
        return state;
    }

    public Catalog catalog() {
        return catalog;
    }

    /** Neue Bauanleitungen gelten ab dem nächsten Rat. */
    public void setCatalog(Catalog catalog) {
        this.catalog = catalog;
    }

    // --------------------------------------------------------------------- Tag

    /** Rechnet einen Dorftag. Ein schon gerechneter Tag ändert nichts. */
    public List<Change> day(int day, Outside outside, Nudges nudges) {
        if (day <= state.lastDay) {
            return List.of();
        }
        state.lastDay = day;
        names = null;
        List<Change> changes = new ArrayList<>();
        Map<String, Today> days = new LinkedHashMap<>();
        for (Settlement place : state.places) {
            days.put(place.id(), new Today(day, this, place, outside, nudges, changes));
        }
        new Door(this).receive(nudges, days::get);
        days.values().forEach(Realm::live);
        cool(day);
        questions.values().removeIf(question -> question.until() < day);
        answers.keySet().retainAll(new HashSet<>(recent(day)));
        return changes;
    }

    private List<String> recent(int day) {
        return answers.keySet().stream().filter(id -> day - Integer.parseInt(id.split(":")[1]) <= Numbers.EVENING).toList();
    }

    private static void live(Today today) {
        Settlement place = today.place;
        today.peopleChanged();
        if (today.visited) {
            place.unseen = 0;
        }
        int room = place.buildings.stream().mapToInt(building -> today.gives(building).room()).sum();
        place.store.enlarge(room);
        if (today.adults().isEmpty()) {
            new Comings(today).rescue();
            return;
        }
        if (place.foodDays() < 1) {
            today.realm.counters().add(Counters.What.SUPPENTAGE);
        }
        int steps = place.steps();
        place.nextProject();
        new Jobs(today).run();
        boolean feast = Feast.run(today);
        Construction construction = new Construction(today);
        if (!feast) {
            construction.callCrew();
        }
        new Workday(today).run();
        new Evening(today).run();
        construction.run();
        Quarrels.heal(today);
        new Trade(today).run();
        construction.fetchMore();
        for (int step = 0; step < steps; step++) {
            new Council(today).run();
        }
        Principles.run(today);
        new Strands(today).run();
        new Comings(today).run();
        Ranks.run(today);
        paths(today);
        new Patterns(today).quiet();
        if (place.wanted != null && place.wanted.until() < today.day) {
            place.wanted = null;
        }
    }

    private static void paths(Today today) {
        Settlement place = today.place;
        for (Citizen citizen : place.citizens()) {
            Building home = place.building(citizen.home).orElse(null);
            if (home == null) {
                continue;
            }
            place.tracks.walk(home.x(), home.z(), 0, 0, 1);
            place.building(citizen.workplace)
                .ifPresent(work -> place.tracks.walk(home.x(), home.z(), work.x(), work.z(), 2));
        }
        int paved = place.tracks.settle(today.day, today.terrain, place.store.get(Good.STEIN) >= 12);
        today.take(Good.STEIN, (paved + 1) / 2, "Pflaster");
    }

    // ----------------------------------------------------------------- Nachbarn

    Settlement find(String id) {
        return state.places.stream().filter(place -> place.id().equals(id)).findFirst().orElse(null);
    }

    List<Settlement> others(Settlement place) {
        return state.places.stream().filter(other -> other != place && other.heads() > 0).toList();
    }

    Route route(Settlement one, Settlement other) {
        for (Route route : state.routes) {
            if (route.joins(one.id(), other.id())) {
                return route;
            }
        }
        Route route = new Route(one.id(), other.id());
        state.routes.add(route);
        return route;
    }

    public double relation(Settlement one, Settlement other) {
        return route(one, other).relation;
    }

    void befriend(Settlement one, Settlement other, double change) {
        Route route = route(one, other);
        route.relation = Math.clamp(route.relation + change, -100, 100);
    }

    /** Ein Nachbar, mit dem man am meisten zu tun hat. null, wenn der Ort allein ist. */
    Settlement nearest(Settlement place, Luck luck) {
        Settlement best = null;
        double most = -1;
        for (Settlement other : others(place)) {
            double much = route(place, other).journeys + luck.roll("nachbar" + other.id());
            if (much > most) {
                most = much;
                best = other;
            }
        }
        return best;
    }

    /** Wer oft geht, baut den Weg aus. */
    void travelled(Today today, Settlement other, UUID who) {
        Route route = route(today.place, other);
        route.journeys++;
        if (route.stage < Route.MOST && route.journeys >= Route.JOURNEYS_PER_STAGE * (route.stage + 1) * (route.stage + 1)) {
            route.stage++;
            today.narrator.about(who, null).with("ziel", other.name()).with("zahl", route.journeys)
                .write(false, "strecke." + route.stage);
        }
    }

    private void cool(int day) {
        if (day % COOLS_EVERY == 0) {
            for (Route route : state.routes) {
                route.relation -= Math.signum(route.relation) * Math.min(1, Math.abs(route.relation));
            }
        }
    }

    boolean toll(Settlement one, Settlement other) {
        return one.principles.contains("zoll") || other.principles.contains("zoll");
    }

    boolean owes(Settlement debtor, Settlement creditor) {
        return state.debts.contains(debtor.id() + ">" + creditor.id());
    }

    void settleDebt(Settlement helper, Settlement helped, boolean repaid) {
        if (repaid) {
            state.debts.remove(helper.id() + ">" + helped.id());
        } else {
            state.debts.add(helped.id() + ">" + helper.id());
        }
    }

    /** Wohin jemand ziehen würde: zuerst, wo er jemanden mag. null, wenn nirgends ein Bett frei ist. */
    Settlement refuge(Today today, UUID who, boolean needsBed) {
        int family = 1 + children(today.place, today.folk, who).size();
        Settlement best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (Settlement other : others(today.place)) {
            int beds = other.buildings.stream().mapToInt(building -> gives(other, building).beds()).sum();
            if (beds + (needsBed ? 0 : CROWDING) <= other.heads()
                || other.heads() + family > other.rank.people(other.id().equals(state.chosen))) {
                continue;
            }
            double liked = other.citizens().stream().mapToDouble(citizen -> today.bond(who, citizen.id())).max().orElse(0)
                + relation(today.place, other) / 10;
            if (liked > most) {
                most = liked;
                best = other;
            }
        }
        return best;
    }

    /** Kinder, die mit umziehen. */
    List<Mind> children(Settlement place, Folk folk, UUID parent) {
        return place.citizens().stream().map(citizen -> folk.mind(citizen.id())).filter(Objects::nonNull)
            .filter(mind -> !mind.adult() && (parent.equals(mind.mother())
                || parent.equals(mind.father()) && place.citizen(mind.mother()).isEmpty())).toList();
    }

    int sites() {
        return (int) state.places.stream().filter(place -> place.project != null && place.project.phase == Project.Phase.BAU)
            .count();
    }

    // ----------------------------------------------------------------- Bauwerke

    long count(Work work) {
        return state.places.stream().flatMap(place -> place.buildings.stream())
            .filter(building -> building.work().equals(work.id())).count();
    }

    /** Verschwindet eine Bauanleitung, bleibt das Haus stehen und tut vorerst nichts. */
    Work work(Building building) {
        return work(building.work());
    }

    Work work(String id) {
        return catalog.find(id).orElseGet(() -> Work.of(id.matches("[a-z0-9_]{1,40}") ? id : "unbekannt", Craft.BESONDERES, 9,
            new Stage(Noun.of("das alte Haus/alten Haus"), new Cost(0, 0, 0, 0), Gives.NOTHING, Rank.WEILER)));
    }

    /** Was das Bauwerk an diesem Ort wirklich hergibt. */
    Gives gives(Settlement place, Building building) {
        if (building.ruin) {
            return Gives.NOTHING;
        }
        Work work = work(building);
        Gives gives = work.stage(building.stage()).gives();
        return work.craft() == Craft.HAUS && place.growth != Growth.RUHIG ? gives.beds(place.growth.beds(gives.beds())) : gives;
    }

    Cost cost(Settlement place, Motion motion) {
        Cost cost = work(motion.work()).stage(motion.stage()).cost();
        return mends(place, motion) ? Growth.mended(cost) : cost;
    }

    /** Es geht um ein verfallenes Haus, nicht um ein neues Stockwerk. */
    static boolean mends(Settlement place, Motion motion) {
        return motion.target() > 0 && place.building(motion.target()).filter(building -> building.ruin).isPresent();
    }

    /** Wie das Vorhaben heißt. */
    Noun noun(Settlement place, Motion motion) {
        return mends(place, motion) ? noun(place.building(motion.target()).orElseThrow())
            : work(motion.work()).stage(motion.stage()).noun();
    }

    public Noun noun(Building building) {
        return work(building).noun().with(building.name);
    }

    // ------------------------------------------------------------------- Fragen

    void ask(Question question, Nudges nudges) {
        questions.put(question.id(), question);
        try {
            nudges.asked(question);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            // Die Antwort nach Regeln steht schon fest
        }
    }

    Verdict choose(int day, Nudge.Choose choose) {
        Question question = questions.get(choose.question());
        if (question == null || question.until() < day) {
            return Verdict.no("Diese Frage ist nicht mehr offen");
        }
        if (!question.place().equals(choose.place()) || !question.allows(choose.option())) {
            return Verdict.no("Zur Wahl stehen nur die genannten Möglichkeiten");
        }
        if (answers.containsKey(question.id())) {
            return Verdict.no("Darauf gab es schon eine Antwort");
        }
        answers.put(question.id(), choose.option());
        return Verdict.yes("Gilt beim nächsten Schritt");
    }

    String answer(String question) {
        return answers.get(question);
    }

    // -------------------------------------------------------------------- Texte

    void used(String frame) {
        state.frames.add(frame);
        if (state.frames.size() > REMEMBERED_FRAMES) {
            state.frames.removeFirst();
        }
    }

    boolean usedLately(String frame) {
        return state.frames.contains(frame);
    }

    /** Alle Vornamen und Orte der Welt in Kleinbuchstaben. */
    Set<String> names(Folk folk) {
        if (names == null) {
            names = new HashSet<>();
            for (Settlement place : state.places) {
                names.add(place.name().toLowerCase(Locale.ROOT));
                place.citizens().stream().map(citizen -> folk.mind(citizen.id())).filter(Objects::nonNull)
                    .forEach(mind -> names.add(mind.name().toLowerCase(Locale.ROOT)));
            }
        }
        return names;
    }

    Counters counters() {
        return state.counters;
    }

    // --------------------------------------------------------- Abgleich mit der Welt

    /** Was in der Welt zu sehen sein soll: alles, was steht, und alles, was gerade entsteht. Leer, wenn es den Ort nicht gibt. */
    public List<Goal> goals(String id) {
        Settlement place = find(id);
        if (place == null) {
            return List.of();
        }
        Map<Integer, Goal> goals = new LinkedHashMap<>();
        for (Building building : place.buildings) {
            goals.put(building.number(), new Goal(building.number(), building.work(), building.lot, building.x(), building.z(),
                building.stage(), building.ruin, 0, 0));
        }
        for (Project project : place.underway()) {
            Motion motion = project.motion();
            boolean building = project.phase == Project.Phase.BAU;
            int total = Math.max(1, cost(place, motion).total());
            double share = building ? Math.clamp(1 - project.left / (double) total, 0, 1) : 0;
            Goal stands = goals.get(project.number());
            if (stands != null) {
                goals.put(stands.number(), stands.toward(stands.ruin() ? stands.stage() : motion.stage(), share));
            } else if (motion.newBuilding()) {
                Plot plot = motion.plot() == null ? new Plot(0, 0, 0) : motion.plot();
                goals.put(project.number(), new Goal(project.number(), motion.work(), plot.lot(), plot.x(), plot.z(), 0, false,
                    motion.stage(), share));
            }
        }
        return List.copyOf(goals.values());
    }

    /** Einmal am Tag: Weicht die Welt ab, gilt die Welt. */
    public void reconcile(String id, Collection<UUID> living, Collection<Integer> standing, int day) {
        Settlement place = find(id);
        if (place == null) {
            return;
        }
        for (Citizen citizen : place.citizens()) {
            if (!living.contains(citizen.id())) {
                place.leave(citizen.id());
            }
        }
        living.forEach(known -> place.join(known, day));
        place.buildings.removeIf(building -> !standing.contains(building.number()));
        if (place.project != null && place.project.motion().target() > 0
            && !standing.contains(place.project.motion().target())) {
            place.project = null;
        }
        place.waiting.removeIf(project -> project.motion().target() > 0 && !standing.contains(project.motion().target()));
    }
}
