package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/** Vom Strich zum Bauwerk: was aus dem Katalog gerade ginge und am besten passt. */
final class Options {

    /** @param target Gebäude, das ausgebaut wird, 0 bei einem Neubau */
    record Pick(Work work, int target, int stage) {

        boolean fresh() {
            return target == 0;
        }

        Stage goal() {
            return work.stage(stage);
        }
    }

    private static final int[] CHANCES = {60, 30, 10};
    private static final int BETWEEN_STAGES = 4;
    private static final double TASTE = 1.5;
    private static final double DISLIKED = 0.45;

    private final Today today;
    private final Settlement place;
    private final Intents intents;

    Options(Today today) {
        this.today = today;
        place = today.place;
        intents = new Intents(today);
    }

    Optional<Pick> against(Lack lack) {
        for (Craft craft : order(lack)) {
            if (enough(lack, craft)) {
                continue;
            }
            List<Pick> picks = picks(craft).stream().filter(option -> lack != Lack.BETT || moreBeds(option)).toList();
            // Solange der Startort Platz hat, will jeder Haushalt seine eigene Tür
            List<Pick> own = !today.hurries() || lack != Lack.BETT ? List.of()
                : picks.stream().filter(option -> option.target() == 0
                    || place.building(option.target()).orElseThrow().ruin).toList();
            Optional<Pick> pick = choose(own.isEmpty() ? picks : own, craft.name(), lack.urgent());
            if (pick.isPresent()) {
                return pick;
            }
        }
        return Optional.empty();
    }

    /** Stört niemanden etwas, wird gebaut, worauf der Ort stolz sein will. */
    Optional<Pick> freeChoice() {
        return freeChoice(pick -> true);
    }

    Optional<Pick> freeChoice(Predicate<Pick> wanted) {
        List<Pick> all = new ArrayList<>();
        Set<Craft> crafts = new LinkedHashSet<>(Ranks.needed(today));
        crafts.addAll(List.of(Craft.WAHRZEICHEN, Craft.MAUER, Craft.BESONDERES, Craft.SCHMUCK));
        for (Craft craft : crafts) {
            if (craft != Craft.MAUER || !place.principles.contains("offene_tore")) {
                all.addAll(picks(craft));
            }
        }
        for (Building building : place.buildings) {
            next(building).filter(pick -> pick.goal().gives().effect(Effect.FEST) > 0
                && pick.work().craft() != Craft.WAHRZEICHEN && pick.work().craft() != Craft.MAUER).ifPresent(all::add);
        }
        if (today.hurries()) {
            all.addAll(town());
        }
        return choose(all.stream().filter(wanted).toList(), "kuer", false);
    }

    /** Der Startort will wieder ein Ort sein: Altes herrichten, und wer nichts zu tun hat, macht eine Werkstatt auf. */
    private List<Pick> town() {
        List<Pick> all = new ArrayList<>();
        place.buildings.stream().filter(building -> building.ruin)
            .forEach(building -> all.addAll(picks(today.realm.work(building))));
        if (today.adults().stream().anyMatch(person -> person.citizen().job == null) && !enough(Lack.ARBEIT, Craft.GEWERBE)) {
            all.addAll(picks(Craft.GEWERBE));
        }
        return all;
    }

    /** Was der Stadtentwurf als Nächstes vorsieht. Leer, wenn davon gerade nichts geht. */
    Optional<Pick> planned(Predicate<Pick> wanted) {
        for (Intent intent : intents.open()) {
            Optional<Pick> pick = intent.when() == Intent.When.BEDARF ? Optional.empty()
                : today.realm.catalog().find(intent.work()).flatMap(work -> choose(
                    picks(work).stream().filter(wanted).filter(option -> intents.matches(intent, option)).toList(), "vorhaben", false));
            if (pick.isPresent()) {
                return pick;
            }
        }
        return Optional.empty();
    }

