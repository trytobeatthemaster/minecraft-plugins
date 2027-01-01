package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Einziger Weg ins Gedächtnis und zu den Freundschaften. Alles, was ein Spieler auslöst, braucht einen {@link Actor}.
 * Den bekommt nur, wer wirklich spielt. Befehle, MCP, Kreativmodus und Probeläufe haben keinen.
 */
public final class Chronicle {

    private static final double WITNESS_WEIGHT = 0.5;
    private static final double HEARSAY_BOND = 0.25;
    private static final double FRIGHT = 25;
    private static final int MAX_TELLERS = 3;
    private static final double FAMILY = 60;
    private static final int KNOWN_RUNS = 100;
    static final String SORRY = "hat sich entschuldigt";
    private static final double AMENDS = 8;

    private static final double RECONCILED = 18;

    private final VillageClock clock;
    private long nextIncident;
    private final Set<String> runs;

    /**
     * @param nextIncident gespeichert vom letzten Mal, damit Nummern nie doppelt vergeben werden
     * @param runs         schon gemerkte Ereignisse
     */
    public Chronicle(VillageClock clock, long nextIncident, Collection<String> runs) {
        this.clock = clock;
        this.nextIncident = nextIncident;
        this.runs = new LinkedHashSet<>(runs);
    }

    public long nextIncident() {
        return nextIncident;
    }

    public List<String> runs() {
        return List.copyOf(runs);
    }

    /**
     * Verteilt einen Vorfall an alle, die ihn erlebt oder gesehen haben.
     *
     * @param affected wen es betrifft, null wenn niemanden oder tot
     * @param eyes     Augenzeugen, dürfen den Betroffenen enthalten
     * @return Nummer des Vorfalls, sie steht in allen Erinnerungen daran
     */
    public long witnessed(Incident incident, Point place, Mind affected, Collection<Mind> eyes) {
        long number = nextIncident++;
        Set<Mind> all = new LinkedHashSet<>(eyes);
        if (affected != null) {
            all.add(affected);
        }
        Topic topic = incident.topic();
        for (Mind mind : all) {
            boolean close = mind == affected || mind.id().equals(incident.doer())
                || incident.whom() != null && (mind.id().equals(incident.whom()) || mind.bonds().family(incident.whom()));
            UUID who = incident.player() != null ? incident.player().id() : incident.doer();
            Memory memory = new Memory(number, topic, who, incident.player() != null, incident.whom(), place, clock.time(),
                topic.weight() * (close ? 1 : WITNESS_WEIGHT), 0, null, 1, incident.note());
            mind.memories().add(memory, clock.time());
            if (topic.reason() != null) {
                mind.bonds().change(who, true, close ? topic.bond() : topic.witnessBond(), topic.reason(), clock.day());
            }
            if (topic.bad()) {
                mind.needs().add(Need.SICHERHEIT, -FRIGHT * (close ? 1 : WITNESS_WEIGHT));
            }
        }
        return number;
    }

    /** Zwei Bewohner stehen danach anders zueinander, beide gleich. Wie viel davon ankommt, begrenzt der Grund. */
    public void between(Mind one, Mind other, double change, BondReason why) {
        one.bonds().change(other.id(), false, change, why, clock.day());
        other.bonds().change(one.id(), false, change, why, clock.day());
    }

    /** Die beiden wohnen schon länger im selben Ort. */
    public void acquainted(Mind one, Mind other, double value) {
        one.bonds().acquaint(other.id(), value, clock.day());
        other.bonds().acquaint(one.id(), value, clock.day());
    }

    /** Etwas im Ort tut ihm gut oder fehlt ihm, etwa ein Fest oder ein warmes Essen. */
    public void felt(Mind mind, Need need, int change) {
        mind.needs().add(need, change);
    }

    /** Der erste hört vom zweiten höchstens eine Neuigkeit. */
    public Optional<Told> told(Mind listener, Mind teller) {
        Optional<Memory> news = Gossip.pick(teller, listener, clock.time());
        news.ifPresent(memory -> hear(listener, teller, memory));
        return news.map(memory -> new Told(teller, memory));
    }

    private void hear(Mind listener, Mind teller, Memory news) {
        if (listener.memories().add(news.retold(teller.id()), clock.time()) && news.player()) {
            // Ruf spricht sich herum, wiegt aber viel weniger als Erlebtes
            listener.bonds().change(news.who(), true, news.topic().witnessBond() * HEARSAY_BOND, BondReason.HOERENSAGEN,
                clock.day());
        }
    }

