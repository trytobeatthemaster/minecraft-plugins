package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Folk;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bewohner ohne Minecraft. Bedürfnisse, Gedächtnis, Freundschaft und Klatsch rechnen die echten Klassen, nur das Laufen
 * fehlt. Wie oft jemand am Tag plaudert, ist an der ausführlichen {@link Simulation} abgelesen.
 */
public final class Townsfolk implements Folk {

    private static final double TALKS = 0.8;
    private static final double LUNCHES = 0.12;
    private static final int CHILDHOOD = 40;
    private static final int[] HOURS = {2500, 5500, 8000, 10_500};
    private static final Point SOMEWHERE = new Point(0, 64, 0);
    private static final Deed TALK = Deeds.find("plaudern").orElseThrow();
    private static final Deed LUNCH = Deeds.find("mittagsrunde").orElseThrow();

    /** Alles, was gespeichert würde. */
    public static final class Memoir {
        Map<UUID, Mind> minds = new LinkedHashMap<>();
        Map<UUID, Integer> born = new LinkedHashMap<>();
        Set<UUID> women = new LinkedHashSet<>();
        long time;
        long nextIncident = 1;
        int created;
    }

    private final Memoir memoir;
    private final UUID seed;
    private VillageClock clock;
    private Chronicle chronicle;

    public Townsfolk(UUID seed, Memoir memoir) {
        this.seed = seed;
        this.memoir = memoir;
        clock = new VillageClock(memoir.time);
        chronicle = new Chronicle(clock, memoir.nextIncident, List.of());
    }

    public Memoir memoir() {
        memoir.time = clock.time();
        memoir.nextIncident = Math.max(memoir.nextIncident, chronicle.nextIncident());
        return memoir;
    }

    // -------------------------------------------------------------- Anschluss

    @Override
    public Mind mind(UUID id) {
        return memoir.minds.get(id);
    }

    @Override
    public boolean female(UUID id) {
        return memoir.women.contains(id);
    }

    @Override
    public long now() {
        return clock.time();
    }

    @Override
    public void between(UUID one, UUID other, double change) {
        // EREIGNIS hat dieselbe Tagesgrenze, die für RAT vorgesehen ist
        mind(one).bonds().change(other, false, change, BondReason.EREIGNIS, clock.day());
        mind(other).bonds().change(one, false, change, BondReason.EREIGNIS, clock.day());
    }

    @Override
    public void felt(UUID who, Need need, int change) {
        mind(who).needs().add(need, change);
    }

    @Override
    public long remember(Moment moment, UUID doer, UUID whom, Collection<UUID> eyes, String note) {
        long number = 1_000_000 + memoir.nextIncident++;
        for (UUID id : eyes) {
            boolean close = id.equals(doer) || id.equals(whom);
            mind(id).memories().add(new Memory(number, moment.bad() ? Topic.STREIT : Topic.GESPRAECH, doer, false, whom, SOMEWHERE,
                clock.time(), moment.weight() * (close ? 1 : 0.5), 0, null, 1, note), clock.time());
            // Topic kennt diese Anlässe noch nicht, deshalb wirkt die Freude hier unmittelbar
            felt(id, Need.SPASS, moment.bad() ? -8 : 6);
        }
        return number;
    }

    @Override
    public List<UUID> arrive(String place, int most) {
        List<UUID> arrived = new ArrayList<>();
        UUID first = create(true);
        arrived.add(first);
        if (most > 1 && Dice.roll(first, "kind", 0) < 0.25) {
            UUID child = create(false);
            mind(child).born(first, first);
            mind(first).bonds().relate(child, 60);
            mind(child).bonds().relate(first, 60);
            arrived.add(child);
        }
        return arrived;
    }

    @Override
    public void moved(UUID who, String from, String to) {
    }

    // ------------------------------------------------------------------ Leben