    /** Was ein Ort braucht, um die nächste Stufe zu erreichen, dazu Wahrzeichen und Mauer. */
    Optional<Pick> pride() {
        List<Pick> all = new ArrayList<>();
        Ranks.needed(today).forEach(craft -> all.addAll(picks(craft)));
        if (all.isEmpty() && today.hurries()) {
            all.addAll(town());
            all.addAll(picks(Craft.BESONDERES));
        }
        if (!place.rank.atLeast(Rank.GROSSES_DORF)) {
            return choose(all.isEmpty() ? picks(Craft.WEG) : all, "stolz", false);
        }
        boolean unwalled = today.effect(Effect.SCHUTZ) < Numbers.CITY_WALLS;
        if (unwalled || !place.principles.contains("offene_tore")) {
            all.addAll(picks(Craft.MAUER));
        }
        // Solange zur Stadt noch etwas fehlt, wächst das Wahrzeichen nicht weiter
        if (!unwalled || all.isEmpty()) {
            all.addAll(picks(Craft.WAHRZEICHEN));
        }
        return choose(all, "stolz", false);
    }

    /** Was die Kennung hier und heute bedeuten würde. Leer, wenn es nicht geht. */
    Optional<Pick> named(String id) {
        return today.realm.catalog().find(id).flatMap(work -> picks(work).stream().findFirst());
    }

    private List<Craft> order(Lack lack) {
        List<Craft> crafts = new ArrayList<>(lack.remedies());
        if (lack == Lack.WERKZEUG) {
            // Fehlt der Schmied oder liegt Metall genug da, hilft mehr Metall nicht weiter
            return !today.has(Craft.SCHMIEDE) || place.store.get(Good.METALL) >= Numbers.METAL_IN_STOCK
                ? List.of(Craft.SCHMIEDE) : crafts;
        }
        // Zuerst, was es nur hier gibt: Am Ufer hilft ein Steg eher als ein Feld
        crafts.sort(Comparator.comparing(craft -> !onlyHere(craft)));
        if (lack == Lack.BAUSTOFF && place.missed != null) {
            crafts.removeIf(craft -> !supplies(craft, place.missed));
        }
        if (lack == Lack.ANGST && place.principles.contains("offene_tore")) {
            crafts.remove(Craft.MAUER);
        }
        return crafts;
    }

    private boolean onlyHere(Craft craft) {
        List<Work> works = today.realm.catalog().of(craft);
        return works.stream().noneMatch(work -> work.natures().isEmpty()) && works.stream().anyMatch(work -> work.fits(place));
    }

    private boolean supplies(Craft craft, Good good) {
        return craft == Craft.MARKT || today.realm.catalog().of(craft).stream()
            .anyMatch(work -> work.stage(1).gives().places().keySet().stream().anyMatch(job -> job.good() == good));
    }

    private static boolean moreBeds(Pick pick) {
        return pick.target() == 0 || pick.stage() == 1
            || pick.goal().gives().beds() > pick.work().stage(pick.stage() - 1).gives().beds();
    }

    /** Leere Arbeitsplätze heilt kein weiteres Gebäude. */
    private boolean enough(Lack lack, Craft craft) {
        for (Work work : today.realm.catalog().of(craft)) {
            for (Job job : work.stage(1).gives().places().keySet()) {
                if (today.places(job) > today.workers(job)) {
                    return true;
                }
            }
        }
        return lack == Lack.LANGEWEILE && craft == Craft.SCHMUCK && today.count(Craft.SCHMUCK) >= 2 + 2L * place.rank.ordinal();
    }

    private List<Pick> picks(Craft craft) {
        return today.realm.catalog().of(craft).stream().flatMap(work -> picks(work).stream()).toList();
    }

