package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Eine Verabredung, die in einer Runde entsteht. Wer zusagt, hat es fest vor und kommt später meistens auch.
 *
 * @param tomorrow für heute ist es schon zu spät
 */
public record Venture(Deed deed, UUID host, List<UUID> yes, List<UUID> no, boolean tomorrow) {

    private static final int TOO_LATE = 9000;
    private static final double FUN_ENOUGH = 75;
    private static final double RELUCTANCE = 0.35;

    /**
     * Nur in Runden ab drei Leuten, sonst leer.
     *
     * @param time Tageszeit
     */
    public static Optional<Venture> propose(List<Mind> members, long villageTime, int time) {
        List<Mind> free = members.stream().filter(mind -> mind.errands().size() < Mind.MAX_ERRANDS).toList();
        if (free.size() < 3) {
            return Optional.empty();
        }
        Mind host = free.stream().max(Comparator.comparingInt(mind -> mind.traits().get(Trait.GESELLIG))).orElseThrow();
        Deed deed = idea(free, villageTime);
        if (deed == null || free.stream().anyMatch(mind -> mind.errand(deed.id(), null) != null)) {
            return Optional.empty();
        }
        List<UUID> yes = new ArrayList<>();
        List<UUID> no = new ArrayList<>();
        for (Mind mind : free) {
            boolean joins = mind == host || Dice.roll(mind.id(), deed.id(), villageTime) + mind.bonds().value(host.id()) / 100
                + deed.appeal(mind.traits()) / 40 > RELUCTANCE;
            (joins ? yes : no).add(mind.id());
        }
        if (yes.size() < deed.min()) {
            return Optional.empty();
        }
        Errand errand = new Errand(deed.id(), null, villageTime, villageTime + VillageClock.DAY, "verabredet mit " + host.name());
        free.stream().filter(mind -> yes.contains(mind.id())).forEach(mind -> mind.intend(errand));
        return Optional.of(new Venture(deed, host.id(), yes, no, time >= TOO_LATE));
    }

    /** Worauf die Runde gerade Lust hat oder was nötig ist. */
    private static Deed idea(List<Mind> members, long villageTime) {
        if (members.stream().filter(mind -> SocialDeeds.uneasy(mind, villageTime)).count() * 2 > members.size()) {
            return Deeds.find("abendwache").orElseThrow();
        }
        double fun = members.stream().mapToDouble(mind -> mind.needs().get(Need.SPASS)).average().orElse(100);
        return fun < FUN_ENOUGH ? Deeds.find("singen").orElseThrow() : null;
    }
}
