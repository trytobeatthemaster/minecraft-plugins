package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Zustand eines Orts, so wie er gespeichert wird. Alles Übrige wird daraus gerechnet. */
public final class Settlement {

    public static final int NORMAL_PACE = 100;
    /** Schneller käme kein Bautrupp mehr hinterher */
    public static final int FASTEST_PACE = 300;

    /** Zeitlich begrenzte Verschiebung durch die Spielleitung. */
    record Weight(Lack lack, double factor, int until) {
    }

    /** Vorschlag oder Anordnung, die auf den nächsten Rat wartet. */
    record Wanted(String work, String why, int until, boolean ordered) {
    }

    private String id;
    private UUID uuid;
    String name;
    private String nature;
    private int founded;
    Rank rank = Rank.WEILER;
    Store store = new Store();
    private Map<UUID, Citizen> citizens = new LinkedHashMap<>();
    List<Building> buildings = new ArrayList<>();
    private int nextNumber = 1;

    Project project;
    /** Beschlossen oder angefangen, wartet auf den Bautrupp */
    List<Project> waiting = new ArrayList<>();
    Growth growth = Growth.RUHIG;
    /** Wie schnell der Ort wächst, in Prozent, siehe {@link #setPace} */
    private int pace = NORMAL_PACE;
    /** Angefangene Hundertstel daraus, je Zweck. Ohne sie täten 110 Prozent nichts */
    private Map<String, Integer> rests = new LinkedHashMap<>();
    /** Vorhaben und Bauplätze aus dem Stadtentwurf */
    TownPlan plan = TownPlan.NONE;
    /** Vom Rat gestrichene Vorhaben */
    Set<String> dropped = new LinkedHashSet<>();
    /** Kennungen aus dem Katalog, die hier nie entstehen sollen */
    Set<String> without = new LinkedHashSet<>();
    List<Motion> agenda = new ArrayList<>();
    int agendaDay;
    int nextCouncil;
    int lastFinished;
    /** Zuletzt stand ein Bau da, wo vorher keiner war */
    int lastNew;
    /** Worauf der letzte Bau lange warten musste, null wenn auf nichts */
    Good missed;
    List<String> history = new ArrayList<>();
    List<Refusal> refusals = new ArrayList<>();
    Weight weight;
    Wanted wanted;
    int lastOrder = -99;
    int lastProposal = -99;
    /** Texte von außen am Tag {@code wordsDay} */
    int wordCount;
    int wordsDay = -99;
    /** Wünsche der Spieler für den nächsten Rat */
    Map<UUID, Lack> wishes = new LinkedHashMap<>();
    Map<UUID, Integer> words = new LinkedHashMap<>();
    boolean pegsPulled;

    List<Feud> feuds = new ArrayList<>();
    List<Trace> traces = new ArrayList<>();
    Tale tale;
    int lastTale = -Numbers.STRAND_EVERY;
    int lastSetback = -99;
    /** Letzter Tag je Faden */
    Map<String, Integer> told = new LinkedHashMap<>();
    Map<String, Integer> toldTimes = new LinkedHashMap<>();
    /** So oft stand eine Art von Grund schon am Aushang */
    Map<String, Integer> saidTimes = new LinkedHashMap<>();
    Set<String> principles = new LinkedHashSet<>();
    int lastPrinciple = -99;
    Map<String, Integer> mottos = new LinkedHashMap<>();
    List<String> customs = new ArrayList<>();
    int feastDay;
    int lastFeast = -99;
    String cat = "";
    String goat = "";

    int lastGuest = -99;
    int lastLeaver = -99;
    int lastTrade = -99;
    int lastMediated = -99;
    int soup;
    /** Fertige Bauten, seit zuletzt jemand hier war */
    int unseen;
    int quietSince;
    Tracks tracks = new Tracks();
    Annals annals = new Annals();

    @SuppressWarnings("unused")
    private Settlement() {
    }

    public Settlement(String id, UUID uuid, String name, Nature nature, int day, int feastDay) {
        this.id = id;
        this.uuid = uuid;
        this.name = name;
        this.nature = nature.id();
        this.founded = day;
        this.feastDay = feastDay;
        quietSince = day;
    }

    public String id() {
        return id;
    }

    /** Zutat für den Zufall. */
    public UUID uuid() {
        return uuid;
    }

    public String name() {
        return name;
    }

    public Nature nature() {
        return Nature.find(nature);
    }

    public int founded() {
        return founded;
    }

    public Rank rank() {
        return rank;
    }

    public Store store() {
        return store;
    }

    public Collection<Citizen> citizens() {
        return List.copyOf(citizens.values());
    }

    public Optional<Citizen> citizen(UUID id) {
        return Optional.ofNullable(citizens.get(id));
    }

    public int heads() {
        return citizens.size();
    }