    private List<Pick> picks(Work work) {
        List<Pick> picks = new ArrayList<>();
        List<Project> same = place.underway().stream().filter(project -> project.work().equals(work.id())).toList();
        if (!same.isEmpty() && work.craft() != Craft.HAUS) {
            return picks;
        }
        // Erst das Alte herrichten, bevor daneben neu gebaut wird
        for (Building building : place.buildings) {
            if (building.ruin && building.work().equals(work.id())
                && same.stream().noneMatch(project -> project.motion().target() == building.number())) {
                next(building).ifPresent(picks::add);
            }
        }
        if (!picks.isEmpty()) {
            return picks;
        }
        for (Building building : place.buildings) {
            if (building.work().equals(work.id())
                && same.stream().noneMatch(project -> project.motion().target() == building.number())) {
                next(building).ifPresent(picks::add);
            }
        }
        List<Building> here = place.buildings.stream().filter(building -> building.work().equals(work.id())).toList();
        // Eine Werkstatt wächst zu Ende, bevor eine zweite entsteht
        boolean grown = work.stage(1).gives().places().isEmpty() || intents.another(work)
            || here.stream().allMatch(building -> building.stage() == work.stages().size());
        Pick fresh = new Pick(work, 0, 1);
        if (grown && here.size() < work.perPlace() && today.realm.count(work) < work.perWorld() && work.fits(place)
            && !place.without.contains(work.id()) && !elsewhere(work) && !intents.tooEarly(work) && (work.craft() != Craft.GEWERBE || tradeFor(work))
            && work.needs().stream().allMatch(today::has) && roomFor(work) && place.rank.atLeast(fresh.goal().rank())) {
            picks.add(fresh);
        }
        return picks;
    }

    /** Anlagen entstehen nur nach Plan. Sieht er ein Tor oder einen Wall vor, denkt sich niemand noch eins aus. */
    private boolean elsewhere(Work work) {
        return work.staked() ? !intents.another(work)
            : work.craft() == Craft.MAUER && today.realm.catalog().of(Craft.MAUER).stream().anyMatch(wall -> wall.staked() && intents.foreseen(wall));
    }

    /** Nicht jeder Ort hat jedes Gewerbe: zuerst, was der Entwurf nennt, dazu, was hier am besten hinpasst. */
    private boolean tradeFor(Work work) {
        List<Work> trades = today.realm.catalog().of(Craft.GEWERBE);
        if (intents.another(work)) {
            return true;
        }
        long planned = trades.stream().filter(intents::foreseen).count();
        return trades.stream().filter(trade -> !intents.foreseen(trade))
            .sorted(Comparator.comparingDouble(trade -> taste().roll("gewerbe" + trade.id())))
            .limit(Math.max(0, Growth.TRADES - planned)).anyMatch(work::equals);
    }

    private Optional<Pick> next(Building building) {
        Work work = today.realm.work(building);
        if (building.ruin) {
            Pick mend = new Pick(work, building.number(), building.stage());
            return place.rank.atLeast(mend.goal().rank()) ? Optional.of(mend) : Optional.empty();
        }
        Pick pick = new Pick(work, building.number(), building.stage() + 1);
        return building.stage() < work.stages().size() && building.usable(today.day)
            && today.day - building.built >= place.patience(BETWEEN_STAGES) && place.rank.atLeast(pick.goal().rank())
            ? Optional.of(pick) : Optional.empty();
    }

    /**
     * Ist der Ort voll, darf nur noch entstehen, was er für die nächste Stufe braucht oder wofür ein Platz aufgehoben ist. Dazu
     * gehören Betten: Schläft jemand im Lager, kommt niemand mehr dazu, und ein voller Weiler bliebe für immer einer.
     */
    private boolean roomFor(Work work) {
        return !work.land() || today.houses() + rising() < place.growth.houses(place.rank)
            || Ranks.needed(today).contains(work.craft()) || intents.reserved(work)
            || work.craft() == Craft.HAUS && today.beds() < place.heads();
    }

    /** Neubauten, die schon beschlossen sind. */
    private long rising() {
        return place.underway().stream().filter(project -> project.motion().newBuilding()
            && today.realm.work(project.work()).land()).count();
    }

    /** Abgelehntes ruht und macht anderem Platz. Not wartet nicht, und wer lange stillsteht, fragt früher noch einmal. */
    private Optional<Pick> choose(List<Pick> picks, String purpose, boolean urgent) {
        List<Pick> fresh = picks.stream().filter(pick -> urgent || !rests(pick, Numbers.REFUSED_RESTS.length)).toList();
        if (fresh.isEmpty() && today.day - place.lastFinished >= place.patience(Numbers.STANDSTILL)) {
            fresh = picks.stream().filter(pick -> !rests(pick, 1)).toList();
        }
        // Bliebe vom Beliebten nur, was gerade erst gebaut wurde, stünde der Ort für immer still
        fresh = fresh.stream().filter(pick -> !repeats(pick)).toList();
        List<Pick> liked = fresh.stream().filter(this::likes).toList();
        List<Pick> allowed = (liked.isEmpty() ? fresh : liked).stream()
            .sorted(Comparator.comparingDouble(this::rate).reversed()
                .thenComparing(pick -> pick.work().id()).thenComparing(Pick::target)).limit(CHANCES.length).toList();
        double roll = 100 * today.luck.roll("wahl" + purpose);
        for (int i = 0; i < allowed.size(); i++) {
            roll -= CHANCES[i];
            if (roll < 0) {
                return Optional.of(allowed.get(i));
            }
        }
        return allowed.stream().findFirst();
    }

