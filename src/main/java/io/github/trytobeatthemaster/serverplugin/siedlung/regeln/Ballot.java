package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Abstimmung über einen Antrag. Jede Stimme ist eine kleine Summe, und die Summanden sind die Gründe. */
final class Ballot {

    private final Today today;
    private final Settlement place;
    private final Motion motion;
    private final Work work;
    private final Cost cost;
    private final int sufferers;
    private final int neighbor;
    private final int refused;
    private final List<Vote> votes = new ArrayList<>();
    private Vote sharpest;

    /** @param refused so oft fiel derselbe Bau schon durch */
    Ballot(Today today, Motion motion, int refused) {
        this.today = today;
        this.motion = motion;
        this.refused = refused;
        place = today.place;
        work = today.realm.work(motion.work());
        cost = today.realm.cost(today.place, motion);
        sufferers = motion.lack() == null ? 0
            : (int) today.adults().stream().filter(person -> person.citizen().suffered(motion.lack()) > 0).count();
        neighbor = motion.plot() != null ? Sites.neighbor(place, today.realm, motion.plot().x(), motion.plot().z()) : 0;
    }

    Ballot hold() {
        for (Today.Person person : today.adults()) {
            votes.add(vote(person, List.of()));
        }
        persuade();
        sharpest = findSharpest();
        return this;
    }

    private Vote vote(Today.Person person, List<Because> extra) {
        List<Because> reasons = new ArrayList<>(extra);
        benefit(person, reasons);
        character(person, reasons);
        friendship(person, reasons);
        if (!person.id().equals(motion.speaker())) {
            sacrifice(person, reasons);
        }
        int still = today.day - place.lastFinished;
        if (still >= Numbers.STANDSTILL) {
            reasons.add(new Because(Because.Kind.STILLSTAND, still >= 2 * Numbers.STANDSTILL ? 2 : 1, null, Patterns.number(still)));
        }
        if (refused >= 2 && !person.id().equals(motion.speaker())) {
            reasons.add(new Because(Because.Kind.NEU_GEFASST, 1, motion.speaker(), ""));
        }
        Integer word = place.words.get(person.id());
        if (word != null) {
            reasons.add(Because.of(Because.Kind.SPIELER, word));
        }
        int score = reasons.stream().mapToInt(Because::weight).sum();
        Comparator<Because> strongest = Comparator.comparingInt(because -> -Math.abs(because.weight()));
        List<Because> two = reasons.stream().filter(because -> score >= Numbers.FOR ? because.weight() > 0
            : score > Numbers.AGAINST || because.weight() < 0).sorted(strongest).limit(2).toList();
        return new Vote(person.id(), score, two, motion.work());
    }

    private void benefit(Today.Person person, List<Because> reasons) {
        Lack lack = motion.lack();
        if (lack == null) {
            Trait against = minds(person, work.craft());
            reasons.add(against != null
                ? new Because(Because.Kind.GEGEN_WESEN, -1, null, against.word(2 * Integer.signum(person.trait(against))))
                : new Because(Because.Kind.KUER, 1, null, practical() ? "ausbau" : ""));
            return;
        }
        int days = person.citizen().suffered(lack);
        if (days > 0) {
            reasons.add(new Because(Because.Kind.SELBST, days == 1 ? 1 : days <= 3 ? 2 : 3, null, lack.name()));
        } else if (sufferers * 3 >= today.adults().size() || lack.urgent()) {
            reasons.add(new Because(Because.Kind.ALLE, 1, null, lack.name()));
        }
    }

    /** Welche Eigenschaft gegen so einen Bau spricht, null wenn keine. Jede Art hat andere Gegner. */
    static Trait minds(Today.Person person, Craft craft) {
        boolean brave = person.trait(Trait.MUTIG) > 1;
        boolean loner = person.trait(Trait.GESELLIG) < -1;
        boolean lazy = person.trait(Trait.FLEISSIG) < -1;
        boolean thrifty = person.trait(Trait.GROSSZUEGIG) < -1;
        boolean serious = person.trait(Trait.ALBERN) < -1;
        return switch (craft) {
            case MAUER, WACHTURM -> brave ? Trait.MUTIG : thrifty ? Trait.GROSSZUEGIG : null;
            case STUBE, MARKT, BESONDERES -> loner ? Trait.GESELLIG : lazy ? Trait.FLEISSIG : null;
            case SCHMUCK -> serious ? Trait.ALBERN : thrifty ? Trait.GROSSZUEGIG : null;
            case WEG, HAUS -> lazy ? Trait.FLEISSIG : null;
            default -> thrifty ? Trait.GROSSZUEGIG : lazy ? Trait.FLEISSIG : null;
        };
    }

    /** Ein Weg ist nichts zum Vorzeigen, den braucht ein Ort, der wachsen will. */
    private boolean practical() {
        return switch (work.craft()) {
            case LAGER, BACKHAUS, BRUNNEN, MARKT, STUBE, WEG -> true;
            default -> false;
        };
    }