    public Citizen join(UUID id, int day) {
        return citizens.computeIfAbsent(id, unknown -> new Citizen(id, day));
    }

    Citizen leave(UUID id) {
        feuds.removeIf(feud -> feud.has(id));
        return citizens.remove(id);
    }

    void welcome(Citizen citizen) {
        citizens.put(citizen.id(), citizen);
    }

    public List<Building> buildings() {
        return List.copyOf(buildings);
    }

    public Building found(String work, int stage, int x, int z, int day) {
        return found(nextNumber++, work, stage, x, z, day);
    }

    Building found(int number, String work, int stage, int x, int z, int day) {
        Building building = new Building(number, work, x, z, day);
        while (building.stage() < stage) {
            building.raise();
        }
        buildings.add(building);
        return building;
    }

    /** Dasselbe auf einem Bauplatz des Stadtplans. */
    public Building found(String work, Plot plot, String intent, int day) {
        Building building = found(work, 1, plot.x(), plot.z(), day);
        building.lot = plot.lot();
        building.intents.add(intent);
        return building;
    }

    /** Der Startort: ein halb verlassener Ort, der schneller auflebt als andere. */
    public void awaken(TownPlan plan, Collection<String> without) {
        growth = Growth.STARTORT;
        this.plan = plan;
        this.without = new LinkedHashSet<>(without);
    }

    public TownPlan plan() {
        return plan;
    }

    /** Eine neue Fassung des Entwurfs, etwa mit einer neuen Gebäudeart. false, wenn sie nicht neuer ist als die alte. */
    public boolean replan(TownPlan next) {
        if (next.base() < plan.base() || next.base() == plan.base() && next.amendments() <= plan.amendments()) {
            return false;
        }
        restorePlan(next);
        return true;
    }

    /** Die gesicherte plan.json gilt auch nach Rückgriff auf die vorige Kopie. */
    public void restorePlan(TownPlan next) {
        Set<Integer> used = new LinkedHashSet<>();
        buildings.forEach(building -> used.add(building.lot));
        underway().forEach(project -> used.add(project.motion().plot() == null ? 0 : project.motion().plot().lot()));
        TownPlan before = plan;
        plan = before.replacedBy(next, begun(), used);
        // Ein ausgehängter Antrag darf kein inzwischen gestrichenes Vorhaben anfangen.
        if (agenda.stream().anyMatch(motion -> !motion.intent().isEmpty() && before.intents().stream()
            .anyMatch(intent -> intent.id().equals(motion.intent()) && !plan.intents().contains(intent)))) {
            agenda.clear();
            pegsPulled = false;
            words.clear();
        }
        dropped.removeIf(id -> plan.intents().stream().noneMatch(intent -> intent.id().equals(id)));
    }

    public Set<String> dropped() {
        return Set.copyOf(dropped);
    }

    /** Vorhaben, die schon stehen oder an denen gebaut wird. Daran ändert kein Nachtrag mehr etwas. */
    public Set<String> begun() {
        Set<String> begun = new LinkedHashSet<>();
        buildings.forEach(building -> begun.addAll(building.intents));
        underway().forEach(project -> begun.add(project.motion().intent()));
        return begun;
    }

    /** So weit um die Glocke wird gebaut. Liegt ein Bauplatz des Plans weiter draußen, zählt der Plan. */
    int reach() {
        return Math.max(growth.reach(), plan.lots().stream().mapToInt(Lot::reach).max().orElse(0));
    }

    /** Auf diesem Bauplatz steht nichts, und es ist auch nichts beschlossen. */
    boolean free(Lot lot) {
        return buildings.stream().noneMatch(building -> building.lot == lot.id())
            && underway().stream().noneMatch(begun -> begun.motion().plot() != null && begun.motion().plot().lot() == lot.id());
    }

    public int pace() {
        return pace;
    }

    /**
     * Wachstum in Prozent. 100 ist normal, 0 heißt: Es wird nichts Neues beschlossen und nichts weitergebaut, und niemand zieht zu. Der Alltag läuft
     * immer im selben Takt weiter: Essen, Heizen, Streit und Rückschläge hängen nicht daran.
     */
    public void setPace(int percent) {
        if (percent < 0 || percent > FASTEST_PACE) {
            throw new IllegalArgumentException("Wachstum geht von 0 bis " + FASTEST_PACE + " Prozent, gefunden: " + percent);
        }
        pace = percent;
    }

    public boolean grows() {
        return pace > 0;
    }

    /** So viel wird beim jetzigen Wachstum daraus. Was nicht aufgeht, zählt beim nächsten Mal mit. */
    int paced(String purpose, int amount) {
        return share(purpose, amount, pace);
    }

