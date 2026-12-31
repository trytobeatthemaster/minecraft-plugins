package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.Comparator;
import java.util.List;

/** Fäden aus Streit, Handel und Nachbarschaft. */
final class Frictions {

    static final List<Strand> ALL = List.of(new Crooked(), new SoupWar(), new Prices(), new Neighbor(), new Bakeoff(),
        new Carrots());

    private Frictions() {
    }

    /** Der schiefe Bau: richten oder behalten. */
    private static final class Crooked extends Strand {

        Crooked() {
            super("schief", Trace.Kind.PFUSCH);
        }

        @Override
        boolean possible(Today today) {
            return today.place.lately(Trace.Kind.PFUSCH, today.day, 24) && target(today) != null;
        }

        private static Building target(Today today) {
            return today.place.buildings.stream().filter(building -> !building.flaw.isEmpty())
                .reduce((first, last) -> last).orElse(null);
        }

        @Override
        List<String> motives() {
            return List.of("behalten", "gerichtet");
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Building building = target(today);
            tale.building = building.number();
            tale.one = building.builders.stream().filter(id -> today.person(id) != null).findFirst()
                .orElse(today.adults().getFirst().id());
            Today.Person critic = most(today, Trait.ALBERN, -1, tale.one);
            tale.other = critic == null ? null : critic.id();
            tale.motive = leaning(today, Trait.ALBERN, "schief") ? "behalten" : "gerichtet";
            return critic != null;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            Building building = today.place.building(tale.building).orElse(null);
            if (building == null) {
                return "";
            }
            today.narrator.with("fehler", building.flaw);
            boolean kept = tale.motive.equals("behalten");
            if (kept) {
                cheer(today, 15);
            } else {
                today.take(Good.HOLZ, 2, "gerichtet");
            }
            tell(today, tale, tale.motive);
            building.flaw = "";
            today.folk.between(tale.one, tale.other, kept ? -4 : -8);
            today.mark(kept ? Trace.Kind.SCHIEF : Trace.Kind.BAU, Folk.Moment.NEUIGKEIT, tale.one, tale.other, tale.building,
                "der schiefe Bau");
            return tale.motive;
        }
    }

    private static final class SoupWar extends Strand {

        SoupWar() {
            super("suppenkrieg", Trace.Kind.FEHDE, Trace.Kind.LOEFFEL, Trace.Kind.KAROTTEN);
        }

        @Override
        boolean possible(Today today) {
            return today.has(Craft.BACKHAUS) && today.adults().size() >= 9;
        }

        @Override
        List<String> motives() {
            return List.of("vertragen", "gespalten");
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person one = today.best(person -> person.citizen().job == Job.BAECKER, person -> 0);
            one = one != null ? one : most(today, Trait.GESELLIG, 1, null);
            Today.Person other = rival(today, one.id());
            tale.one = one.id();
            tale.other = other.id();
            tale.motive = leaning(today, Trait.GROSSZUEGIG, "suppe") ? "vertragen" : "gespalten";
            return true;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            boolean peace = tale.motive.equals("vertragen");
            today.take(Good.NAHRUNG, 4, "zwei Töpfe Suppe");
            cheer(today, 20);
            today.folk.between(tale.one, tale.other, peace ? 15 : -12);
            if (!peace) {
                Quarrels.check(today, tale.one, tale.other, "die Sache mit der Suppe");
            }
            tell(today, tale, tale.motive);
            today.mark(Trace.Kind.SUPPE, Folk.Moment.NEUIGKEIT, tale.one, tale.other, 0, "der Suppenkrieg");
            return tale.motive;
        }
    }

    private static final class Prices extends Strand {

        Prices() {
            super("preiskrach", Trace.Kind.PREIS, Trace.Kind.KARAWANE);
        }

        @Override
        boolean possible(Today today) {
            return today.place.lately(Trace.Kind.HANDEL, today.day, 20) && partner(today) != null;
        }

        private static Settlement partner(Today today) {
            return today.realm.others(today.place).stream()
                .filter(other -> today.realm.relation(today.place, other) < 20)
                .filter(other -> today.realm.route(today.place, other).journeys > 0).findFirst().orElse(null);
        }

        @Override
        List<String> motives() {
            return List.of("kuchen", "umweg");
        }

        @Override
        boolean cast(Today today, Tale tale) {
            super.cast(today, tale);
            tale.neighbor = partner(today).id();
            tale.motive = today.place.store.get(Good.KEKSE) >= 4 ? "kuchen" : "umweg";
            return tale.one != null;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            Settlement other = today.realm.find(tale.neighbor);
            boolean cake = tale.motive.equals("kuchen") && today.take(Good.KEKSE, 4, "als Entschuldigung") > 0;
            today.realm.befriend(today.place, other, cake ? 12 : -10);
            String outcome = cake ? "kuchen" : "umweg";
            tell(today, tale, outcome);
            today.mark(Trace.Kind.PREIS, Folk.Moment.NEUIGKEIT, tale.one, null, 0, "Streit um Preise");
            other.trace(new Trace(0, Trace.Kind.PREIS, null, null, 0, today.day, 20));
            return outcome;
        }
    }

