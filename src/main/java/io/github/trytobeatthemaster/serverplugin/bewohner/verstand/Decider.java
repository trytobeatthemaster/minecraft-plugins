package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice.Reason;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Vergibt Punkte und wählt die beste Handlung. Alle Gewichte stehen hier. */
final class Decider {

    /** Darunter lohnt sich nichts, dann ist Vanilla-Zeit. */
    private static final double THRESHOLD = 25;
    /** Wer keine Arbeit hat, macht auch etwas, das sich kaum lohnt. Sonst stünde das halbe Dorf herum */
    private static final double IDLE_THRESHOLD = 5;

    private static final double PLAN = 30;
    private static final double PERSONAL = 20;
    private static final double NEED = 60;
    private static final double ERRAND = 50;
    private static final double INVITED = 25;
    /** Persönlich angesprochen zu werden schlägt man selten aus */
    private static final double INVITED_ALONE = 40;
    /** Für so lange Runden lässt niemand die Arbeit liegen, auch nicht auf Einladung */
    private static final int LONG_ROUND = 40 * 20;
    private static final double REPEAT = 40;
    private static final double REPEAT_HALF_LIFE = 4 * 60 * 20;
    private static final double VILLAGE_SIZE = 10;
    private static final double PER_BLOCK = 0.5;
    private static final double CHANCE = 10;

    private Decider() {
    }

    static double threshold(Mind mind) {
        return mind.idler() ? IDLE_THRESHOLD : THRESHOLD;
    }

    /** Bestes Ergebnis, auch wenn es unter der Schwelle liegt. null, wenn gar nichts infrage kommt. */
    static Choice best(Mind mind, Situation now, Village village, Will will) {
        Choice best = null;
        for (Deed deed : Deeds.ALL) {
            Choice choice = deed.fits(now.section()) ? weigh(deed, mind, now, village, will) : null;
            if (choice != null && (best == null || beats(choice, best))) {
                best = choice;
            }
        }
        return best;
    }

    /** Treffen und Alltag messen sich an Punkten, alles darüber am Rang. */
    private static boolean beats(Choice a, Choice b) {
        Priority first = a.deed().priority().above(Priority.TREFFEN) ? a.deed().priority() : Priority.TREFFEN;
        Priority second = b.deed().priority().above(Priority.TREFFEN) ? b.deed().priority() : Priority.TREFFEN;
        return first == second ? a.score() > b.score() : first.above(second);
    }

    private static Choice weigh(Deed deed, Mind mind, Situation now, Village village, Will will) {
        List<Reason> reasons = new ArrayList<>(8);
        Gathering open = deed.shared() && deed.welcomes(mind) ? village.invitation(deed, mind.id(), now) : null;
        if (!will.allows(deed, now, open != null) || open != null && now.working() && deed.ticks() > LONG_ROUND) {
            return null;
        }
        UUID partner = null;
        Point place;
        if (open != null) {
            place = open.place();
            reasons.add(new Reason("Eingeladen", deed.pair() ? INVITED_ALONE : INVITED));
        } else {
            if (!deed.possible(mind, now) || deed.shared() && !village.mayStart(deed, now, mind.id())) {
                return null;
            }
            place = now.spots().get(deed.where());
            if (deed.pair()) {
                Situation.Neighbor best = partner(deed, mind, now, will);
                if (best == null) {
                    return null;
                }
                partner = best.id();
                place = best.at();
                reasons.add(new Reason("Freundschaft", mind.bonds().value(partner) / 10));
            } else if (deed.shared() && now.neighbors().stream().filter(deed::welcomes).count() < deed.min() - 1) {
                return null;
            }
        }
        if (place == null || will.blocked(place, now.now())) {
            return null;
        }
        if (deed.id().equals(mind.plan().at(now.section()))) {
            reasons.add(new Reason("Plan " + now.section().title(), PLAN));
        }
        if (mind.plan().wishes(deed.id(), now.section())) {
            reasons.add(new Reason("Eigener Wunsch", PERSONAL));
        }
        reasons.add(need(deed, mind));
        reasons.add(errand(deed, mind, partner, now));
        reasons.add(new Reason(deed.urgeName(), deed.urge(mind, now)));
        reasons.add(new Reason("Wesen", deed.appeal(mind.traits())));
        reasons.add(new Reason("Wiederholung", -repeat(now.now() - will.lastDone(deed))));
        if (open == null && !deed.isSpontaneous()) {
            // In einem großen Dorf dürfen mehrere dasselbe tun
            double crowd = Math.min(1, VILLAGE_SIZE / (1 + now.neighbors().size()));
            reasons.add(new Reason("Im Dorf schon gesehen", -repeat(now.now() - village.lastDone(deed)) / 2 * crowd));
        }
        reasons.add(new Reason("Weg", -PER_BLOCK * now.here().distance(place)));
        reasons.add(new Reason("Zufall", CHANCE * (Dice.roll(mind.id(), deed.id(), now.now() / Will.THINK_TICKS) - 0.5)));
        double score = 0;
        for (Reason reason : reasons) {
            score += reason.points();
        }
        return new Choice(deed, place, partner, open, score, reasons);
    }

    private static Situation.Neighbor partner(Deed deed, Mind mind, Situation now, Will will) {
        Situation.Neighbor best = null;
        double bestValue = Double.NEGATIVE_INFINITY;
        for (Situation.Neighbor other : now.neighbors()) {
            if (!deed.suits(mind, other) || will.blocked(other.at(), now.now())) {
                continue;
            }
            double value = mind.bonds().value(other.id()) / 5 - other.distance()
                + (mind.errand(deed.id(), other.id()) == null ? 0 : ERRAND)
                + CHANCE * Dice.roll(mind.id(), other.id().toString(), now.now() / Will.THINK_TICKS);
            if (value > bestValue) {
                best = other;
                bestValue = value;
            }
        }
        return best;
    }

    private static Reason need(Deed deed, Mind mind) {
        Need strongest = Need.SATT;
        double points = 0;
        for (Map.Entry<Need, Integer> feed : deed.feeds().entrySet()) {
            double lack = mind.needs().lack(feed.getKey());
            if (feed.getValue() > 0 && NEED * lack * lack > points) {
                strongest = feed.getKey();
                points = NEED * lack * lack;
            }
        }
        return new Reason(strongest.lack(), points);
    }

    private static Reason errand(Deed deed, Mind mind, UUID partner, Situation now) {
        Errand errand = mind.errand(deed.id(), partner);
        return errand == null ? new Reason("Vorhaben", 0)
            : new Reason("Vorhaben: " + errand.why(), ERRAND * errand.urgency(now.villageTime()));
    }

    private static double repeat(long ago) {
        return REPEAT * Math.pow(0.5, ago / REPEAT_HALF_LIFE);
    }
}
