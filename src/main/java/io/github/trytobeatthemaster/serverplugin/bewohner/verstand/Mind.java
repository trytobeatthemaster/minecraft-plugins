package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Alles, was einen Bewohner ausmacht und einen Neustart übersteht. Feldnamen nie umbenennen, so stehen sie in der Datei.
 * Neue Felder brauchen nur einen Startwert, ältere Dateien behalten ihn dann.
 *
 * <p>Gedächtnis und Freundschaft ändert nur {@code Chronicle}, deshalb sind diese Methoden nicht öffentlich.
 */
public final class Mind {

    static final int MAX_ERRANDS = 3;
    private static final double MAX_AWAY_DAYS = 3;
    private static final double MOOD_PER_STRENGTH = 0.25;

    private int version = 1;
    private UUID id;
    /** Lesbare, bleibende Kennung für Aufträge und Befehle, etwa "berta" */
    private String key = "";
    private String name = "";
    private boolean female;
    private String profession = "none";
    private boolean adult = true;
    private int quirk;
    private Traits traits = Traits.of();
    private Needs needs = new Needs();
    private Memories memories = new Memories();
    private Bonds bonds = new Bonds();
    private List<Errand> errands = new ArrayList<>();
    private DayPlan plan = DayPlan.NONE;
    private UUID mother;
    private UUID father;
    private Point favourite;
    /** Aufgabe im Ort, etwa "Bäckerin". Geht dem Vanilla-Beruf vor, leer ohne */
    private String task = "";
    /** Dorfzeit, bis zu der alles fortgeschrieben ist, -1 noch nie */
    private long passedAt = -1;

    @SuppressWarnings("unused")
    private Mind() {
    }

    public Mind(UUID id, String key, String name, boolean female, Traits traits) {
        this.id = id;
        this.key = key;
        this.name = name;
        this.female = female;
        this.traits = traits;
        this.quirk = Math.floorMod(id.hashCode(), Names.QUIRKS.size());
    }

    // ------------------------------------------------------------------- Lesen

    public UUID id() {
        return id;
    }

    public String key() {
        return key;
    }

    public String name() {
        return name;
    }

    /** "Berta, Bäuerin". */
    public String title() {
        String job = adult && !task.isEmpty() ? task : Names.job(profession, female, adult);
        return job.isEmpty() ? name : name + ", " + job;
    }

    /** Kinder, Tagträumer und alle ohne Beruf: Auf sie wartet keine Arbeit. */
    public boolean idler() {
        return !adult || profession.equals("none") || profession.equals("nitwit");
    }

    public String profession() {
        return profession;
    }

    public boolean adult() {
        return adult;
    }

    public String quirk() {
        return Names.QUIRKS.get(Math.floorMod(quirk, Names.QUIRKS.size()));
    }

    /** Marke der Marotte fürs Antwortbuch. */
    public String quirkTag() {
        return Names.QUIRK_TAGS.get(Math.floorMod(quirk, Names.QUIRK_TAGS.size()));
    }

    public boolean female() {
        return female;
    }

    public Traits traits() {
        return traits;
    }

    public Needs needs() {
        return needs;
    }

    public Memories memories() {
        return memories;
    }

    public Bonds bonds() {
        return bonds;
    }

    public List<Errand> errands() {
        return List.copyOf(errands);
    }

    public DayPlan plan() {
        return plan;
    }

    public UUID mother() {
        return mother;
    }

    public UUID father() {
        return father;
    }

    /** null, solange er keinen gefunden hat. */
    public Point favourite() {
        return favourite;
    }

    public long passedAt() {
        return passedAt;
    }

    public int today() {
        return (int) (Math.max(0, passedAt) / VillageClock.DAY);
    }

    /** Heute schon begrüßt oder getroffen, Spieler wie Bewohner. */
    public boolean metToday(UUID other) {
        return bonds.metToday(other, today());
    }

