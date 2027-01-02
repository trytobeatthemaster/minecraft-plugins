package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mood;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/** Ein Dorftag an einem Ort: Zustand, Leute und alles, was heute dazukommt. */
final class Today {

    /** Erwachsener Bewohner mit allem, was über ihn bekannt ist. */
    record Person(Citizen citizen, Mind mind) {

        UUID id() {
            return mind.id();
        }

        String name() {
            return mind.name();
        }

        int trait(Trait trait) {
            return mind.traits().get(trait);
        }
    }

    final int day;
    final Realm realm;
    final Settlement place;
    final Terrain terrain;
    final Folk folk;
    final Nudges nudges;
    final boolean open;
    final boolean visited;
    final Luck luck;
    /** Namen aller Spieler in Kleinbuchstaben */
    final Set<String> players;
    final List<Change> changes;
    final Narrator narrator;
    /** Wer heute baut und deshalb an seiner Aufgabe fehlt */
    final Set<UUID> crew = new HashSet<>();
    private final Map<UUID, Map<Lack, Integer>> strains = new HashMap<>();
    private final Map<UUID, Mood> moods = new HashMap<>();
    private final Map<Good, Integer> gained = new EnumMap<>(Good.class);
    private List<Person> adults;

    Today(int day, Realm realm, Settlement place, Outside outside, Nudges nudges, List<Change> changes) {
        this(day, realm, place, outside.terrain(place.id()), outside.folk(), outside.open(), outside.visited(place.id()),
            outside.players(), nudges, changes);
    }

    Today(int day, Realm realm, Settlement place, Terrain terrain, Folk folk, boolean open, boolean visited,
          Set<String> names, Nudges nudges, List<Change> changes) {
        this.day = day;
        this.realm = realm;
        this.place = place;
        this.nudges = nudges;
        this.changes = changes;
        this.terrain = terrain;
        this.folk = folk;
        this.open = open;
        this.visited = visited;
        players = names.stream().map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        luck = new Luck(place.uuid(), day);
        narrator = new Narrator(this);
    }

    /** Alle Erwachsenen in fester Reihenfolge. */
    List<Person> adults() {
        if (adults == null) {
            adults = new ArrayList<>();
            for (Citizen citizen : place.citizens()) {
                Mind mind = folk.mind(citizen.id());
                if (mind != null && mind.adult()) {
                    adults.add(new Person(citizen, mind));
                }
            }
        }
        return adults;
    }

    /** Jemand kam oder ging. */
    void peopleChanged() {
        adults = null;
    }

    Person person(UUID id) {
        return id == null ? null
            : adults().stream().filter(person -> person.id().equals(id)).findFirst().orElse(null);
    }

    Collection<UUID> everyone() {
        return adults().stream().map(Person::id).toList();
    }

    /** Fester Zufallswert für eine Person an diesem Tag. */
    double roll(Person person, String purpose) {
        return new Luck(person.id(), day).roll(purpose);
    }

    /** Der Beste nach dieser Wertung, bei Gleichstand der Ältere im Ort. null, wenn keiner passt. */
    Person best(Predicate<Person> filter, ToDoubleFunction<Person> value) {
        return adults().stream().filter(filter).max(Comparator.comparingDouble(value)).orElse(null);
    }

    Mood mood(Person person) {
        return moods.computeIfAbsent(person.id(), id -> person.mind().mood(folk.now()));
    }

    double bond(UUID one, UUID other) {
        Mind mind = folk.mind(one);
        return mind == null ? 0 : mind.bonds().value(other);
    }

    /** Laune im Schnitt, 0 bedrückt bis 3 strahlt. */
    double spirits() {
        return adults().stream().mapToInt(person -> mood(person).ordinal()).average().orElse(0);
    }

    /** Etwas stört ihn heute. */
    void strain(Person person, Lack lack, int weight) {
        strains.computeIfAbsent(person.id(), id -> new EnumMap<>(Lack.class)).merge(lack, weight, Math::max);
    }