    /** Was ein schneller Ort davon zusätzlich bekommt. */
    int bonus(String purpose, int amount) {
        return pace <= NORMAL_PACE ? 0 : share(purpose, amount, pace - NORMAL_PACE);
    }

    /** So lange wartet ein Ort dieses Wachstums darauf, wofür ein gewöhnlicher so viele Tage braucht. */
    int patience(int days) {
        return pace == 0 ? Integer.MAX_VALUE : Math.ceilDiv(days * NORMAL_PACE, pace);
    }

    private int share(String purpose, int amount, int percent) {
        int hundredths = amount * percent + rests.getOrDefault(purpose, 0);
        if (hundredths % 100 == 0) {
            rests.remove(purpose);
        } else {
            rests.put(purpose, hundredths % 100);
        }
        return hundredths / 100;
    }

    /**
     * Jeden Morgen: Wie viele Schritte Rat und Zuzug heute tun. Wächst der Ort schneller, sind es mehr als einer, und die Wartezeiten rücken
     * entsprechend weiter. Steht er still, rückt nichts weiter, auch nicht die Frist, nach der ein Vorhaben ohne Material aufgegeben wird.
     */
    int steps() {
        int steps = paced("schritte", 1);
        nextCouncil -= steps - 1;
        lastGuest -= steps - 1;
        if (steps == 0) {
            underway().forEach(project -> project.since++);
        }
        return steps;
    }

    public Growth growth() {
        return growth;
    }

    /** Ein verfallenes Haus. Es zählt als Bau, tut aber nichts, bis es hergerichtet ist. */
    public void ruin(Building building, String name) {
        building.ruin = true;
        building.name = name;
    }

    /** Eine Baustelle, die schon vor der ersten Ratssitzung da war. Das Material liegt bereit. */
    public void begin(String work, Plot plot, String intent, int left, int day) {
        begin(new Motion(work, null, null, 0, 1, 0, null, plot, null, false, "", intent), left, day);
    }

    /** Dasselbe für einen angefangenen Ausbau. */
    public void beginStage(Building building, int left, int day) {
        begin(new Motion(building.work(), null, null, building.number(), building.stage() + 1, 0, null, null, null, false, "", ""),
            left, day);
    }

    private void begin(Motion motion, int left, int day) {
        Project begun = project(motion, day, left);
        begun.phase = Project.Phase.BAU;
        begun.buildingSince = day;
        waiting.add(begun);
    }

    Project project(Motion motion, int day, int left) {
        return new Project(motion, motion.newBuilding() ? nextNumber++ : motion.target(), day, left);
    }

    /** Ist der Bautrupp frei, kommt dran, was am längsten wartet. */
    void nextProject() {
        if (project == null && !waiting.isEmpty()) {
            project = waiting.removeFirst();
        }
    }

    /** Wofür gerade Material gesucht wird. Wird schon gebaut, ist es das nächste Vorhaben. null, wenn alles bereitliegt. */
    Project gathering() {
        return underway().stream().filter(begun -> begun.phase == Project.Phase.SAMMELN).findFirst().orElse(null);
    }

    /** Alles, was beschlossen und noch nicht fertig ist. */
    List<Project> underway() {
        List<Project> all = new ArrayList<>(waiting);
        if (project != null) {
            all.addFirst(project);
        }
        return all;
    }

    public Optional<Building> building(int number) {
        return buildings.stream().filter(building -> building.number() == number).findFirst();
    }

    /** null, wenn gerade nichts gebaut wird. */
    public Project project() {
        return project;
    }

    public Annals annals() {
        return annals;
    }

    public Tracks tracks() {
        return tracks;
    }

    public Set<String> principles() {
        // Set.copyOf hätte bei jedem Start eine andere Reihenfolge
        return Collections.unmodifiableSet(new LinkedHashSet<>(principles));
    }

    public List<String> customs() {
        return List.copyOf(customs);
    }

    /** Portionen Nahrung je Kopf. */
    public double foodDays() {
        return (store.get(Good.NAHRUNG) + store.get(Good.BROT)) / (double) Math.max(1, heads());
    }

    void trace(Trace trace) {
        traces.add(trace);
        if (traces.size() > Trace.LIMIT) {
            traces.removeFirst();
        }
    }

    boolean lately(Trace.Kind kind, long day, int days) {
        return trace(kind, day, days).isPresent();
    }

    /** Das jüngste Merkzeichen dieser Art. */
    Optional<Trace> trace(Trace.Kind kind, long day, int days) {
        return traces.stream().filter(trace -> trace.kind() == kind && day - trace.day() < days).reduce((first, last) -> last);
    }

    Optional<Feud> feud(UUID one, UUID other) {
        return feuds.stream().filter(feud -> feud.between(one, other)).findFirst();
    }

    boolean feuding(UUID id) {
        return feuds.stream().anyMatch(feud -> feud.has(id));
    }
}
