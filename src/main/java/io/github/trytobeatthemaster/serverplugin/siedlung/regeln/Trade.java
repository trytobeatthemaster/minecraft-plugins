package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Tausch zwischen Orten, ohne Taler. Wer viel hat, gibt ab, was dem anderen fehlt. Hat es kein Nachbar, geht jemand über
 * Land. So ist jeder Baustoff überall zu bekommen, auch in einem Ort ohne Nachbarn.
 */
final class Trade {

    private static final int ERRAND = 6;
    private static final int JOURNEY = 10;
    private static final int BY_CART = 4;
    /** Mehr trägt niemand über Land */
    private static final int OVERLAND = 2;
    private static final int SPARE = 10;
    private static final int DEAR = -25;

    private final Today today;
    private final Settlement place;

    Trade(Today today) {
        this.today = today;
        place = today.place;
    }

    void run() {
        Today.Person merchant = today.best(person -> person.citizen().job == Job.HAENDLER && !busy(person), person -> 0);
        if (merchant != null) {
            if (today.day - place.lastTrade >= 3) {
                travel(merchant, JOURNEY + BY_CART * today.effect(Effect.KARREN));
            }
        } else if (today.day - place.lastTrade >= 3 && pressing()) {
            Today.Person errand = today.best(person -> !busy(person), person -> person.trait(Trait.MUTIG)
                + person.trait(Trait.GESELLIG) + today.roll(person, "reise"));
            if (errand != null) {
                travel(errand, ERRAND);
            }
        }
    }

    private boolean busy(Today.Person person) {
        return today.crew.contains(person.id()) || person.citizen().sickUntil > today.day;
    }

    /** Ohne Markt geht nur jemand los, wenn wirklich etwas fehlt. */
    private boolean pressing() {
        Project project = place.gathering();
        if (project != null && today.day - project.since >= Numbers.FETCH_AFTER) {
            return true;
        }
        long strokes = today.adults().stream().flatMap(person -> person.citizen().strokes.stream())
            .filter(stroke -> stroke.lack() == Lack.SATT || stroke.lack() == Lack.WERKZEUG || stroke.lack() == Lack.KALT).count();
        return strokes >= 4;
    }

    private void travel(Today.Person who, int loads) {
        for (Good wanted : wanted()) {
            for (Settlement other : partners(wanted)) {
                if (exchange(who, other, wanted, loads)) {
                    place.lastTrade = today.day;
                    return;
                }
            }
            if ((wanted == Good.METALL || wanted == Good.WOLLE) && !produced(wanted)) {
                overland(who, wanted);
                place.lastTrade = today.day;
                return;
            }
        }
    }

    private List<Good> wanted() {
        List<Good> wanted = new ArrayList<>();
        for (Good good : Good.values()) {
            if (good.raw() && place.store.get(good) < enough(place, good)) {
                wanted.add(good);
            }
        }
        // Worauf ein Bau wartet, geht vor
        wanted.sort(Comparator.comparing((Good good) -> place.store.get(good) >= Construction.need(today, good))
            .thenComparingDouble(good -> place.store.get(good) / (double) enough(place, good)));
        return wanted;
    }

    /** Darunter fehlt es. Laufende Vorhaben zählen mit. */
    private int enough(Settlement place, Good good) {
        Project project = place.gathering();
        int need = project == null ? 0 : Construction.cost(today, project).of(good);
        return switch (good) {
            case NAHRUNG -> 2 * place.heads();
            case METALL -> Math.max(need, 5);
            case WOLLE -> Math.max(need, 6);
            default -> need + 8;
        };
    }

    private static int surplus(Settlement place, Good good) {
        return switch (good) {
            case NAHRUNG -> place.store.get(good) - 4 * place.heads();
            case METALL -> place.store.get(good) - 5;
            case KEKSE -> place.store.get(good) - place.heads();
            default -> place.store.get(good) - SPARE;
        };
    }

    private List<Settlement> partners(Good good) {
        List<Settlement> partners = new ArrayList<>(today.realm.others(place));
        partners.removeIf(other -> surplus(other, good) <= 0);
        partners.sort(Comparator.comparingDouble((Settlement other) -> surplus(other, good)
            + today.realm.relation(place, other) / 4.0).reversed());
        return partners;
    }

    private boolean exchange(Today.Person who, Settlement other, Good wanted, int loads) {
        Good gift = gift(wanted, other);
        if (gift == null) {
            return false;
        }
        double price = (wanted == other.nature().strong() || wanted == Good.METALL ? 2 : 1)
            * (today.realm.relation(place, other) < DEAR || today.realm.toll(place, other) ? 1.25 : 1);
        int given = Math.min(loads, surplus(place, gift));
        int gotten = Math.min((int) Math.max(1, given / price), surplus(other, wanted));
        given = Math.max(1, Math.min(given, (int) Math.ceil(gotten * price)));
        today.take(gift, given, "Tausch mit " + other.name());
        other.store.add(gift, given);
        other.store.take(wanted, gotten);
        today.add(wanted, gotten, "Tausch mit " + other.name());
        today.changes.add(new Change.Travelled(place.id(), other.id(), who.id(), gift, given, wanted, gotten));
        today.mark(Trace.Kind.HANDEL, 5);
        other.trace(new Trace(0, Trace.Kind.HANDEL, null, null, 0, today.day, 5));
        today.realm.counters().add(Counters.What.HANDEL);
        today.realm.befriend(place, other, 1);
        meet(who, other);
        today.realm.travelled(today, other, who.id());
        return true;
    }

    /** Wovon am meisten übrig ist. null, wenn nichts übrig ist oder der andere davon genug hat. */
    private Good gift(Good wanted, Settlement other) {
        Good gift = null;
        for (Good good : List.of(Good.NAHRUNG, Good.HOLZ, Good.STEIN, Good.WOLLE, Good.METALL, Good.KEKSE)) {
            if (good != wanted && surplus(place, good) > 0 && (other == null || other.store.level(good) < Numbers.PLENTY)
                && (gift == null || surplus(place, good) > surplus(place, gift))) {
                gift = good;
            }
        }
        return gift;
    }

    /** Weit weg gibt es alles, aber wenig und teuer. Wer nichts übrig hat, arbeitet dort einen Tag dafür. */
    private void overland(Today.Person who, Good wanted) {
        Good gift = gift(wanted, null);
        int given = gift == null ? 0 : Math.min(2 * OVERLAND, surplus(place, gift));
        int gotten = Math.max(1, given / 2);
        if (gift != null) {
            today.take(gift, given, "über Land");
        }
        today.add(wanted, gotten, "über Land");
        today.changes.add(new Change.Travelled(place.id(), "", who.id(), gift, given, wanted, gotten));
        if (Construction.need(today, wanted) > 0) {
            today.narrator.about(who.id(), null).with("ware", wanted.title()).with("bau", noun(place.gathering()))
                .write(false, "ueberland");
        }
    }

    private Noun noun(Project project) {
        return today.realm.noun(place, project.motion());
    }

    private boolean produced(Good good) {
        for (Job job : Job.values()) {
            if (job.good() == good && today.workers(job) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Unterwegs lernt man Leute kennen. Später weiß man, wohin man ziehen könnte. */
    private void meet(Today.Person who, Settlement other) {
        List<Citizen> hosts = List.copyOf(other.citizens());
        if (!hosts.isEmpty()) {
            Citizen host = today.luck.pick("gastgeber", hosts);
            today.folk.between(who.id(), host.id(), 6);
        }
    }
}
