package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.List;
import java.util.UUID;

/** Kleine Seltsamkeiten, die einem Ort sein Gesicht geben. */
final class Wonders {

    static final List<Strand> ALL = List.of(new Stranger(), new Lesson(), new Goat(), new Slide(), new Elf(), new OldRoad());

    private Wonders() {
    }

    private static final class Stranger extends Strand {

        Stranger() {
            super("fremde", Trace.Kind.FORTGANG, Trace.Kind.FREMDE);
        }

        @Override
        boolean possible(Today today) {
            return today.beds() > today.place.heads();
        }

        @Override
        List<String> motives() {
            return List.of("bleibt", "weiter");
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person host = most(today, Trait.GESELLIG, 1, null);
            tale.one = host.id();
            Today.Person wary = most(today, Trait.MUTIG, -1, host.id());
            tale.other = wary == null ? null : wary.id();
            tale.motive = today.place.heads() < Ranks.mostPeople(today) && today.place.foodDays() > 2.5
                && today.luck.chance("fremde", 0.5) ? "bleibt" : "weiter";
            return true;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            String outcome = tale.motive;
            if (outcome.equals("bleibt")) {
                UUID guest = today.place.heads() < Ranks.mostPeople(today) ? new Comings(today).arrive() : null;
                if (guest == null) {
                    outcome = "weiter";
                } else {
                    today.narrator.with("gast", today.folk.mind(guest).name());
                    today.folk.between(guest, tale.one, 20);
                    today.place.trace(new Trace(0, Trace.Kind.GAST, guest, null, 0, today.day, 20));
                }
            }
            tell(today, tale, outcome);
            today.mark(Trace.Kind.FREMDE, Folk.Moment.NEUIGKEIT, tale.one, tale.other, 0, "jemand stand am Tor");
            return outcome;
        }
    }

    private static final class Lesson extends Strand {

        Lesson() {
            super("lehre", Trace.Kind.LEHRE, Trace.Kind.GAST);
        }

        @Override
        boolean possible(Today today) {
            return today.adults().stream().anyMatch(person -> person.citizen().skill >= 1.5);
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person master = today.best(person -> true, person -> person.citizen().skill);
            Today.Person pupil = today.best(person -> person != master, person -> today.roll(person, "lehre")
                - person.citizen().skill);
            tale.one = master.id();
            tale.other = pupil == null ? null : pupil.id();
            return pupil != null;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            today.place.citizen(tale.other).ifPresent(pupil -> pupil.skill = Math.min(4, pupil.skill + 1));
            today.folk.between(tale.one, tale.other, 10);
            tell(today, tale, "gelernt");
            today.mark(Trace.Kind.LEHRE, Folk.Moment.NEUIGKEIT, tale.one, tale.other, 0, "hat etwas gelernt");
            return "gelernt";
        }
    }

    private static final class Goat extends Strand {

        Goat() {
            super("ziege", Trace.Kind.SCHIEF, Trace.Kind.ZIEGE);
        }

        @Override
        boolean possible(Today today) {
            return today.has(Craft.SCHAEFEREI);
        }

        @Override
        List<String> motives() {
            return List.of("dachgarten", "leiter");
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Building roof = today.place.trace(Trace.Kind.SCHIEF, today.day, 300)
                .flatMap(trace -> today.place.building(trace.building())).orElseGet(() -> {
                    List<Building> houses = today.place.buildings.stream()
                        .filter(building -> today.realm.work(building).land()).toList();
                    return today.luck.pick("dach", houses);
                });
            tale.building = roof.number();
            Today.Person herder = today.best(person -> person.citizen().job == Job.HIRTE, person -> 0);
            tale.one = (herder != null ? herder : most(today, Trait.MUTIG, 1, null)).id();
            Today.Person other = most(today, Trait.ALBERN, 1, tale.one);
            tale.other = other == null ? null : other.id();
            tale.motive = leaning(today, Trait.ALBERN, "ziege") ? "dachgarten" : "leiter";
            return true;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            if (today.place.goat.isEmpty()) {
                List<Phrases.Frame> names = Phrases.of("name.ziege");
                today.place.goat = names.isEmpty() ? "Meckerlotte" : today.luck.pick("ziege", names).text();
            }
            today.narrator.with("ziege", today.place.goat);
            cheer(today, 20);
            tell(today, tale, tale.motive);
            today.mark(Trace.Kind.ZIEGE, Folk.Moment.NEUIGKEIT, tale.one, tale.other, tale.building, "die Ziege auf dem Dach");
            return tale.motive;
        }
    }

