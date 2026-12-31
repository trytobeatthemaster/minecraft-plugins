package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.bewohner.Minds;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.BondReason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Incident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Smalltalk;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Cradle;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Folk;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Founding;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Die Bürger aus Sicht des Regelwerks. Jede Person ist genau ein {@link Mind}, dasselbe wie an ihrem Villager. Nur im Haupt-Thread.
 */
public final class Townspeople implements Folk {

    private final Minds minds;
    private final Chronicle chronicle;
    private final VillageClock clock;
    /** Glocke des Orts, der gerade gerechnet wird. Dort spielt, woran sich alle erinnern */
    private final Supplier<Point> bell;

    public Townspeople(Minds minds, Chronicle chronicle, VillageClock clock, Supplier<Point> bell) {
        this.minds = minds;
        this.chronicle = chronicle;
        this.clock = clock;
        this.bell = bell;
    }

    @Override
    public Mind mind(UUID id) {
        return id == null ? null : minds.get(id);
    }

    @Override
    public boolean female(UUID id) {
        Mind mind = mind(id);
        return mind != null && mind.female();
    }

    @Override
    public long now() {
        return clock.time();
    }

    @Override
    public void between(UUID one, UUID other, double change) {
        Mind first = mind(one);
        Mind second = mind(other);
        if (first != null && second != null) {
            chronicle.between(first, second, change, BondReason.RAT);
        }
    }

    @Override
    public void felt(UUID who, Need need, int change) {
        Mind mind = mind(who);
        if (mind != null) {
            chronicle.felt(mind, need, change);
        }
    }

    @Override
    public long remember(Moment moment, UUID doer, UUID whom, Collection<UUID> eyes, String note) {
        return chronicle.witnessed(new Incident(Topic.valueOf(moment.name()), null, doer, whom, note), bell.get(), null,
            eyes.stream().map(this::mind).filter(Objects::nonNull).toList());
    }

    @Override
    public List<UUID> arrive(String place, int most) {
        if (most < 1) {
            return List.of();
        }
        List<UUID> arrived = new ArrayList<>();
        Mind first = minds.newcomer(true, place);
        arrived.add(first.id());
        if (most > 1 && Cradle.bringsChild(first.id())) {
            Mind child = minds.newcomer(false, place);
            chronicle.brought(child, first);
            arrived.add(child.id());
        }
        return arrived;
    }

    @Override
    public void moved(UUID who, String from, String to) {
        minds.keep(who, to);
    }

    /** Ein Kind zweier Bürger. */
    public UUID born(String place, Cradle.Parents parents) {
        return minds.child(mind(parents.mother()), mind(parents.father()), place).id();
    }

    /** Jemand, der bei der Gründung schon da wohnt. */
    public UUID settler(String place, boolean adult) {
        return minds.newcomer(adult, place).id();
    }

    /** Wer schon lange im selben Ort wohnt, ist sich nicht fremd. */
    public void acquaint(Collection<UUID> settlers) {
        List<Mind> all = settlers.stream().map(this::mind).toList();
        for (int i = 0; i < all.size(); i++) {
            for (int j = 0; j < i; j++) {
                double value = Founding.closeness(all.get(j).id(), all.get(i).id());
                if (value > 0) {
                    chronicle.acquainted(all.get(j), all.get(i), value);
                }
            }
        }
    }

    /** Tot ist nur, wer in der Welt gestorben ist. Wer nicht geladen ist, lebt. */
    public boolean lives(UUID id) {
        return mind(id) != null && !minds.dead(id);
    }

    /** Am Ende des Tages: Wen niemand sehen konnte, der hat trotzdem mit seinen Nachbarn geredet. */
    public void mingle(Collection<UUID> town, int day) {
        Smalltalk.day(town.stream().map(this::mind).filter(Objects::nonNull).toList(), day, chronicle);
    }

    public void save() {
        minds.saveCitizens();
    }
}
