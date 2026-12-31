package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import java.util.List;

/** Eine Schicht: Jeder arbeitet, isst und heizt. Wer bäckt, legt wirklich Brot ins Lager. */
final class Workday {

    private final Today today;
    private final Settlement place;
    private final Store store;
    private boolean poor;

    Workday(Today today) {
        this.today = today;
        place = today.place;
        store = place.store;
    }

    void run() {
        List<Today.Person> people = today.adults();
        double food = place.foodDays();
        poor = food < 1;
        place.soup = poor ? place.soup + 1 : 0;
        handOutTools(people);
        Today.Person carrier = waterCarrier(people);
        int helpers = 0;
        for (Today.Person person : people) {
            if (person == carrier || today.crew.contains(person.id()) || person.citizen().sickUntil > today.day) {
                continue;
            }
            Job job = person.citizen().job;
            boolean farms = job != null && job.good() == Good.NAHRUNG;
            if (!farms && (poor && helpers < people.size() / 2 || food < 2 && (job == null || job == Job.HANDWERK))) {
                helpers++;
                today.add(Good.NAHRUNG, output(Good.NAHRUNG, person, false), "Aushilfe auf dem Feld");
                continue;
            }
            shift(person, job, food);
        }
        eat(people);
        heat(people);
        upkeep();
    }

    private void handOutTools(List<Today.Person> people) {
        int lasts = today.effect(Effect.WERKZEUGPFLEGE) > 0 ? Numbers.CARED_TOOL_SHIFTS : Numbers.TOOL_SHIFTS;
        for (Today.Person person : people) {
            Citizen citizen = person.citizen();
            if (citizen.tool <= 0 && citizen.job != null && citizen.job.good() != null
                && today.take(Good.WERKZEUG, 1, "ausgegeben") > 0) {
                citizen.tool = lasts;
            }
        }
    }

    /** Ohne Brunnen geht jeden Tag jemand anders zum Bach. */
    private Today.Person waterCarrier(List<Today.Person> people) {
        if (people.isEmpty() || today.effect(Effect.WASSER) > 0) {
            return null;
        }
        Today.Person carrier = people.get(today.day % people.size());
        today.strain(carrier, Lack.WASSER, 1);
        return carrier;
    }

    private void shift(Today.Person person, Job job, double food) {
        if (job == null || job == Job.HANDWERK) {
            Good wanted = wanted();
            if (wanted != null) {
                today.add(wanted, output(wanted, person, false), "gesammelt");
            }
            return;
        }
        switch (job) {
            case BAECKER -> bake(food);
            case SCHMIED -> forge(person);
            case HAENDLER, HANDWERK -> { }
            case HIRTE -> {
                boolean tool = tool(person);
                gather(person, Good.WOLLE, 1);
                today.add(Good.NAHRUNG, tool ? 2 : 1, "Schäferei");
            }
            default -> {
                tool(person);
                gather(person, job.good(), output(job.good(), person, true));
                wear(person);
            }
        }
    }

    private boolean tool(Today.Person person) {
        if (person.citizen().tool > 0) {
            if (person.citizen().job == Job.HIRTE) {
                wear(person);
            }
            return true;
        }
        today.strain(person, Lack.WERKZEUG, 2);
        return false;
    }

    private static void wear(Today.Person person) {
        person.citizen().tool = Math.max(0, person.citizen().tool - 1);
    }

    private void gather(Today.Person person, Good good, int amount) {
        if (store.level(good) >= Numbers.PLENTY) {
            if (crowded()) {
                today.strain(person, Lack.LAGER, 2);
            }
            Good wanted = wanted();
            if (wanted != null) {
                today.add(wanted, output(wanted, person, false), "gesammelt");
            } else {
                // Reicht für heute, morgen ist auch noch ein Baum da
                today.folk.felt(person.id(), Need.RUHE, 10);
            }
            return;
        }
        today.add(good, amount, person.citizen().job.title(true));
    }

    /** Ein voller Stapel stört niemanden, zwei schon. */
    private boolean crowded() {
        int full = 0;
        for (Good good : Good.values()) {
            full += good.raw() && store.level(good) >= Numbers.PLENTY ? 1 : 0;
        }
        return full >= 2;
    }