    Map<Lack, Integer> strains(Person person) {
        return strains.getOrDefault(person.id(), Map.of());
    }

    // ---------------------------------------------------------------- Bauwerke

    int effect(Effect effect) {
        int sum = 0;
        for (Building building : place.buildings) {
            if (building.usable(day)) {
                sum += gives(building).effect(effect);
            }
        }
        return sum;
    }

    int beds() {
        return place.buildings.stream().filter(building -> building.usable(day)).mapToInt(building -> gives(building).beds())
            .sum();
    }

    int places(Job job) {
        return place.buildings.stream().mapToInt(building -> gives(building).places(job)).sum();
    }

    long workers(Job job) {
        return adults().stream().filter(person -> person.citizen().job == job).count();
    }

    boolean has(Craft craft) {
        return count(craft) > 0;
    }

    long count(Craft craft) {
        return place.buildings.stream().filter(building -> !building.ruin && realm.work(building).craft() == craft).count();
    }

    Building one(Craft craft) {
        return place.buildings.stream().filter(building -> !building.ruin && realm.work(building).craft() == craft).findFirst()
            .orElse(null);
    }

    Gives gives(Building building) {
        return realm.gives(place, building);
    }

    /** Der Startort lebt auf, bis er ein Städtchen ist und steht, was sein Entwurf wichtig nennt, etwa der Wall. */
    boolean hurries() {
        return place.growth == Growth.STARTORT && (houses() < Growth.TOWN || isUnfinished());
    }

    private boolean isUnfinished() {
        return new Intents(this).open().stream().anyMatch(intent -> intent.weight() == Intent.Weight.KERN && !intent.raising());
    }

    /** Seit Tagen kam nichts Neues dazu, und es entsteht auch gerade nichts. */
    boolean overdue() {
        return hurries() && day - place.lastNew >= Growth.OVERDUE
            && place.underway().stream().noneMatch(project -> project.motion().newBuilding());
    }

    /** Kein eigenes Haus, also schnell gemacht. */
    boolean small(String work) {
        return !realm.work(work).land();
    }

    /** Das Lagerhaus ist verfallen, aber eine Stube gibt es. */
    boolean roofless() {
        return !has(Craft.LAGER) && has(Craft.STUBE)
            && place.buildings.stream().anyMatch(building -> building.ruin && realm.work(building).craft() == Craft.LAGER);
    }

    long houses() {
        return place.buildings.stream().filter(building -> realm.work(building).land()).count();
    }

    /** Heizvorrat, den kein Vorhaben antastet. */
    int reserve() {
        return 3 + (int) count(Craft.HAUS) / 2;
    }

    // -------------------------------------------------------------------- Lager

    int add(Good good, int amount, String why) {
        int added = place.store.add(good, amount);
        if (added > 0) {
            gained.merge(good, added, Integer::sum);
            changes.add(new Change.Moved(place.id(), good, added, why));
        }
        return added;
    }

    /** So viel kam heute davon ins Lager. */
    int gained(Good good) {
        return gained.getOrDefault(good, 0);
    }

    int take(Good good, int amount, String why) {
        int taken = place.store.take(good, amount);
        if (taken > 0) {
            changes.add(new Change.Moved(place.id(), good, -taken, why));
        }
        return taken;
    }

    void note(String text) {
        changes.add(new Change.Noted(place.id(), text));
    }

    /** Merkzeichen und Erinnerung aller Anwesenden unter derselben Nummer. */
    void mark(Trace.Kind kind, Folk.Moment moment, UUID one, UUID other, int building, String note) {
        long incident = folk.remember(moment, one, other, everyone(), note);
        place.trace(new Trace(incident, kind, one, other, building, day, (int) moment.weight()));
        moods.clear();
    }

    /** Nur der Ort merkt es sich, niemand redet darüber. */
    void mark(Trace.Kind kind, int weight) {
        place.trace(new Trace(0, kind, null, null, 0, day, weight));
    }
}