    /**
     * Ein Treffen findet statt: Alle haben sich gesehen, und je nach Handlung erzählen bis zu drei eine Neuigkeit.
     *
     * @return was erzählt wurde, in dieser Reihenfolge
     */
    public List<Told> together(Deed deed, List<Mind> members) {
        List<Told> told = new ArrayList<>();
        for (Mind mind : members) {
            for (Mind other : members) {
                if (mind != other) {
                    mind.met(other.id(), deed);
                    if (deed.bond() != 0) {
                        mind.bonds().change(other.id(), false, deed.bond(), BondReason.EREIGNIS, clock.day());
                    } else if (deed.gossips()) {
                        mind.bonds().change(other.id(), false, chemistry(mind, other), BondReason.ALLTAG, clock.day());
                    }
                }
            }
        }
        if (deed.leaves() != null && members.size() == 2) {
            leave(deed, members.getFirst(), members.getLast());
        }
        if (!deed.gossips()) {
            return told;
        }
        for (Mind teller : members) {
            if (told.size() == MAX_TELLERS) {
                break;
            }
            members.stream().filter(mind -> mind != teller).map(mind -> Gossip.pick(teller, mind, clock.time()))
                .flatMap(Optional::stream).findFirst().ifPresent(news -> {
                    members.stream().filter(mind -> mind != teller).forEach(mind -> hear(mind, teller, news));
                    told.add(new Told(teller, news));
                });
        }
        return told;
    }

    private void leave(Deed deed, Mind host, Mind partner) {
        String note = deed.note().replace("{a}", host.name()).replace("{b}", partner.name());
        long number = nextIncident++;
        for (Mind mind : List.of(host, partner)) {
            mind.memories().add(new Memory(number, deed.leaves(), host.id(), false, partner.id(), null, clock.time(),
                deed.leaves().weight(), 0, null, 1, note), clock.time());
        }
    }

    /**
     * Eine Entschuldigung nimmt Schlägen und gebrochenen Versprechen die Hälfte der Kraft, je Vorfall einmal.
     *
     * @return false, wenn es nichts mehr zu verzeihen gibt
     */
    public boolean apologized(Mind resident, Actor player) {
        double weight = resident.memories().soften(player.id(), clock.time(), SORRY);
        if (weight <= 0) {
            return false;
        }
        double generous = 1 + 0.2 * resident.traits().get(Trait.GROSSZUEGIG);
        bond(resident, player, AMENDS * generous * weight / Topic.SCHLAG.weight(), BondReason.ENTSCHULDIGUNG);
        return true;
    }

    /** Trauert nur noch um wirklich Tote. */
    public void lives(Mind resident, Predicate<UUID> alive) {
        resident.memories().unmourn(alive);
    }

    /** Heute begrüßt. */
    public void greeted(Mind resident, Actor player) {
        resident.greeted(player.id());
    }

    /** Hat diesem Spieler eine Kleinigkeit gegeben. */
    public void presented(Mind resident, Actor player, boolean keepsake) {
        resident.bonds().presented(player.id(), clock.day(), keepsake);
    }

    /** Zwei vertragen sich wieder. */
    public void reconciled(Mind a, Mind b) {
        between(a, b, RECONCILED, BondReason.EREIGNIS);
    }

    /** Wer ähnlich albern und fleißig ist, versteht sich. Von -2 bis 2. */
    private static double chemistry(Mind a, Mind b) {
        int apart = Math.abs(a.traits().get(Trait.ALBERN) - b.traits().get(Trait.ALBERN))
            + Math.abs(a.traits().get(Trait.FLEISSIG) - b.traits().get(Trait.FLEISSIG));
        return Math.max(-2, 2 - apart * 0.7 + 0.3 * a.traits().get(Trait.GROSSZUEGIG));
    }

    /** Freundschaft zu einem Spieler. false: Die Tagesgrenze dieses Grundes ist erreicht. */
    public boolean bond(Mind resident, Actor player, double change, BondReason why) {
        return resident.bonds().change(player.id(), true, change, why, clock.day());
    }

    /** Ein Ereignis ging zu Ende. false, wenn es schon gemerkt war. */
    public boolean outcome(Outcome outcome, Function<UUID, Mind> minds) {
        if (!runs.add(outcome.run())) {
            return false;
        }
        if (runs.size() > KNOWN_RUNS) {
            runs.remove(runs.iterator().next());
        }
        long number = nextIncident++;
        for (Outcome.Part part : outcome.parts()) {
            Mind mind = minds.apply(part.resident());
            if (mind == null) {
                continue;
            }
            UUID who = outcome.players().isEmpty() ? null : outcome.players().getFirst().id();
            mind.memories().add(new Memory(number, Topic.EREIGNIS, who, who != null, part.resident(), null, clock.time(),
                Topic.EREIGNIS.weight(), 0, null, 1, part.note()), clock.time());
            outcome.players().forEach(player -> bond(mind, player, part.bond(), BondReason.EREIGNIS));
        }
        return true;
    }

    /** Ein Kind kommt mit nur einem Elternteil in den Ort. */
    public void brought(Mind child, Mind parent) {
        child.born(parent.female() ? parent.id() : null, parent.female() ? null : parent.id());
        related(child, parent);
    }

    private static void related(Mind child, Mind parent) {
        parent.bonds().relate(child.id(), FAMILY);
        child.bonds().relate(parent.id(), FAMILY);
    }

    /** Ein Kind kommt zur Welt. */
    public void born(Mind child, Mind mother, Mind father) {
        child.born(mother.id(), father.id());
        related(child, mother);
        related(child, father);
        mother.bonds().relate(father.id(), FAMILY);
        father.bonds().relate(mother.id(), FAMILY);
    }
}
