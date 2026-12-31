package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.ToDoubleBiFunction;

/**
 * Eine Handlung: wann sie infrage kommt, was sie bringt und wie sie aussieht. Wird nur in {@link Deeds} zusammengesetzt
 * und danach nicht mehr verändert.
 */
public final class Deed {

    /** Weg zum Ziel, danach gilt es als nicht erreichbar. */
    public static final int WALK_TICKS = 30 * 20;

    private final String id;
    private final String title;
    private final Map<Need, Integer> feeds = new EnumMap<>(Need.class);
    private final Map<Trait, Integer> likes = new EnumMap<>(Trait.class);
    private final Set<Section> sections = EnumSet.range(Section.MORGEN, Section.ABEND);
    private Priority priority = Priority.ALLTAG;
    private Where where = Where.HIER;
    private int ticks = 12 * 20;
    private int min = 1;
    private int max = 1;
    private boolean beside;
    private boolean gossip;
    private boolean spontaneous;
    private double near = 1.2;
    private boolean faces;
    private Set<String> jobs = Set.of();
    private boolean childrenOnly;
    private boolean childGuests;
    private int bond;
    private Topic leaves;
    private String note = "";
    private BiPredicate<Mind, Situation> when = (mind, now) -> true;
    private BiPredicate<Mind, Situation.Neighbor> partner = (mind, other) -> true;
    private String urgeName = "Anlass";
    private ToDoubleBiFunction<Mind, Situation> urge = (mind, now) -> 0;
    private Function<Mind, Show> show = mind -> Show.NONE;
    private String act = "zeigen";

    private Deed(String id, String title) {
        this.id = id;
        this.title = title;
    }

    // --------------------------------------------------------- Zusammensetzen

    /** title sagt, was er gerade tut: "fegt vor der Tür". */
    static Deed of(String id, String title) {
        return new Deed(id, title);
    }

    Deed at(Where where) {
        this.where = where;
        return this;
    }

    /** Ohne diese Angabe geht es den ganzen Tag, aber nicht nachts. */
    Deed on(Section... sections) {
        this.sections.clear();
        this.sections.addAll(Set.of(sections));
        return this;
    }

    Deed feeds(Need need, int amount) {
        feeds.put(need, amount);
        return this;
    }

    /** strength von -2 bis 2: Wer die Eigenschaft hat, tut es entsprechend lieber oder seltener. */
    Deed likes(Trait trait, int strength) {
        likes.put(trait, strength);
        return this;
    }

    Deed lasts(int seconds) {
        ticks = seconds * 20;
        return this;
    }

    Deed when(BiPredicate<Mind, Situation> when) {
        this.when = when;
        return this;
    }

    /** Zusätzlicher Anlass von 0 bis 40 Punkten. */
    Deed urge(String name, ToDoubleBiFunction<Mind, Situation> urge) {
        this.urgeName = name;
        this.urge = urge;
        return this;
    }

    /** Zu zweit, mit jemandem, auf den die Bedingung passt. */
    Deed pair(BiPredicate<Mind, Situation.Neighbor> partner) {
        this.partner = partner;
        where = Where.PARTNER;
        return group(2, 2);
    }

    /** Gemeinsam. Einer lädt ein, die anderen entscheiden selbst, ob sie kommen. */
    Deed group(int min, int max) {
        this.min = min;
        this.max = max;
        priority = Priority.TREFFEN;
        act = "treffen";
        return this;
    }

    /** Nur Kinder, auch als Gäste. */
    Deed children() {
        childrenOnly = true;
        childGuests = true;
        return this;
    }

    /** Wer einlädt, darf erwachsen sein, kommen sollen Kinder. */
    Deed forChildren() {
        childGuests = true;
        return this;
    }

    /** Nur für diese Berufe. */
    Deed jobs(String... jobs) {
        this.jobs = Set.of(jobs);
        return this;
    }

    /** Bleibt so viele Blöcke davor stehen und schaut es an. */
    Deed before(double near) {
        this.near = near;
        faces = true;
        return this;
    }