    /** Nicht jeder Ort will jede Zierde. Was hier niemandem gefällt, kommt erst dran, wenn sonst nichts bleibt. */
    private boolean likes(Pick pick) {
        Craft craft = pick.work().craft();
        return craft != Craft.SCHMUCK && craft != Craft.BESONDERES || taste().roll(pick.work().id()) >= DISLIKED;
    }

    private Luck taste() {
        return new Luck(place.uuid(), 0);
    }

    private boolean rests(Pick pick, int most) {
        return place.refusals.stream().anyMatch(refusal -> refusal.work().equals(pick.work().id())
            && today.day - refusal.day() < place.patience(Numbers.REFUSED_RESTS[Math.min(refusal.times(), most) - 1]));
    }

    /** Nie dreimal hintereinander dasselbe, außer es fehlt seit Langem nur noch das letzte Stück Wall. */
    boolean repeats(Pick pick) {
        if (pick.work().staked() && place.underway().isEmpty() && today.day - place.lastFinished >= place.patience(Numbers.STANDSTILL)) {
            return false;
        }
        List<String> history = new ArrayList<>(place.history);
        place.underway().forEach(project -> history.add(key(new Pick(today.realm.work(project.work()), project.motion().target(),
            project.motion().stage()))));
        int size = history.size();
        String key = key(pick);
        return size > 0 && history.getLast().equals(key) && (!urgent(pick) || size > 1 && history.get(size - 2).equals(key));
    }

    private static boolean urgent(Pick pick) {
        return switch (pick.work().craft()) {
            case HAUS, FELDHOF, STEG, HOLZPLATZ -> true;
            default -> pick.work().staked() && pick.fresh();
        };
    }

    static String key(Pick pick) {
        return pick.work().id() + ":" + (pick.work().craft() == Craft.HAUS || pick.stage() == 1 ? pick.stage() : 2);
    }

    private double rate(Pick pick) {
        Work work = pick.work();
        boolean mends = pick.target() > 0 && place.building(pick.target()).orElseThrow().ruin;
        // Solange der Startort wächst, ist ihm ein neues Haus lieber als ein höheres
        boolean wanted = today.hurries() ? work.land() && pick.target() == 0 : pick.target() > 0;
        double rate = mends ? 2 : wanted ? 1 : 0.4;
        rate += intents.open().stream().anyMatch(intent -> intents.matches(intent, pick)) ? 0.8 : 0;
        rate += work.natures().isEmpty() ? 0 : 0.8;
        rate += work.craft() == Craft.WAHRZEICHEN ? 1.2 : 0;
        rate += work.craft() == Craft.BESONDERES ? 0.6 : 0;
        rate -= work.craft() == Craft.SCHMUCK && place.rank != Rank.WEILER ? 0.6 : 0;
        rate += place.principles.contains("mauer") && work.craft() == Craft.MAUER ? 0.8 : 0;
        for (Good good : Cost.GOODS) {
            rate -= 0.05 * Math.max(0, pick.goal().cost().of(good) - place.store.get(good));
        }
        // Reichlich Stein im Lager macht Lust auf Stein
        rate += 0.05 * Math.min(pick.goal().cost().stone(), place.store.get(Good.STEIN) - 15);
        // Jeder Ort hat eigene Vorlieben, am deutlichsten bei allem, was er nicht braucht
        boolean spare = switch (work.craft()) {
            case MAUER, WAHRZEICHEN, BESONDERES, SCHMUCK -> true;
            default -> false;
        };
        double taste = taste().roll(work.id());
        return rate + (spare ? TASTE * (taste + taste().roll(work.craft().name())) : 0.8 * taste);
    }
}
