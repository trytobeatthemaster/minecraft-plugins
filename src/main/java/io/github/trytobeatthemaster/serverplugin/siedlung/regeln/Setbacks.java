package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Rückschläge. Sie kosten Vorrat und ein paar Tage, nie ein Haus und nie jemanden. */
final class Setbacks {

    static final List<Strand> ALL = List.of(new Snow(), new Mice(), new Fire(), new Caravan(), new Prints(), new Cold());

    private static final int SHUT_DAYS = 4;
    private static final int BLAMED_AGAIN = 14;

    private Setbacks() {
    }

    private abstract static class Setback extends Strand {

        Setback(String id, Trace.Kind... echoes) {
            super(id, echoes);
        }

        @Override
        boolean setback() {
            return true;
        }

        /** Ein Zehntel oder ein Viertel eines Vorrats geht verloren. */
        static int lose(Today today, Good good, Grade grade, String why) {
            double share = switch (grade) {
                case ABGEWEHRT -> 0;
                case GLIMPFLICH -> 0.1;
                case TEUER -> 0.25;
            };
            return share == 0 ? 0 : today.take(good, Math.max(2, (int) (today.place.store.get(good) * share)), why);
        }

        void report(Today today, Tale tale, Grade grade, Trace.Kind kind, String note) {
            String outcome = grade.name().toLowerCase(Locale.ROOT);
            tell(today, tale, outcome);
            Folk.Moment moment = grade == Grade.ABGEWEHRT ? Folk.Moment.NEUIGKEIT : Folk.Moment.RUECKSCHLAG;
            today.mark(kind, moment, tale.one, tale.other, tale.building, note);
        }
    }

    private static final class Snow extends Setback {

        Snow() {
            super("schneelast", Trace.Kind.DACH, Trace.Kind.PFUSCH);
        }

        @Override
        boolean seasonal() {
            return true;
        }

        @Override
        boolean possible(Today today) {
            return Season.at(today.day) == Season.FROST && today.count(Craft.HAUS) >= 3;
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Building house = today.place.buildings.stream()
                .filter(building -> !building.ruin && today.realm.work(building).craft() == Craft.HAUS)
                .filter(building -> today.gives(building).effect(Effect.FEST) == 0)
                .min(Comparator.comparingInt(building -> building.built)).orElse(null);
            if (house == null) {
                return false;
            }
            tale.building = house.number();
            Today.Person one = today.best(person -> person.citizen().home == house.number(), person -> person.citizen().skill);
            tale.one = one != null ? one.id() : today.adults().getFirst().id();
            Today.Person other = friend(today, tale.one);
            tale.other = other == null ? null : other.id();
            return true;
        }

        @Override
        List<Boolean> guards(Today today) {
            return List.of(today.effect(Effect.FEST) > 0 || today.place.principles.contains("steile_daecher"),
                today.place.store.get(Good.HOLZ) >= 12, today.place.feuds.isEmpty());
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            int lost = lose(today, Good.HOLZ, grade, "Dach geflickt");
            if (grade == Grade.TEUER) {
                today.place.building(tale.building).ifPresent(house -> {
                    house.shutUntil = today.day + SHUT_DAYS;
                    today.changes.add(new Change.Shut(today.place.id(), house.number(), house.shutUntil));
                });
            }
            today.narrator.with("lasten", Patterns.loads(lost));
            report(today, tale, grade, Trace.Kind.DACH, "Schnee auf dem Dach");
            return grade.name();
        }
    }

    private static final class Mice extends Setback {

        Mice() {
            super("maeuse", Trace.Kind.KAROTTEN, Trace.Kind.NACHBAR);
        }

        @Override
        boolean possible(Today today) {
            return today.place.store.level(Good.NAHRUNG) > 0.45;
        }

        @Override
        List<Boolean> guards(Today today) {
            return List.of(today.has(Craft.LAGER), !today.place.cat.isEmpty(), today.place.feuds.isEmpty());
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            int lost = lose(today, Good.NAHRUNG, grade, "Mäuse");
            today.narrator.with("lasten", Patterns.loads(lost));
            if (today.place.cat.isEmpty()) {
                List<Phrases.Frame> names = Phrases.of("name.katze");
                today.place.cat = names.isEmpty() ? "Mieze" : today.luck.pick("katze", names).text();
                today.narrator.with("katze", today.place.cat);
                tell(today, tale, "katze");
                today.mark(Trace.Kind.KATZE, Folk.Moment.NEUIGKEIT, tale.one, null, 0, "eine Katze zog ein");
                return "KATZE";
            }
            today.narrator.with("katze", today.place.cat);
            report(today, tale, grade, Trace.Kind.KATZE, "Mäuse im Lager");
            return grade.name();
        }
    }

    private static final class Fire extends Setback {

        Fire() {
            super("feuer", Trace.Kind.FEHDE, Trace.Kind.BRAND);
        }

        private static Building place(Today today) {
            Building bakery = today.one(Craft.BACKHAUS);
            return bakery != null && (today.day % 2 == 0 || today.one(Craft.SCHMIEDE) == null) ? bakery
                : today.one(Craft.SCHMIEDE);
        }

        @Override
        boolean possible(Today today) {
            return place(today) != null && today.adults().size() >= 4;
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Building building = place(today);
            tale.building = building.number();
            Today.Person cook = today.best(person -> person.citizen().workplace == building.number(), person -> 0);
            tale.one = (cook != null ? cook : most(today, Trait.FLEISSIG, -1, null)).id();
            Today.Person suspect = today.best(person -> !person.id().equals(tale.one)
                && today.day - person.citizen().blamedOn > BLAMED_AGAIN, person -> -today.bond(tale.one, person.id()));
            tale.other = suspect == null ? null : suspect.id();
            return true;
        }