    /** Dabei werden Neuigkeiten erzählt. */
    Deed gossip() {
        gossip = true;
        return this;
    }

    /** Verändert die Freundschaft aller Beteiligten um so viel, statt nach Sympathie. */
    Deed bonds(int change) {
        bond = change;
        return this;
    }

    /** Daran erinnern sich beide. {a} ist, wer es angefangen hat, {b} der andere. */
    Deed leaves(Topic topic, String note) {
        this.leaves = topic;
        this.note = note;
        return this;
    }

    /** Nur aus einem Anlass heraus, niemand nimmt sich das morgens vor. */
    Deed spontaneous() {
        spontaneous = true;
        return this;
    }

    /** Begleitschau: Er tut ohnehin, was Vanilla will, wir zeigen nur etwas dazu und lenken nicht. */
    Deed beside() {
        beside = true;
        return this;
    }

    Deed show(Show show) {
        return show(mind -> show);
    }

    Deed show(Function<Mind, Show> show) {
        this.show = show;
        return this;
    }

    /** Eigene Darstellung, siehe koerper.Acts. */
    Deed act(String act) {
        this.act = act;
        return this;
    }

    Deed priority(Priority priority) {
        this.priority = priority;
        return this;
    }

    // ------------------------------------------------------------------ Lesen

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    int bond() {
        return bond;
    }

    /** null, wenn sich niemand daran erinnert. */
    Topic leaves() {
        return leaves;
    }

    String note() {
        return note;
    }

    boolean isSpontaneous() {
        return spontaneous;
    }

    boolean plannable(Mind mind) {
        return !beside && !spontaneous && !priority.above(Priority.TREFFEN) && suits(mind);
    }

    /** Alter und Beruf passen. */
    boolean suits(Mind mind) {
        return !(childrenOnly && mind.adult()) && (jobs.isEmpty() || jobs.contains(mind.profession()));
    }

    /** Darf der Einladung eines anderen folgen. */
    boolean welcomes(Mind mind) {
        return !(childGuests && mind.adult());
    }

    /** Käme als Gast infrage und hat Zeit. */
    boolean welcomes(Situation.Neighbor other) {
        return other.free() && !(childGuests && other.adult());
    }

    public Priority priority() {
        return priority;
    }

    public Where where() {
        return where;
    }

    /** So nah geht er heran. */
    public double near() {
        return near;
    }

    /** Schaut den Ort an, statt sich hineinzustellen. */
    public boolean faces() {
        return faces;
    }

    public int ticks() {
        return ticks;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public boolean shared() {
        return max > 1;
    }

    public boolean pair() {
        return max == 2;
    }

    public boolean besides() {
        return beside;
    }

    public boolean gossips() {
        return gossip;
    }

    public Map<Need, Integer> feeds() {
        return feeds;
    }

    public String act() {
        return act;
    }

    public Show show(Mind mind) {
        return show.apply(mind);
    }

    /** Länger darf sie samt Weg und Warten auf andere nie dauern. */
    public int limit() {
        return WALK_TICKS + ticks + (shared() ? Gathering.PATIENCE : 0) + 10 * 20;
    }

    boolean fits(Section section) {
        return sections.contains(section);
    }

    boolean possible(Mind mind, Situation now) {
        return suits(mind) && when.test(mind, now);
    }

    boolean suits(Mind mind, Situation.Neighbor other) {
        return welcomes(other) && partner.test(mind, other);
    }

    double urge(Mind mind, Situation now) {
        return Math.clamp(urge.applyAsDouble(mind, now), 0, 40);
    }

    String urgeName() {
        return urgeName;
    }

    /** Wie sehr es dem Wesen entspricht, -15 bis 15. */
    double appeal(Traits traits) {
        int sum = 0;
        for (Map.Entry<Trait, Integer> like : likes.entrySet()) {
            sum += like.getValue() * traits.get(like.getKey());
        }
        return Math.clamp(sum * 3.75, -15, 15);
    }

    @Override
    public String toString() {
        return id;
    }
}
