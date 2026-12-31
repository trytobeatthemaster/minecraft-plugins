package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Wann ein Bewohner Nein sagt. Seine Sicherheit gilt immer, seine Gefühle nur, solange es nicht dringend ist. Jeder Einwand ist
 * ein Satz ohne Namen davor und sagt, was stattdessen ginge.
 */
public final class Objections {

    /** Weiter weg würde Vanilla ihm irgendwann das Bett nehmen. */
    public static final double LEASH = 96;
    private static final double CHILD_LEASH = 32;
    private static final double NIGHT_LEASH = 24;
    /** Darunter nimmt er nichts an und bricht ab, was läuft */
    public static final double WEAK = 0.5;
    /** So viele Sekunden dauert ein Auftrag höchstens. Gerufene Gäste haben mehr Zeit, sie haben kein eigenes Leben */
    public static final int LONGEST = 1800;
    private static final double WORN_OUT = 8;
    /** Wege, auf denen man jemanden mögen muss */
    private static final Set<Skill> TOGETHER = Set.of(Skill.FOLLOW, Skill.LEAD, Skill.GUARD);

    private Objections() {
    }

    /** @param names Name eines Spielers oder Bewohners */
    public static Optional<String> to(Request request, Mind mind, long now, Function<UUID, String> names) {
        String safety = safety(request, mind);
        return Optional.ofNullable(safety != null || request.rank() == Rank.URGENT ? safety : feelings(request, mind, now, names));
    }

    private static String safety(Request request, Mind mind) {
        if (request.health() < WEAK) {
            return "ist verletzt und muss sich erst erholen. Frag jemand anderen oder in ein paar Minuten noch einmal";
        }
        double leash = mind.adult() ? LEASH : CHILD_LEASH;
        if (request.distance() > leash) {
            return (mind.adult() ? "geht" : "ist noch ein Kind und geht") + " höchstens " + (int) leash
                + " Blöcke von zu Hause weg, das Ziel liegt " + Math.round(request.distance()) + " entfernt";
        }
        if (!mind.adult() && request.skills().contains(Skill.GUARD)) {
            return "ist noch ein Kind und hält keine Wache. Frag einen Erwachsenen";
        }
        if (!mind.adult() && request.night() && request.distance() > CHILD_LEASH / 2) {
            return "ist noch ein Kind und darf nachts nicht so weit hinaus. Morgens gern";
        }
        if (request.peril() != null && (request.deadly() || mind.traits().get(Trait.MUTIG) < 2)) {
            return "geht dort nicht hin, am Ziel ist " + request.peril() + ". Nimm einen anderen Ort oder warte, bis es sicher ist";
        }
        return null;
    }

    private static String feelings(Request request, Mind mind, long now, Function<UUID, String> names) {
        if (request.skills().stream().anyMatch(TOGETHER::contains)) {
            for (UUID player : request.company()) {
                if (mind.bonds().standing(player) == Standing.VERFEINDET) {
                    String name = names.apply(player);
                    return "will mit " + name + " nichts zu tun haben" + (mind.memories().strength(Topic.SCHLAG, player, now) > 0
                        ? ", nach den Schlägen" : "") + ". Hilfe oder ein Geschenk stimmt um, oder nimm jemand anderen";
                }
            }
        }
        if (request.night() && mind.traits().get(Trait.MUTIG) == -Traits.MAX && request.distance() > NIGHT_LEASH) {
            return "traut sich nachts nicht so weit weg. Am Morgen oder bis " + (int) NIGHT_LEASH + " Blöcke von zu Hause geht es";
        }
        if (request.rank() == Rank.EVERYDAY && mind.needs().get(Need.RUHE) < WORN_OUT && mind.traits().get(Trait.FLEISSIG) < 0) {
            return "ist zu müde dafür. Nach dem Schlafen oder bei etwas Wichtigerem macht er mit";
        }
        return null;
    }
}