    private static final class Slide extends Strand {

        Slide() {
            super("rutsche", Trace.Kind.DACH, Trace.Kind.RUTSCHE);
        }

        @Override
        boolean possible(Today today) {
            return Season.at(today.day) == Season.FROST || Season.at(today.day) == Season.LICHTER;
        }

        @Override
        List<String> motives() {
            return List.of("bahn", "schild");
        }

        @Override
        boolean cast(Today today, Tale tale) {
            boolean cast = super.cast(today, tale);
            Today.Person other = most(today, Trait.ALBERN, -1, tale.one);
            tale.other = other == null ? null : other.id();
            tale.motive = leaning(today, Trait.ALBERN, "rutsche") ? "bahn" : "schild";
            return cast && other != null;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            cheer(today, tale.motive.equals("bahn") ? 25 : 8);
            tell(today, tale, tale.motive);
            today.mark(Trace.Kind.RUTSCHE, Folk.Moment.NEUIGKEIT, tale.one, tale.other, 0, "die Rutschpartie");
            return tale.motive;
        }
    }

    private static final class Elf extends Strand {

        Elf() {
            super("wichtel", Trace.Kind.LEHRE, Trace.Kind.WICHTEL);
        }

        @Override
        boolean possible(Today today) {
            return Season.at(today.day) == Season.LICHTER;
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Building building = today.place.buildings.stream().filter(known -> !known.flaw.isEmpty()).findFirst()
                .orElseGet(() -> today.luck.pick("wichtel", today.place.buildings));
            tale.building = building.number();
            return super.cast(today, tale);
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            Building building = today.place.building(tale.building).orElse(null);
            boolean repaired = building != null && !building.flaw.isEmpty();
            if (repaired) {
                today.narrator.with("fehler", building.flaw);
                building.flaw = "";
            } else {
                today.add(Good.WERKZEUG, 2, "vom Wichtel liegen gelassen");
            }
            cheer(today, 15);
            tell(today, tale, repaired ? "repariert" : "umgeraeumt");
            today.mark(Trace.Kind.WICHTEL, Folk.Moment.NEUIGKEIT, tale.one, null, tale.building, "ein Wichtel war da");
            return repaired ? "repariert" : "umgeraeumt";
        }
    }

    private static final class OldRoad extends Strand {

        OldRoad() {
            super("strasse", Trace.Kind.STRASSE, Trace.Kind.KARAWANE);
        }

        @Override
        boolean possible(Today today) {
            return today.effect(Effect.WEG) > 0 || today.count(Craft.STEINBRUCH) > 0;
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person digger = today.best(person -> person.citizen().job == Job.STEIN, person -> today.roll(person, "grabung"));
            tale.one = (digger != null ? digger : most(today, Trait.FLEISSIG, 1, null)).id();
            Settlement near = today.realm.nearest(today.place, today.luck);
            tale.neighbor = near == null ? "" : near.id();
            tale.motive = near != null && today.luck.chance("strasse", 0.5) ? "abkuerzung" : "fund";
            return true;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            if (tale.motive.equals("abkuerzung")) {
                Route route = today.realm.route(today.place, today.realm.find(tale.neighbor));
                route.stage = Math.min(Route.MOST, route.stage + 1);
            } else {
                today.add(Good.STEIN, 8, "alte Straße");
            }
            tell(today, tale, tale.motive);
            today.mark(Trace.Kind.STRASSE, Folk.Moment.NEUIGKEIT, tale.one, null, 0, "die alte Straße");
            return tale.motive;
        }
    }
}