    public Mood mood(long now) {
        double value = needs.average();
        for (Memory memory : memories.all()) {
            if (memory.topic().weight() >= Topic.NEWS && memory.days(now) < 3) {
                value += (memory.topic().bad() ? -1 : 1) * memory.strength(now) * MOOD_PER_STRENGTH;
            }
        }
        return Mood.of(Math.clamp(value, 0, 100));
    }

    Errand errand(String deed, UUID with) {
        for (Errand errand : errands) {
            if (errand.deed().equals(deed) && (errand.with() == null || errand.with().equals(with))) {
                return errand;
            }
        }
        return null;
    }

    // ----------------------------------------------------------------- Leben

    /** Schreibt alles bis jetzt fort. Wer lange ungeladen war, kommt nicht völlig verhungert zurück. */
    public void pass(long villageTime, Needs.Lodging lodging) {
        if (passedAt >= 0 && villageTime > passedAt) {
            needs.pass(Math.min(MAX_AWAY_DAYS, (villageTime - passedAt) / (double) VillageClock.DAY), traits, lodging);
        }
        passedAt = villageTime;
        bonds.pass(today());
        errands.removeIf(errand -> errand.until() <= villageTime);
    }

    /** Morgens neu. */
    public void planDay(int worldDay) {
        if (plan.day() != worldDay) {
            plan = DayPlan.make(this, worldDay);
            memories.prune(Math.max(0, passedAt));
        }
    }

    public void wish(String deed, Section section) {
        plan = plan.withWish(deed, section);
    }

    /** false, wenn er schon genug vorhat. */
    public boolean intend(Errand errand) {
        return errands.size() < MAX_ERRANDS && errands.add(errand);
    }

    void enjoyed(Deed deed) {
        deed.feeds().forEach(needs::add);
        errands.removeIf(errand -> errand.with() == null && errand.deed().equals(deed.id()));
    }

    void met(UUID other, Deed deed) {
        bonds.met(other, today());
        errands.removeIf(errand -> other.equals(errand.with()) && errand.deed().equals(deed.id()));
    }

    /** Was der Villager selbst mitbringt. Hat ihn ein Spieler benannt, gilt dieser Name. */
    public void observe(String profession, boolean adult, String givenName) {
        this.profession = profession;
        this.adult = adult;
        if (givenName != null && !givenName.isBlank()) {
            name = givenName;
        }
    }

    /** Ab heute zählt er als Erwachsener. */
    public void grow() {
        adult = true;
    }

    /** @param task wie er sich deshalb nennt, leer für keine */
    public void employ(String task) {
        this.task = task;
    }

    public void favour(Point place) {
        favourite = place;
    }

    void greeted(UUID player) {
        bonds.greeted(player, today());
    }

    void born(UUID mother, UUID father) {
        this.mother = mother;
        this.father = father;
    }

    /** Nach dem Laden: ergänzt, was in einer älteren oder beschädigten Datei fehlt. false, wenn nichts zu retten ist. */
    public boolean repair() {
        if (id == null) {
            return false;
        }
        name = name == null || name.isBlank() ? Names.pick(id, female, Set.of()) : name;
        key = key == null || key.isBlank() ? id.toString() : key;
        profession = Objects.requireNonNullElse(profession, "none");
        task = Objects.requireNonNullElse(task, "");
        traits = traits == null ? Traits.of(id) : traits;
        needs = Objects.requireNonNullElseGet(needs, Needs::new);
        needs.repair();
        memories = Objects.requireNonNullElseGet(memories, Memories::new);
        memories.repair();
        bonds = Objects.requireNonNullElseGet(bonds, Bonds::new);
        bonds.repair();
        errands = errands == null ? new ArrayList<>() : new ArrayList<>(errands);
        errands.removeIf(errand -> errand == null || errand.deed() == null || Deeds.find(errand.deed()).isEmpty());
        plan = Objects.requireNonNullElse(plan, DayPlan.NONE);
        return true;
    }
}