    private void character(Today.Person person, List<Because> reasons) {
        Trait trait = motion.lack() != null ? motion.lack().trait() : work.craft() == Craft.MAUER ? Trait.FLEISSIG : Trait.ALBERN;
        int value = person.trait(trait);
        int suits = motion.lack() != null ? motion.lack().suits(value) : value;
        String word = trait.word(2 * Integer.signum(value));
        if (suits > 0) {
            reasons.add(new Because(Because.Kind.WESEN, 1, null, word));
        } else if (suits < -1) {
            reasons.add(new Because(Because.Kind.GEGEN_WESEN, -1, null, word));
        }
    }

    private void friendship(Today.Person person, List<Because> reasons) {
        if (person.id().equals(motion.speaker())) {
            reasons.add(Because.of(Because.Kind.EIGENER, 2));
            return;
        }
        int weight = switch (Standing.of(today.bond(person.id(), motion.speaker()))) {
            case VERFEINDET -> -2;
            case MISSTRAUISCH -> -1;
            case FREMD, BEKANNT -> 0;
            case BEFREUNDET -> 1;
            case ENG_BEFREUNDET -> 2;
        };
        if (weight != 0) {
            reasons.add(new Because(weight > 0 ? Because.Kind.FREUND : Because.Kind.FEIND, weight, motion.speaker(), ""));
        }
    }

    private void sacrifice(Today.Person person, List<Because> reasons) {
        Citizen citizen = person.citizen();
        if (neighbor > 0 && citizen.home == neighbor) {
            // Neue Nachbarn stören weniger als eine Schmiede
            reasons.add(Because.of(Because.Kind.NACHBAR, work.craft() == Craft.HAUS ? -1 : -2));
        }
        Good own = cost.metal() > 0 && citizen.job == Job.SCHMIED ? Good.METALL
            : cost.wool() > 0 && citizen.job == Job.HIRTE ? Good.WOLLE
            : cost.stone() >= 14 && citizen.job == Job.STEIN ? Good.STEIN
            : cost.wood() >= 12 && citizen.job == Job.HOLZ ? Good.HOLZ : null;
        if (own != null) {
            reasons.add(new Because(Because.Kind.WARE, -1, null, own.title()));
        }
        int donated = place.project == null ? 0 : place.project.donated(Good.HOLZ);
        boolean thrifty = person.trait(Trait.GROSSZUEGIG) < 0
            && reasons.stream().noneMatch(because -> because.kind() == Because.Kind.GEGEN_WESEN);
        if (thrifty && cost.wood() > 0 && donated == 0
            && place.store.get(Good.HOLZ) < Numbers.SPARE_WOOD + 2 * place.growth.fires((int) today.count(Craft.HAUS))) {
            reasons.add(Because.of(Because.Kind.HEIZHOLZ, -1));
        }
        // Im Startort wächst eine ganze Zeile, da ist noch ein Haus nichts Besonderes
        boolean row = place.growth == Growth.STARTORT && work.craft() == Craft.HAUS;
        if (!row && !place.history.isEmpty() && place.history.getLast().startsWith(motion.work() + ":")) {
            reasons.add(Because.of(Because.Kind.SCHON_WIEDER, -1));
        }
    }

    /** Der Antragsteller überredet genau einen Unentschlossenen. */
    private void persuade() {
        Vote undecided = votes.stream().filter(vote -> vote.stance() == Vote.Stance.ENTHALTUNG)
            .filter(vote -> today.bond(vote.who(), motion.speaker()) >= Standing.FREMD.from())
            .max(Comparator.comparingInt(Vote::score).thenComparingDouble(vote -> today.bond(vote.who(), motion.speaker())))
            .orElse(null);
        if (undecided != null) {
            votes.set(votes.indexOf(undecided), vote(today.person(undecided.who()),
                List.of(new Because(Because.Kind.UEBERREDET, 2, motion.speaker(), ""))));
        }
    }

    boolean accepted() {
        long yes = count(Vote.Stance.DAFUER);
        return yes > count(Vote.Stance.DAGEGEN) && yes >= Math.min(Numbers.LEAST_YES, votes.size() / 3 + 1);
    }

    long count(Vote.Stance stance) {
        return votes.stream().filter(vote -> vote.stance() == stance).count();
    }

    List<Vote> votes() {
        return List.copyOf(votes);
    }

    List<UUID> with(Vote.Stance stance) {
        return votes.stream().filter(vote -> vote.stance() == stance).map(Vote::who).toList();
    }

    /** Schärfster Gegner, null wenn niemand dagegen war. Steht fest, damit Aushang, Streit und Chronik dieselbe Person meinen. */
    Vote sharpest() {
        return sharpest;
    }

    /** Wer neulich schon am Aushang stand, lässt anderen den Vortritt. */
    private Vote findSharpest() {
        return votes.stream().filter(vote -> vote.stance() == Vote.Stance.DAGEGEN)
            .min(Comparator.comparing(this::outspoken).thenComparingInt(Vote::score)
                .thenComparingDouble(vote -> today.roll(today.person(vote.who()), "wort" + work.id())))
            .orElse(null);
    }

    private boolean outspoken(Vote vote) {
        return today.day - place.citizen(vote.who()).orElseThrow().objectedOn < Numbers.OUTSPOKEN;
    }

    int neighbor() {
        return neighbor;
    }
}