    /** Was am knappsten ist, zuerst das, was dem Bau fehlt. null, wenn von allem genug da ist. */
    private Good wanted() {
        Project project = place.gathering();
        if (project != null) {
            Cost cost = Construction.cost(today, project);
            int wood = cost.wood() + today.reserve() - store.get(Good.HOLZ);
            int stone = cost.stone() - store.get(Good.STEIN);
            if (wood > 0 || stone > 0) {
                return wood >= stone ? Good.HOLZ : Good.STEIN;
            }
        }
        Good scarce = store.level(Good.HOLZ) <= store.level(Good.STEIN) ? Good.HOLZ : Good.STEIN;
        return store.level(scarce) < 0.6 ? scarce : null;
    }

    private int output(Good good, Today.Person person, boolean own) {
        int amount = (person.citizen().tool > 0 && own ? 3 : 2) + (good == Good.NAHRUNG ? 1 : 0);
        amount -= own ? 0 : 1;
        amount -= good == place.nature().weak() ? 1 : 0;
        amount += good == place.nature().strong() && today.effect(Effect.WAHRZEICHEN) >= 4 ? 1 : 0;
        return Math.max(1, amount);
    }

    private void bake(double food) {
        if (store.level(Good.BROT) < Numbers.PLENTY) {
            today.add(Good.BROT, today.take(Good.NAHRUNG, 6, "verbacken") * 3 / 2, "Backhaus");
        }
        if (food > 3 && store.level(Good.KEKSE) < Numbers.PLENTY) {
            today.take(Good.NAHRUNG, 2, "verbacken");
            today.add(Good.KEKSE, today.effect(Effect.OFEN) > 0 ? 6 : 4, "Backhaus");
        }
    }

    private void forge(Today.Person person) {
        if (store.get(Good.METALL) == 0) {
            today.strain(person, Lack.WERKZEUG, 3);
        }
        // Was für einen Bau gedacht ist, kommt nicht ins Feuer
        int free = store.get(Good.METALL) - Construction.need(today, Good.METALL);
        if (store.get(Good.WERKZEUG) < Numbers.MOST_TOOLS && free > 0 && store.get(Good.HOLZ) > 3) {
            today.take(Good.METALL, 1, "geschmiedet");
            today.take(Good.HOLZ, 1, "geschmiedet");
            today.add(Good.WERKZEUG, 2, "Schmiede");
            return;
        }
        Good wanted = wanted();
        if (wanted != null) {
            today.add(wanted, output(wanted, person, false), "gesammelt");
        }
    }

    private void eat(List<Today.Person> people) {
        int portions = poor ? (place.heads() + 1) / 2 : place.heads();
        portions -= today.take(Good.BROT, portions, "gegessen");
        today.take(Good.NAHRUNG, portions, "gegessen");
        double left = place.foodDays();
        for (Today.Person person : people) {
            if (poor) {
                today.strain(person, Lack.SATT, 3);
                today.folk.felt(person.id(), Need.SATT, -30);
            } else if (left < 2) {
                today.strain(person, Lack.SATT, 2);
            } else {
                today.folk.felt(person.id(), Need.SATT, 40);
            }
            if (!today.has(Craft.BACKHAUS)) {
                today.strain(person, Lack.BROT, 1);
            }
        }
    }

    private void heat(List<Today.Person> people) {
        int every = today.terrain.snowy() ? Numbers.HEATING_EVERY / 2 : Numbers.HEATING_EVERY;
        if (today.day % every != 0) {
            return;
        }
        int houses = place.growth.fires((int) today.count(Craft.HAUS));
        int cold = houses - today.take(Good.HOLZ, houses, "verheizt");
        for (Today.Person person : people.subList(0, Math.min(people.size(), cold * 3))) {
            today.strain(person, Lack.KALT, 3);
            today.folk.felt(person.id(), Need.WARM, -40);
        }
    }

    /** Größere Orte müssen ihre Häuser pflegen. Der Heizvorrat bleibt liegen. */
    private void upkeep() {
        if (place.rank == Rank.WEILER || today.day % Numbers.UPKEEP_EVERY != 0) {
            return;
        }
        int buildings = (int) today.houses();
        today.take(Good.HOLZ, Math.min(buildings / 2, Math.max(0, store.get(Good.HOLZ) - today.reserve())), "Pflege");
        today.take(Good.STEIN, Math.min(buildings / 3, store.get(Good.STEIN) / 4), "Pflege");
    }
}