    public UUID create(boolean adult) {
        int number = memoir.created++;
        UUID id = new UUID(Double.doubleToLongBits(Dice.roll(seed, "hoch", number)) * 31, Double.doubleToLongBits(
            Dice.roll(seed, "tief", number)) * 17 + number);
        boolean female = Dice.roll(id, "frau", 0) < 0.5;
        Set<String> taken = new HashSet<>();
        memoir.minds.values().forEach(mind -> taken.add(mind.name()));
        Mind mind = new Mind(id, "b" + number, Names.pick(id, female, taken), female, Traits.of(id));
        mind.observe("none", adult, null);
        memoir.minds.put(id, mind);
        memoir.born.put(id, clock.day());
        if (female) {
            memoir.women.add(id);
        }
        return id;
    }

    /** Ein Kind zweier Bewohner, die sich mögen. null, wenn es kein Paar gibt. */
    public UUID born(List<UUID> place, int day) {
        for (UUID one : place) {
            for (UUID other : place) {
                Mind mother = mind(one);
                Mind father = mind(other);
                if (mother.adult() && father.adult() && female(one) && !female(other) && mother.bonds().value(other) >= 40
                    && Dice.roll(one, "paar" + other, day) < 0.3) {
                    UUID child = create(false);
                    chronicle.born(mind(child), mother, father);
                    return child;
                }
            }
        }
        return null;
    }

    /** Wer stirbt, fehlt auch im Gedächtnis der Welt. */
    public void die(UUID who, List<UUID> witnesses) {
        chronicle.witnessed(Incident.of(Topic.TOD, who), SOMEWHERE, null,
            witnesses.stream().filter(id -> !id.equals(who)).map(this::mind).toList());
        memoir.minds.remove(who);
    }

    /** Ein Spieler schlägt zu. */
    public void hit(UUID who, Actor player, List<UUID> witnesses) {
        chronicle.witnessed(Incident.by(player, Topic.SCHLAG, who), SOMEWHERE, mind(who),
            witnesses.stream().map(this::mind).toList());
    }

    /** Ein Dorftag Alltag für alle Orte. */
    public void live(int day, Collection<List<UUID>> places, boolean cold) {
        for (int hour : HOURS) {
            clock.slept(Math.max(0, (long) day * VillageClock.DAY + hour - clock.time()));
            for (List<UUID> ids : places) {
                List<Mind> minds = ids.stream().map(this::mind).toList();
                for (int i = 0; i < minds.size(); i++) {
                    Mind mind = minds.get(i);
                    mind.pass(clock.time(), hour == HOURS[0] ? Needs.Lodging.ASLEEP
                        : cold && day % 3 == 1 ? Needs.Lodging.COLD : Needs.Lodging.OUTDOORS);
                    List<Mind> others = new ArrayList<>(minds);
                    others.remove(i);
                    FarLife.step(mind, others, clock.time(), hour, chronicle::told);
                }
            }
        }
        for (List<UUID> ids : places) {
            meet(day, ids);
        }
        memoir.born.forEach((id, born) -> {
            Mind mind = mind(id);
            if (mind != null && !mind.adult() && day - born >= CHILDHOOD) {
                mind.observe("none", true, null);
            }
        });
        memoir.time = clock.time();
    }

    private void meet(int day, List<UUID> ids) {
        if (ids.size() < 3) {
            return;
        }
        for (int i = 0; i < ids.size(); i++) {
            UUID id = ids.get(i);
            if (Dice.roll(id, "plausch", day) < TALKS) {
                talk(id, ids, 1, TALK, day);
            }
            if (Dice.roll(id, "mittag", day) < LUNCHES) {
                talk(id, ids, 3, LUNCH, day);
            }
        }
    }

    private void talk(UUID id, List<UUID> ids, int guests, Deed deed, int day) {
        Set<UUID> members = new LinkedHashSet<>(List.of(id));
        for (int i = 0; i < 3 * guests && members.size() <= guests; i++) {
            UUID other = ids.get((int) (Dice.roll(id, deed.id() + i, day) * ids.size()));
            // Wer sich nicht mag, plaudert nicht
            if (mind(id).bonds().value(other) > -15) {
                members.add(other);
            }
        }
        if (members.size() > 1) {
            chronicle.together(deed, members.stream().map(this::mind).toList());
        }
    }
}
