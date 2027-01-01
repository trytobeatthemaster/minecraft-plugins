package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Wer welche Aufgabe übernimmt und wo er schläft. */
final class Jobs {

    private static final double WORTH_A_CHANGE = 0.9;

    private final Today today;
    private final Settlement place;

    Jobs(Today today) {
        this.today = today;
        place = today.place;
    }

    void run() {
        checkWorkplaces();
        for (Today.Person person : today.adults()) {
            if (person.citizen().job == null) {
                free().stream().max(Comparator.comparingDouble(job -> worth(job, person)))
                    .ifPresent(job -> take(person, job));
            }
        }
        if (today.day % Numbers.JOB_CHANGE_EVERY == 0) {
            change();
        }
        settleIn();
    }

    /** Gebäude können fehlen oder jemand ging fort: Dann ist die Aufgabe wieder frei. */
    private void checkWorkplaces() {
        Map<Integer, Integer> taken = new HashMap<>();
        for (Today.Person person : today.adults()) {
            Citizen citizen = person.citizen();
            if (citizen.job == null) {
                continue;
            }
            int places = place.building(citizen.workplace).map(building -> today.gives(building).places(citizen.job)).orElse(0);
            if (taken.merge(citizen.workplace, 1, Integer::sum) > places) {
                citizen.job = null;
                citizen.workplace = 0;
            }
        }
    }

    private List<Job> free() {
        List<Job> jobs = new ArrayList<>();
        for (Job job : Job.values()) {
            if (today.places(job) > today.workers(job)) {
                jobs.add(job);
            }
        }
        return jobs;
    }

    private void take(Today.Person person, Job job) {
        for (Building building : place.buildings) {
            long there = today.adults().stream().filter(other -> other.citizen().workplace == building.number()).count();
            if (today.gives(building).places(job) > there) {
                person.citizen().job = job;
                person.citizen().workplace = building.number();
                person.citizen().tool = 0;
                building.emptySince = -1;
                return;
            }
        }
    }

    /** Ein freier Platz wird besetzt, wenn er deutlich nötiger ist als das, was jemand bisher tut. */
    private void change() {
        Today.Person best = null;
        Job goal = null;
        double gain = WORTH_A_CHANGE;
        for (Job job : free()) {
            for (Today.Person person : today.adults()) {
                Job now = person.citizen().job;
                if (now == null || now == job || now.good() == Good.NAHRUNG && job.good() == Good.NAHRUNG) {
                    continue;
                }
                double more = worth(job, person) - worth(now, person);
                if (more > gain) {
                    gain = more;
                    best = person;
                    goal = job;
                }
            }
        }
        if (best != null) {
            take(best, goal);
            today.note(best.name() + " arbeitet jetzt als " + goal.title(today.folk.female(best.id())) + ".");
        }
    }

    private double worth(Job job, Today.Person person) {
        double food = place.foodDays();
        int metal = place.store.get(Good.METALL);
        double worth = switch (job) {
            case BAUER, FISCHER -> food < 2.5 ? 5 : food < 3.5 ? 3 : food < 5 ? 1.6 : 0.2;
            case BAECKER -> 4;
            case SCHMIED -> metal > 0 || today.workers(job) == 0 ? 3.5 : 0.5;
            case HAENDLER -> 2;
            case HANDWERK -> 1.2;
            case METALL -> metal < 6 ? 2.6 : metal < 20 ? 1 : 0;
            case HIRTE -> place.store.get(Good.WOLLE) < 5 ? 2 : 0.6;
            case HOLZ, STEIN -> {
                double level = place.store.level(job.good());
                yield level < 0.35 ? 3 : level < 0.7 ? 1.3 : 0.1;
            }
        };
        return worth + 0.2 * taste(job, person);
    }

    private static int taste(Job job, Today.Person person) {
        return switch (job) {
            case BAECKER -> person.trait(Trait.GROSSZUEGIG);
            case HAENDLER -> person.trait(Trait.GESELLIG);
            case METALL -> person.trait(Trait.MUTIG);
            case SCHMIED, STEIN, HANDWERK -> person.trait(Trait.FLEISSIG);
            case HIRTE, FISCHER -> -person.trait(Trait.FLEISSIG);
            case HOLZ -> -person.trait(Trait.GESELLIG);
            case BAUER -> -person.trait(Trait.ALBERN);
        };
    }

    /** Wer kein Bett hat, nimmt das nächste freie. Kinder zuerst. */
    private void settleIn() {
        Map<Integer, Integer> used = new HashMap<>();
        List<Citizen> homeless = new ArrayList<>();
        for (Citizen citizen : place.citizens()) {
            int beds = place.building(citizen.home).filter(home -> home.usable(today.day)).map(home -> today.gives(home).beds())
                .orElse(0);
            if (citizen.home == 0 || used.merge(citizen.home, 1, Integer::sum) > beds) {
                citizen.home = 0;
                homeless.add(citizen);
            }
        }
        homeless.sort(Comparator.comparing(citizen -> today.person(citizen.id()) != null));
        for (Citizen citizen : homeless) {
            for (Building building : place.buildings) {
                if (building.usable(today.day) && today.gives(building).beds() > used.getOrDefault(building.number(), 0)) {
                    citizen.home = building.number();
                    used.merge(building.number(), 1, Integer::sum);
                    break;
                }
            }
        }
        for (Today.Person person : today.adults()) {
            if (person.citizen().home == 0) {
                today.strain(person, Lack.BETT, 3);
            }
        }
    }
}
