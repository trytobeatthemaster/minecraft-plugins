package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mood;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.Map;

/** Abends macht jeder höchstens einen Strich bei dem, was ihn heute am meisten gestört hat. */
final class Evening {

    private static final double SCARCE = 0.6;
    /** So viel Metall reicht für jeden Bau, auch wenn mehr ins Lager passt. Kein Stollen auf Vorrat */
    private static final int AMPLE_METAL = 20;
    private static final int FRIGHT_LASTS = 10;

    private final Today today;
    private final Settlement place;

    Evening(Today today) {
        this.today = today;
        place = today.place;
    }

    void run() {
        int people = today.adults().size();
        int light = today.effect(Effect.LICHT);
        int ways = today.effect(Effect.WEG);
        int watch = today.effect(Effect.WARNUNG) + today.effect(Effect.SCHUTZ) / 2;
        boolean stage = today.effect(Effect.TREFFPUNKT) > 0;
        boolean afraid = place.lately(Trace.Kind.SPUREN, today.day, FRIGHT_LASTS) && watch < 1 + place.rank.ordinal();
        for (Today.Person person : today.adults()) {
            if (light * 6 < people && person.trait(Trait.MUTIG) <= 0) {
                today.strain(person, Lack.DUNKEL, 1);
            }
            if (ways * 7 < people && farFromWork(person)) {
                today.strain(person, Lack.WEG, 1);
            }
            if (afraid) {
                today.strain(person, Lack.ANGST, 2);
            }
            if (today.hurries() && person.citizen().job == null && today.day - person.citizen().since >= Growth.IDLE_AFTER) {
                today.strain(person, Lack.ARBEIT, 2);
            }
            if (today.mood(person).compareTo(Mood.ZUFRIEDEN) < 0 || !stage && person.trait(Trait.GESELLIG) > 0) {
                today.strain(person, Lack.LANGEWEILE, place.rank == Rank.WEILER || stage ? 1 : 2);
            }
        }
        missingMaterial();
        today.adults().forEach(this::choose);
    }

    private boolean farFromWork(Today.Person person) {
        Citizen citizen = person.citizen();
        Building work = place.building(citizen.workplace).orElse(null);
        Building home = place.building(citizen.home).orElse(null);
        return work != null && home != null && work.distance(home.x(), home.z()) > 24;
    }

    private void missingMaterial() {
        Project project = place.project;
        if (project != null && project.phase == Project.Phase.SAMMELN && today.day - project.since > Numbers.SCARCE_AFTER) {
            today.adults().stream().filter(person -> project.inFavor.contains(person.id()))
                .forEach(person -> today.strain(person, Lack.BAUSTOFF, 2));
            return;
        }
        Good scarcest = Good.HOLZ;
        for (Good good : Cost.GOODS) {
            scarcest = place.store.level(good) < place.store.level(scarcest) ? good : scarcest;
        }
        if ((project == null || today.hurries()) && place.store.level(scarcest) < SCARCE
            && (scarcest != Good.METALL || place.store.get(scarcest) < AMPLE_METAL)) {
            place.missed = scarcest;
            // Wer keine Aufgabe hat, sieht am ehesten, wo eine wäre
            today.adults().stream().filter(person -> person.citizen().job == null)
                .forEach(person -> today.strain(person, Lack.BAUSTOFF, 2));
        }
    }

    private void choose(Today.Person person) {
        Lack worst = null;
        double most = 0;
        for (Map.Entry<Lack, Integer> strain : today.strains(person).entrySet()) {
            Lack lack = strain.getKey();
            double weight = strain.getValue() + (lack.suits(person.trait(lack.trait())) > 0 ? 1 : 0)
                + 0.3 * today.roll(person, lack.name());
            if (weight > most) {
                most = weight;
                worst = lack;
            }
        }
        person.citizen().forget(today.day);
        if (worst != null) {
            person.citizen().mark(worst, today.strains(person).get(worst), today.day);
        }
    }
}