    /** Wer hat, gibt. Hilfe schafft Freundschaft und Schuld. */
    private static final class Neighbor extends Strand {

        Neighbor() {
            super("nachbar", Trace.Kind.KARAWANE, Trace.Kind.SCHULD);
        }

        private static Settlement needy(Today today) {
            return today.realm.others(today.place).stream().filter(other -> other.foodDays() < 3.2)
                .min(Comparator.comparingDouble(Settlement::foodDays)).orElse(null);
        }

        @Override
        boolean possible(Today today) {
            return today.place.foodDays() > 3.8 && needy(today) != null;
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person one = most(today, Trait.GROSSZUEGIG, 1, null);
            Today.Person other = most(today, Trait.GROSSZUEGIG, -1, one.id());
            tale.one = one.id();
            tale.other = other == null ? null : other.id();
            tale.neighbor = needy(today).id();
            return true;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            Settlement other = today.realm.find(tale.neighbor);
            int given = today.take(Good.NAHRUNG, Math.min(12, today.place.store.get(Good.NAHRUNG) / 4), "für " + other.name());
            other.store.add(Good.NAHRUNG, given);
            today.realm.befriend(today.place, other, 15);
            boolean repaid = today.place.trace(Trace.Kind.SCHULD, today.day, 200).filter(debt -> debt.weight() > 0)
                .isPresent() && today.realm.owes(today.place, other);
            today.narrator.with("zahl", given);
            tell(today, tale, repaid ? "beglichen" : "geholfen");
            today.realm.settleDebt(today.place, other, repaid);
            today.mark(Trace.Kind.NACHBAR, Folk.Moment.NEUIGKEIT, tale.one, null, 0, "Hilfe für " + other.name());
            other.trace(new Trace(0, Trace.Kind.SCHULD, null, null, 0, today.day, 30));
            return repaid ? "beglichen" : "geholfen";
        }
    }

    private static final class Bakeoff extends Strand {

        Bakeoff() {
            super("wettbacken", Trace.Kind.SUPPE, Trace.Kind.LOEFFEL);
        }

        @Override
        boolean possible(Today today) {
            return today.place.store.get(Good.KEKSE) >= 8 && partner(today) != null;
        }

        private static Settlement partner(Today today) {
            return today.realm.others(today.place).stream().filter(other -> other.store.get(Good.KEKSE) >= 4).findFirst()
                .orElse(null);
        }

        @Override
        boolean cast(Today today, Tale tale) {
            Today.Person baker = today.best(person -> person.citizen().job == Job.BAECKER, person -> 0);
            tale.one = (baker != null ? baker : most(today, Trait.GROSSZUEGIG, 1, null)).id();
            tale.neighbor = partner(today).id();
            return true;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            Settlement other = today.realm.find(tale.neighbor);
            today.take(Good.KEKSE, 6, "Wettbacken");
            cheer(today, 25);
            double chance = 0.5 + (today.effect(Effect.OFEN) > 0 ? 0.15 : 0);
            boolean won = today.luck.chance("löffel", chance);
            boolean defended = won && today.place.id().equals(today.realm.state().spoon);
            today.realm.state().spoon = won ? today.place.id() : other.id();
            today.realm.befriend(today.place, other, won ? -4 : -8);
            String outcome = defended ? "verteidigt" : won ? "gewonnen" : "verloren";
            tell(today, tale, outcome);
            today.mark(Trace.Kind.LOEFFEL, Folk.Moment.FEST, tale.one, null, 0, "das Wettbacken");
            other.trace(new Trace(0, Trace.Kind.LOEFFEL, null, null, 0, today.day, 30));
            return outcome;
        }
    }

    private static final class Carrots extends Strand {

        Carrots() {
            super("lieferung", Trace.Kind.PREIS, Trace.Kind.HANDEL);
        }

        @Override
        boolean possible(Today today) {
            return today.place.lately(Trace.Kind.HANDEL, today.day, 14);
        }

        @Override
        List<String> motives() {
            return List.of("suppe", "schneemaenner");
        }

        @Override
        boolean cast(Today today, Tale tale) {
            boolean cast = super.cast(today, tale);
            boolean snow = Season.at(today.day) == Season.FROST || Season.at(today.day) == Season.LICHTER;
            tale.motive = snow && leaning(today, Trait.ALBERN, "karotten") ? "schneemaenner" : "suppe";
            tale.neighbor = today.realm.nearest(today.place, today.luck).id();
            return cast;
        }

        @Override
        String end(Today today, Tale tale, Grade grade) {
            boolean soup = tale.motive.equals("suppe");
            if (soup) {
                today.add(Good.NAHRUNG, 10, "Karotten");
            }
            cheer(today, soup ? 5 : 25);
            tell(today, tale, tale.motive);
            today.mark(Trace.Kind.KAROTTEN, Folk.Moment.NEUIGKEIT, tale.one, null, 0, "vierzig Säcke Karotten");
            return tale.motive;
        }
    }
}