        @Override
        List<Boolean> guards(Today today) {
            return List.of(today.effect(Effect.WASSER) > 0, today.place.project == null || today.effect(Effect.WASSER) > 1,
                today.place.feuds.isEmpty());
        }

        @Override
        List<Craft> remedies() {
            return List.of(Craft.BRUNNEN);
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            int lost = lose(today, Good.NAHRUNG, grade, "Feuer") + lose(today, Good.BROT, grade, "Feuer");
            Today.Person culprit = today.best(person -> !person.id().equals(tale.one) && !person.id().equals(tale.other),
                person -> person.trait(Trait.ALBERN) + today.roll(person, "schuld"));
            today.narrator.with("lasten", Patterns.loads(lost));
            if (culprit != null) {
                today.narrator.with("c", culprit.name());
            }
            if (grade != Grade.ABGEWEHRT && tale.other != null) {
                // Der Verdacht klärt sich, ein Rest bleibt hängen
                today.place.citizen(tale.other).ifPresent(citizen -> citizen.blamedOn = today.day);
                today.folk.between(tale.other, tale.one, -14);
                Quarrels.check(today, tale.other, tale.one, "die Sache mit dem Feuer");
                today.folk.felt(tale.other, Need.SICHERHEIT, -15);
            }
            report(today, tale, grade, Trace.Kind.BRAND, "es hat gebrannt");
            return grade.name();
        }
    }

    private static final class Caravan extends Setback {

        Caravan() {
            super("karawane", Trace.Kind.HANDEL, Trace.Kind.PREIS);
        }

        @Override
        boolean possible(Today today) {
            return today.place.lately(Trace.Kind.HANDEL, today.day, 14) && !today.realm.others(today.place).isEmpty();
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person missing = today.best(person -> person.citizen().job == Job.HAENDLER, person -> 0);
            tale.one = (missing != null ? missing : most(today, Trait.MUTIG, 1, null)).id();
            Today.Person seeker = friend(today, tale.one);
            tale.other = seeker == null ? null : seeker.id();
            tale.neighbor = today.realm.nearest(today.place, today.luck).id();
            return tale.other != null;
        }

        @Override
        List<Boolean> guards(Today today) {
            Settlement neighbor = today.realm.nearest(today.place, today.luck);
            return List.of(today.effect(Effect.WEG) >= 2 || today.realm.route(today.place, neighbor).stage > 0,
                today.realm.relation(today.place, neighbor) >= 20, today.effect(Effect.WARNUNG) > 0);
        }

        @Override
        List<Craft> remedies() {
            return List.of(Craft.WEG, Craft.WACHTURM);
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            Good good = today.place.store.get(Good.METALL) >= 4 ? Good.METALL
                : today.place.store.get(Good.WOLLE) >= 4 ? Good.WOLLE : Good.HOLZ;
            today.narrator.with("lasten", Patterns.loads(lose(today, good, grade, "Karawane verirrt"))).with("ware", good.title());
            today.folk.between(tale.one, tale.other, 12);
            report(today, tale, grade, Trace.Kind.KARAWANE, "die Karawane war überfällig");
            return grade.name();
        }
    }

    private static final class Prints extends Setback {

        Prints() {
            super("spuren", Trace.Kind.SPUREN, Trace.Kind.FREMDE);
        }

        @Override
        boolean possible(Today today) {
            return today.effect(Effect.SCHUTZ) < 4;
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person one = most(today, Trait.MUTIG, -1, null);
            Today.Person other = one == null ? null : most(today, Trait.MUTIG, 1, one.id());
            tale.one = one == null ? null : one.id();
            tale.other = other == null ? null : other.id();
            return other != null;
        }

        @Override
        List<Boolean> guards(Today today) {
            return List.of(today.effect(Effect.WARNUNG) > 0, today.effect(Effect.LICHT) >= 2, today.effect(Effect.SCHUTZ) >= 2);
        }

        @Override
        List<Craft> remedies() {
            return List.of(Craft.WACHTURM, Craft.LATERNEN, Craft.MAUER);
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            today.narrator.with("lasten", Patterns.loads(lose(today, Good.NAHRUNG, grade, "in der Nacht verschwunden")));
            if (grade != Grade.ABGEWEHRT) {
                today.everyone().forEach(id -> today.folk.felt(id, Need.SICHERHEIT, -20));
            }
            report(today, tale, grade, Trace.Kind.SPUREN, "Spuren am Rand");
            return grade.name();
        }
    }

    private static final class Cold extends Setback {

        Cold() {
            super("schnupfen", Trace.Kind.GAST, Trace.Kind.FREMDE);
        }

        @Override
        boolean possible(Today today) {
            return today.beds() <= today.place.heads() && today.adults().size() >= Numbers.SMALL;
        }

        @Override
        List<Boolean> guards(Today today) {
            return List.of(today.effect(Effect.TREFFPUNKT) > 0, today.place.store.get(Good.NAHRUNG) >= 20,
                today.beds() > today.place.heads());
        }

        @Override
        List<Craft> remedies() {
            return List.of(Craft.STUBE, Craft.HAUS);
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            int sick = grade.ordinal() + (grade == Grade.TEUER ? 1 : 0);
            UUID first = tale.one;
            today.adults().stream().sorted(Comparator.comparing(person -> !person.id().equals(first))).limit(sick)
                .forEach(person -> person.citizen().sickUntil = today.day + 3);
            today.narrator.with("zahl", Patterns.number(sick));
            report(today, tale, grade, Trace.Kind.SCHNUPFEN, "der große Schnupfen");
            return grade.name();
        }
    }
}
